package com.skubridge.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class CatalogController {
    private final CatalogService service;

    CatalogController(CatalogService service) { this.service = service; }

    @GetMapping("/products/search")
    CatalogService.Search search(@RequestParam(defaultValue="") String query,
                                 @RequestParam(defaultValue="ANY") CatalogService.Type type,
                                 @RequestParam(required=false) String storeCode) {
        String store = storeCode == null ? null : storeCode.strip();
        if (query.isBlank() || (store != null && !store.matches("[A-Z0-9-]{1,16}"))) throw invalid();
        return service.search(query.strip(), type, store);
    }

    @GetMapping("/skus/{id}")
    CatalogService.Item detail(@PathVariable long id) { return service.detail(id); }

    @PostMapping("/skus/{id}/identifiers")
    CatalogService.Item add(@PathVariable long id, @RequestBody JsonNode body) {
        String barcode = body.path("barcode").textValue();
        String reason = body.path("reason").textValue();
        if (barcode == null || !barcode.strip().matches("[0-9]{1,32}") ||
            reason == null || reason.isBlank()) throw invalid();
        reason = reason.strip();
        if (reason.codePointCount(0, reason.length()) > 500) throw invalid();
        return service.add(id, barcode.strip(), reason);
    }

    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler({ResponseStatusException.class, HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> error(Exception ex) {
        var failure = ex instanceof ResponseStatusException e ? e : invalid();
        String message = switch (failure.getStatusCode().value()) {
            case 409 -> "다른 SKU에 등록된 바코드입니다";
            case 404 -> "SKU를 찾을 수 없습니다";
            default -> "요청 형식을 확인하세요";
        };
        return ResponseEntity.status(failure.getStatusCode()).body(
            Map.of("code", failure.getReason(), "message", message, "details", Map.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> failure(Exception ex) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Catalog operation failed", ex);
        return ResponseEntity.internalServerError().body(
            Map.of("code", "INTERNAL_ERROR", "message", "상품 식별 처리 오류", "details", Map.of()));
    }
}
