package com.skubridge.demo;

import com.skubridge.persistence.*;
import com.skubridge.source.ProductSourceAdapter;
import java.time.Instant;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
public class DemoSeed implements ApplicationRunner {
    private final ProductSourceAdapter source;
    private final WriteGuardRepository guard;
    private final StoreRepository stores;
    private final SkuRepository skus;
    private final SourceMappingRepository mappings;
    private final BarcodeAliasRepository aliases;

    DemoSeed(ProductSourceAdapter source, WriteGuardRepository guard, StoreRepository stores,
             SkuRepository skus, SourceMappingRepository mappings, BarcodeAliasRepository aliases) {
        this.source = source;
        this.guard = guard;
        this.stores = stores;
        this.skus = skus;
        this.mappings = mappings;
        this.aliases = aliases;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (guard.lockSingleton() == null) throw new IllegalStateException("Missing write_guard");
        for (var batch : source.batches()) {
            String code = batch.storeCode();
            Store store = stores.findByCode(code)
                    .orElseGet(() -> stores.save(new Store(code, "Mock " + code)));
            if (!"A".equals(code)) continue;

            for (var item : batch.items()) {
                if (mappings.findByStoreIdAndExternalProductIdAndExternalOptionId(
                        store.getId(), item.externalProductId(), item.externalOptionId()).isPresent()) {
                    continue;
                }
                Instant now = Instant.now();
                Sku sku = skus.save(new Sku(item.name(), item.color(), item.size(), now, now));
                mappings.save(new SourceMapping(store.getId(), sku.getId(), item.externalProductId(),
                        item.externalOptionId(), item.sourceSkuCode(), item.sourceSkuCode(), now));
                if (item.barcode() != null) {
                    aliases.save(new BarcodeAlias(sku.getId(), item.barcode(), now));
                }
            }
        }
    }
}
