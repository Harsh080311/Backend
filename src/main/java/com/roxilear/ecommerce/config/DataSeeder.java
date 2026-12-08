package com.roxilear.ecommerce.config;

import com.roxilear.ecommerce.entity.*;
import com.roxilear.ecommerce.repository.CategoryRepository;
import com.roxilear.ecommerce.repository.OrderRepository;
import com.roxilear.ecommerce.repository.ProductRepository;
import com.roxilear.ecommerce.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(
            UserRepository userRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0 && categoryRepository.count() > 0 && productRepository.count() > 0) {
            return;
        }

        User admin = ensureUser(
                "E Store Admin",
                "admin@estore.com",
                "Admin@123",
                "+91 98201 00001",
                "100 MG Road, Indiranagar",
                "Bengaluru",
                "560038",
                Role.ROLE_ADMIN
        );

        User customer1 = ensureUser(
                "Alex Mercer",
                "customer@estore.com",
                "Customer@123",
                "+91 98201 23456",
                "42 Residency Road, Ashok Nagar",
                "Bengaluru",
                "560025",
                Role.ROLE_CUSTOMER
        );

        User customer2 = ensureUser(
                "Maya Lin",
                "maya.lin@estore.com",
                "Customer@123",
                "+91 98111 44220",
                "88 Marine Drive, Churchgate",
                "Mumbai",
                "400020",
                Role.ROLE_CUSTOMER
        );

        if (categoryRepository.count() == 0) {
            Category audio = saveCategory("Audio & Headphones", "audio-headphones",
                    "Studio-grade wireless headphones, earbuds, and desktop speakers.",
                    "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?auto=format&fit=crop&w=800&q=80");
            Category wearables = saveCategory("Smart Wearables", "smart-wearables",
                    "Connected watches, fitness trackers, and smart rings.",
                    "https://images.unsplash.com/photo-1523275335684-37898b6baf30?auto=format&fit=crop&w=800&q=80");
            Category workspace = saveCategory("Workspace & Desk", "workspace-desk",
                    "Mechanical keyboards, ergonomic mice, monitors, and desk lamps.",
                    "https://images.unsplash.com/photo-1527443224154-c4a3942d3acf?auto=format&fit=crop&w=800&q=80");
            Category cameras = saveCategory("Cameras & Optics", "cameras-optics",
                    "Mirrorless cameras, prime lenses, and creator tripods.",
                    "https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&w=800&q=80");
            Category bags = saveCategory("Carry & Travel", "carry-travel",
                    "Weatherproof backpacks, tech sleeves, and minimalist luggage.",
                    "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?auto=format&fit=crop&w=800&q=80");
            Category home = saveCategory("Smart Home", "smart-home",
                    "Ambient lighting, smart speakers, and home automation essentials.",
                    "https://images.unsplash.com/photo-1558002038-1055907df827?auto=format&fit=crop&w=800&q=80");

            List<Product> products = List.of(
                    buildProduct("Aether ANC Studio Headphones", "AUD-101", "Aether Sound",
                            "Active noise-cancelling over-ear headphones with 45-hour battery life, plush memory foam earcups, and lossless USB-C audio.",
                            "19999.00", "24999.00", 28,
                            "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?auto=format&fit=crop&w=900&q=80",
                            audio, true),
                    buildProduct("Pulse Buds Pro Wireless", "AUD-102", "Aether Sound",
                            "Compact spatial-audio earbuds with adaptive transparency mode and wireless charging case.",
                            "11499.00", "13999.00", 42,
                            "https://images.unsplash.com/photo-1590658268037-6bf12165a8df?auto=format&fit=crop&w=900&q=80",
                            audio, false),
                    buildProduct("Harmonic Hi-Fi Desk Speaker", "AUD-103", "Nordic Audio",
                            "Dual-driver aluminum bookshelf speaker with Bluetooth 5.3, optical input, and warm acoustic tuning.",
                            "14999.00", null, 14,
                            "https://images.unsplash.com/photo-1545454675-3531b543be5d?auto=format&fit=crop&w=900&q=80",
                            audio, false),
                    buildProduct("Chronos S3 Titanium Smartwatch", "WRB-201", "Chronos",
                            "Sapphire-glass AMOLED smartwatch with dual-band GPS, ECG sensor, and 7-day endurance battery.",
                            "26999.00", "31999.00", 19,
                            "https://images.unsplash.com/photo-1523275335684-37898b6baf30?auto=format&fit=crop&w=900&q=80",
                            wearables, true),
                    buildProduct("Stride Minimalist Fitness Band", "WRB-202", "Chronos",
                            "Featherweight waterproof activity band tracking sleep stages, HRV, and workout recovery.",
                            "5999.00", "7499.00", 54,
                            "https://images.unsplash.com/photo-1575311373937-040b8e1fd5b6?auto=format&fit=crop&w=900&q=80",
                            wearables, false),
                    buildProduct("Tactile75 Mechanical Keyboard", "WKS-301", "KeyCraft",
                            "Gasket-mounted 75% wireless mechanical keyboard with hot-swappable tactile switches and PBT keycaps.",
                            "12499.00", "14999.00", 22,
                            "https://images.unsplash.com/photo-1587829741301-dc798b83add3?auto=format&fit=crop&w=900&q=80",
                            workspace, true),
                    buildProduct("Precision Ergo Wireless Mouse", "WKS-302", "KeyCraft",
                            "Sculpted vertical-tilt ergonomic mouse with MagSpeed scroll wheel and 8000 DPI darkfield sensor.",
                            "6999.00", null, 35,
                            "https://images.unsplash.com/photo-1527864550417-7fd91fc51a46?auto=format&fit=crop&w=900&q=80",
                            workspace, false),
                    buildProduct("Lumina Architectural Desk Lamp", "WKS-303", "StudioHaus",
                            "Auto-dimming anodized aluminum LED task lamp with CRI 97+ color accuracy and USB-C PD base.",
                            "8999.00", "10499.00", 7,
                            "https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=80",
                            workspace, false),
                    buildProduct("Aperture M5 Mirrorless Body", "CAM-401", "Optika",
                            "26MP APS-C mirrorless camera featuring 4K60 10-bit video, 5-axis IBIS, and weather-sealed magnesium body.",
                            "94999.00", "109999.00", 6,
                            "https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&w=900&q=80",
                            cameras, true),
                    buildProduct("Prime 35mm f/1.4 Lens", "CAM-402", "Optika",
                            "Fast portrait and street prime lens with ultra-quiet linear autofocus motor and cinematic bokeh.",
                            "42999.00", null, 11,
                            "https://images.unsplash.com/photo-1617005082133-548c4dd27f35?auto=format&fit=crop&w=900&q=80",
                            cameras, false),
                    buildProduct("Nomad 24L Weatherproof Backpack", "BAG-501", "CarryCo",
                            "Ballistic recycled-nylon commuter pack with suspended 16-inch laptop vault and luggage pass-through.",
                            "12999.00", "15499.00", 31,
                            "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?auto=format&fit=crop&w=900&q=80",
                            bags, true),
                    buildProduct("Velo Tech Organizer Pouch", "BAG-502", "CarryCo",
                            "Accordion-style travel pouch keeping chargers, SSDs, cables, and SD cards neatly separated.",
                            "2999.00", null, 60,
                            "https://images.unsplash.com/photo-1548036328-c9fa89d128fa?auto=format&fit=crop&w=900&q=80",
                            bags, false),
                    buildProduct("Aura Smart Ambient Light Bar", "HOM-601", "LumenHome",
                            "Matter-enabled color-tunable light bar syncing with music, circadian schedules, and voice assistants.",
                            "4999.00", "5999.00", 40,
                            "https://images.unsplash.com/photo-1558002038-1055907df827?auto=format&fit=crop&w=900&q=80",
                            home, false),
                    buildProduct("Breeze HEPA Smart Air Purifier", "HOM-602", "LumenHome",
                            "Whisper-quiet True HEPA H13 air purifier with real-time PM2.5 laser sensor and app telemetry.",
                            "16999.00", "19999.00", 9,
                            "https://images.unsplash.com/photo-1585771724684-38269d6639fd?auto=format&fit=crop&w=900&q=80",
                            home, false)
            );
            List<Product> savedProducts = productRepository.saveAll(products);

            if (orderRepository.count() == 0 && !savedProducts.isEmpty()) {
                seedSampleOrder(customer1, "ORD-20261201-RX1042", OrderStatus.SHIPPED, "TRK-99482104",
                        savedProducts.get(0), 1, savedProducts.get(5), 1);
                seedSampleOrder(customer2, "ORD-20261205-RX2089", OrderStatus.DELIVERED, "TRK-88210493",
                        savedProducts.get(3), 1, savedProducts.get(10), 1);
                seedSampleOrder(customer1, "ORD-20261207-RX3115", OrderStatus.PROCESSING, null,
                        savedProducts.get(11), 2, savedProducts.get(6), 1);
            }
        }
    }

    private User ensureUser(String fullName, String email, String rawPassword, String phone,
                            String address, String city, String postalCode, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setFullName(fullName);
            u.setEmail(email);
            u.setPassword(passwordEncoder.encode(rawPassword));
            u.setPhone(phone);
            u.setAddress(address);
            u.setCity(city);
            u.setPostalCode(postalCode);
            u.setRole(role);
            u.setActive(true);
            return userRepository.save(u);
        });
    }

    private Category saveCategory(String name, String slug, String description, String imageUrl) {
        Category c = new Category();
        c.setName(name);
        c.setSlug(slug);
        c.setDescription(description);
        c.setImageUrl(imageUrl);
        c.setActive(true);
        return categoryRepository.save(c);
    }

    private Product buildProduct(String name, String sku, String brand, String description,
                                 String price, String compareAtPrice, int stock,
                                 String imageUrl, Category category, boolean featured) {
        Product p = new Product();
        p.setName(name);
        p.setSku(sku);
        p.setBrand(brand);
        p.setDescription(description);
        p.setPrice(new BigDecimal(price));
        p.setCompareAtPrice(compareAtPrice != null ? new BigDecimal(compareAtPrice) : null);
        p.setStockQuantity(stock);
        p.setImageUrl(imageUrl);
        p.setCategory(category);
        p.setFeatured(featured);
        p.setActive(true);
        return p;
    }

    private void seedSampleOrder(User customer, String orderNumber, OrderStatus status, String trackingNumber,
                                 Product p1, int q1, Product p2, int q2) {
        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setUser(customer);
        order.setStatus(status);
        order.setShippingName(customer.getFullName());
        order.setShippingPhone(customer.getPhone());
        order.setShippingAddress(customer.getAddress());
        order.setShippingCity(customer.getCity());
        order.setShippingPostalCode(customer.getPostalCode());
        order.setPaymentMethod("RAZORPAY");
        order.setPaymentStatus("PAID");
        order.setRazorpayOrderId("order_seed_" + orderNumber);
        order.setRazorpayPaymentId("pay_seed_" + orderNumber);
        order.setTrackingNumber(trackingNumber);

        OrderItem i1 = toOrderItem(p1, q1);
        OrderItem i2 = toOrderItem(p2, q2);
        order.addItem(i1);
        order.addItem(i2);

        BigDecimal subtotal = i1.getLineTotal().add(i2.getLineTotal()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal shipping = subtotal.compareTo(new BigDecimal("2500.00")) >= 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : new BigDecimal("99.00");
        BigDecimal tax = subtotal.multiply(new BigDecimal("0.18")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(shipping).add(tax).setScale(2, RoundingMode.HALF_UP);

        order.setSubtotal(subtotal);
        order.setShippingFee(shipping);
        order.setTaxAmount(tax);
        order.setTotalAmount(total);

        order.addStatusHistory(OrderStatus.PENDING, "Order placed by customer");
        if (status != OrderStatus.PENDING) {
            order.addStatusHistory(OrderStatus.CONFIRMED, "Payment verified and order confirmed");
        }
        if (status == OrderStatus.PROCESSING || status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED) {
            order.addStatusHistory(OrderStatus.PROCESSING, "Order packed at fulfillment center");
        }
        if (status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED) {
            order.addStatusHistory(OrderStatus.SHIPPED, "Dispatched via Express Courier");
        }
        if (status == OrderStatus.DELIVERED) {
            order.addStatusHistory(OrderStatus.DELIVERED, "Delivered to recipient");
        }

        orderRepository.save(order);
    }

    private OrderItem toOrderItem(Product p, int qty) {
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName(p.getName());
        item.setProductSku(p.getSku());
        item.setProductImageUrl(p.getImageUrl());
        item.setUnitPrice(p.getPrice());
        item.setQuantity(qty);
        item.setLineTotal(p.getPrice().multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP));
        return item;
    }
}
