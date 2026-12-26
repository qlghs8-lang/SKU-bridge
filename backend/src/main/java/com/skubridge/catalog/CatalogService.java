package com.skubridge.catalog;

import com.skubridge.persistence.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class CatalogService {
    enum Type { ANY, INTERNAL, TARGET, SOURCE, BARCODE }
    record Item(long skuId, String internalSkuCode, String name, String color, String size,
                String storeCode, String externalProductId, String externalOptionId,
                String sourceSkuCode, String targetCode, List<String> barcodes) {}
    record Search(String matchStatus, List<Item> items, boolean truncated) {}

    private final JdbcClient db;
    private final WriteGuardRepository guard;
    private final BarcodeAliasRepository aliases;
    private final AuditLogRepository logs;
    private final ObjectMapper json;

    CatalogService(JdbcClient db, WriteGuardRepository guard, BarcodeAliasRepository aliases,
                   AuditLogRepository logs, ObjectMapper json) {
        this.db = db;
        this.guard = guard;
        this.aliases = aliases;
        this.logs = logs;
        this.json = json;
    }

    private static final String SELECT = """
        select s.id, s.name, s.color, s.size, t.code, m.external_product_id,
               m.external_option_id, m.source_sku_code, m.target_code
        from skus s join source_mappings m on m.sku_id = s.id
        join stores t on t.id = m.store_id
        """;

    Search search(String query, Type type, String store) {
        // Limit distinct SKUs before loading their complete alias lists.
        var items = load(db.sql(SELECT + """
            where (:store is null or t.code = :store) and (
                (:type in ('ANY','INTERNAL') and binary concat('SKU-',s.id) = :q)
             or (:type in ('ANY','TARGET') and m.target_code = :q)
             or (:type in ('ANY','SOURCE') and m.source_sku_code = :q)
             or (:type in ('ANY','BARCODE') and exists (
                 select 1 from barcode_aliases b where b.sku_id = s.id and b.barcode = :q)))
            order by s.id limit 101
            """).param("store", store).param("type", type.name()).param("q", query));
        String status = switch (items.size()) {
            case 0 -> "NOT_FOUND";
            case 1 -> "UNIQUE";
            default -> "AMBIGUOUS";
        };
        return new Search(status, items.stream().limit(100).toList(), items.size() > 100);
    }

    Item detail(long id) {
        return load(db.sql(SELECT + " where s.id = :id").param("id", id)).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND"));
    }

    private List<Item> load(JdbcClient.StatementSpec statement) {
        Map<Long, List<String>> codes = new HashMap<>();
        List<Item> items = statement.query((rs, row) -> {
            long id = rs.getLong("id");
            codes.put(id, new ArrayList<>());
            return new Item(id, "SKU-" + id, rs.getString("name"), rs.getString("color"),
                rs.getString("size"), rs.getString("code"), rs.getString("external_product_id"),
                rs.getString("external_option_id"), rs.getString("source_sku_code"),
                rs.getString("target_code"), codes.get(id));
        }).list();
        if (!items.isEmpty()) {
            db.sql("select sku_id, barcode from barcode_aliases where sku_id in (:ids) order by id")
                .param("ids", codes.keySet()).query().listOfRows().forEach(row ->
                    codes.get((Long) row.get("sku_id")).add((String) row.get("barcode")));
        }
        return items;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Item add(long id, String barcode, String reason) {
        Objects.requireNonNull(guard.lockSingleton());
        Item before = detail(id);
        var existing = aliases.findByBarcode(barcode);
        if (existing.isPresent()) {
            if (existing.get().getSkuId() == id) return before;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "BARCODE_CONFLICT");
        }
        Instant now = Instant.now();
        aliases.save(new BarcodeAlias(id, barcode, now));
        Item after = detail(id);
        logs.save(new AuditLog("SKU", id, "ADD_BARCODE", "LOCAL_OPERATOR",
            json.valueToTree(before).toString(), json.valueToTree(after).toString(),
            reason, UUID.randomUUID().toString(), now));
        return after;
    }
}
