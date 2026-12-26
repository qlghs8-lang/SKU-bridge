package com.skubridge.persistence;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface BarcodeAliasRepository extends Repository<BarcodeAlias, Long> {
    BarcodeAlias save(BarcodeAlias entity);
    Optional<BarcodeAlias> findById(Long id);
    long count();
    Optional<BarcodeAlias> findByBarcode(String barcode);
}
