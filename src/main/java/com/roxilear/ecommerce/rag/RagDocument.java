package com.roxilear.ecommerce.rag;

import com.roxilear.ecommerce.entity.Product;

public record RagDocument(
        String id,
        String type,     // PRODUCT, CATEGORY, POLICY, ORDER
        String title,
        String content,
        Product product  // non-null for PRODUCT documents
) {}
