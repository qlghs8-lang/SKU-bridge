package com.skubridge.imports;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/imports")
class ImportController {
    private final ImportService service;

    ImportController(ImportService service) { this.service = service; }

    @PostMapping("/validate")
    @ResponseStatus(HttpStatus.CREATED)
    ImportService.Result preview(@RequestBody JsonNode body) {
        String code = body.path("storeCode").textValue();
        JsonNode items = body.path("items");
        if (code == null || !code.strip().matches("[A-Z0-9-]{1,16}") ||
            !items.isArray() || items.isEmpty() || items.size() > 100) throw invalid();
        List<JsonNode> input = new ArrayList<>();
        for (JsonNode item : items) {
            if (!item.isObject()) throw invalid();
            input.add(item);
        }
        return service.preview(code.strip(),input);
    }

    @PostMapping("/{id}/apply")
    ImportService.Result apply(@PathVariable long id, @RequestBody(required=false) byte[] body) {
        if (body != null) throw invalid();
        return service.apply(id);
    }

    @GetMapping("/{id}")
    ImportService.Result detail(@PathVariable long id) { return service.detail(id); }

    @GetMapping
    Map<String,Object> list(@RequestParam(required=false) String status,
                            @RequestParam(required=false) String storeCode,
                            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        if (page < 0 || size < 1 || size > 100 || page > Integer.MAX_VALUE/size ||
            (status != null && !Set.of("PREVIEWED","APPLIED").contains(status)) ||
            (storeCode != null && !storeCode.matches("[A-Z0-9-]{1,16}"))) throw invalid();
        return service.list(status,storeCode,page,size);
    }

    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,"INVALID_REQUEST");
    }

    @ExceptionHandler({ResponseStatusException.class,HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> error(Exception ex) {
        var failure = ex instanceof ResponseStatusException e ? e : invalid();
        String message = switch (failure.getStatusCode().value()) {
            case 409 -> "새 사전 검증이 필요합니다";
            case 404 -> "판매처 또는 작업을 찾을 수 없습니다";
            default -> "요청 형식을 확인하세요";
        };
        return ResponseEntity.status(failure.getStatusCode()).body(
            Map.of("code",failure.getReason(),"message",message,"details",Map.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> failure(Exception ex) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Import failed",ex);
        return ResponseEntity.internalServerError().body(
            Map.of("code","INTERNAL_ERROR","message","연동 처리 오류","details",Map.of()));
    }
}
