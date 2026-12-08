package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.entity.CartItem;
import com.roxilear.ecommerce.entity.Product;
import com.roxilear.ecommerce.entity.User;
import com.roxilear.ecommerce.exception.BadRequestException;
import com.roxilear.ecommerce.exception.ResourceNotFoundException;
import com.roxilear.ecommerce.repository.CartItemRepository;
import com.roxilear.ecommerce.repository.ProductRepository;
import com.roxilear.ecommerce.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class CartService {

    public static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("2500.00");
    public static final BigDecimal STANDARD_SHIPPING_FEE = new BigDecimal("99.00");
    public static final BigDecimal TAX_RATE = new BigDecimal("0.18");

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public CartService(
            CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            UserRepository userRepository) {
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long userId) {
        List<CartItem> items = cartItemRepository.findByUserIdOrderByCreatedAtAsc(userId);
        return buildCartResponse(items);
    }

    @Transactional
    public CartResponse addItem(Long userId, AddCartItemRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Product product = getActiveProduct(request.productId());

        CartItem cartItem = cartItemRepository.findByUserIdAndProductId(userId, product.getId())
                .orElseGet(() -> {
                    CartItem ci = new CartItem();
                    ci.setUser(user);
                    ci.setProduct(product);
                    ci.setQuantity(0);
                    return ci;
                });

        int desiredQty = cartItem.getQuantity() + request.quantity();
        if (product.getStockQuantity() <= 0) {
            throw new BadRequestException(product.getName() + " is currently out of stock");
        }
        if (desiredQty > product.getStockQuantity()) {
            throw new BadRequestException("Only " + product.getStockQuantity() + " units of " + product.getName() + " available");
        }

        cartItem.setQuantity(desiredQty);
        cartItemRepository.save(cartItem);
        return getCart(userId);
    }

    @Transactional
    public CartResponse updateItemQuantity(Long userId, Long productId, Integer quantity) {
        if (quantity <= 0) {
            cartItemRepository.deleteByUserIdAndProductId(userId, productId);
            return getCart(userId);
        }

        CartItem cartItem = cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found in cart"));

        Product product = getActiveProduct(productId);
        if (quantity > product.getStockQuantity()) {
            throw new BadRequestException("Only " + product.getStockQuantity() + " units available in stock");
        }

        cartItem.setQuantity(quantity);
        cartItemRepository.save(cartItem);
        return getCart(userId);
    }

    @Transactional
    public CartResponse removeItem(Long userId, Long productId) {
        cartItemRepository.deleteByUserIdAndProductId(userId, productId);
        return getCart(userId);
    }

    @Transactional
    public CartResponse clearCart(Long userId) {
        cartItemRepository.deleteByUserId(userId);
        return getCart(userId);
    }

    @Transactional
    public CartResponse mergeGuestCart(Long userId, MergeCartRequest request) {
        if (request != null && request.items() != null) {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));

            for (AddCartItemRequest itemReq : request.items()) {
                productRepository.findById(itemReq.productId())
                        .filter(p -> p.isActive() && p.getStockQuantity() > 0)
                        .ifPresent(product -> {
                            CartItem cartItem = cartItemRepository.findByUserIdAndProductId(userId, product.getId())
                                    .orElseGet(() -> {
                                        CartItem ci = new CartItem();
                                        ci.setUser(user);
                                        ci.setProduct(product);
                                        ci.setQuantity(0);
                                        return ci;
                                    });
                            int mergedQty = Math.min(cartItem.getQuantity() + itemReq.quantity(), product.getStockQuantity());
                            if (mergedQty > 0) {
                                cartItem.setQuantity(mergedQty);
                                cartItemRepository.save(cartItem);
                            }
                        });
            }
        }
        return getCart(userId);
    }

    private Product getActiveProduct(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        if (!product.isActive()) {
            throw new BadRequestException("Product is no longer available");
        }
        return product;
    }

    private CartResponse buildCartResponse(List<CartItem> items) {
        List<CartItemResponse> itemResponses = items.stream().map(ci -> {
            Product p = ci.getProduct();
            BigDecimal lineTotal = p.getPrice().multiply(BigDecimal.valueOf(ci.getQuantity()));
            boolean inStock = p.isActive() && p.getStockQuantity() >= ci.getQuantity();
            return new CartItemResponse(
                    ci.getId(),
                    p.getId(),
                    p.getName(),
                    p.getSku(),
                    p.getBrand(),
                    p.getImageUrl(),
                    p.getPrice(),
                    ci.getQuantity(),
                    p.getStockQuantity(),
                    lineTotal,
                    inStock
            );
        }).toList();

        int totalItems = items.stream().mapToInt(CartItem::getQuantity).sum();
        BigDecimal subtotal = itemResponses.stream()
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal shipping = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (!items.isEmpty()) {
            shipping = subtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : STANDARD_SHIPPING_FEE;
            tax = subtotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal total = subtotal.add(shipping).add(tax).setScale(2, RoundingMode.HALF_UP);

        return new CartResponse(itemResponses, totalItems, subtotal, shipping, tax, total);
    }
}
