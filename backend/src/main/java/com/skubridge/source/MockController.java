package com.skubridge.source;

import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mock/stores")
public class MockController {
    private final ProductSourceAdapter source;

    MockController(ProductSourceAdapter source) {
        this.source = source;
    }

    record StoreInfo(String code, String name) {}
    record Stores(List<StoreInfo> items, int page, int size, long total) {}

    @GetMapping
    ResponseEntity<?> stores(@RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            return ResponseEntity.badRequest().body(error("INVALID_FIELD", "페이지 범위를 확인하세요"));
        }
        var items = source.batches().stream().skip((long) page * size).limit(size)
                .map(b -> new StoreInfo(b.storeCode(), "Mock " + b.storeCode())).toList();
        return ResponseEntity.ok(new Stores(items, page, size, source.batches().size()));
    }

    @GetMapping("/{code}/products")
    ResponseEntity<?> products(@PathVariable String code) {
        for (var batch : source.batches()) {
            if (batch.storeCode().equals(code.strip())) return ResponseEntity.ok(batch);
        }
        return ResponseEntity.status(404).body(error("NOT_FOUND", "판매처를 찾을 수 없습니다"));
    }

    private Map<String, Object> error(String code, String message) {
        return Map.of("code", code, "message", message, "details", Map.of());
    }
}
