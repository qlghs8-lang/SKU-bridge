package com.skubridge.source;

import java.util.List;

public interface ProductSourceAdapter {
    record Product(String externalProductId, String externalOptionId, String sourceSkuCode,
                   String name, String color, String size, String barcode) {}
    record Batch(String storeCode, List<Product> items) {
        public Batch {
            items = List.copyOf(items);
        }
    }

    List<Batch> batches();
}
