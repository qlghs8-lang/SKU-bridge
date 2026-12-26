package com.skubridge.imports;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class ExceptionController {
    private static final Set<String> FIELDS = Set.of("externalProductId","externalOptionId",
        "sourceSkuCode","name","color","size","barcode");
    private final ExceptionService service;

    ExceptionController(ExceptionService service) { this.service = service; }

    private void require(boolean ok) {
        if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"INVALID_REQUEST");
    }

    private void page(int page, int size) {
        require(page >= 0 && size > 0 && size <= 100 && page <= Integer.MAX_VALUE/size);
    }

    @GetMapping("/exceptions")
    Map<String,Object> list(@RequestParam(required=false) String status,
            @RequestParam(required=false) String errorCode,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        page(page,size);
        require(status == null || Set.of("OPEN","RESOLVED").contains(status));
        require(errorCode == null || Set.of("INVALID_FIELD","BATCH_IDENTITY_CONFLICT","BATCH_DUPLICATE",
            "SOURCE_CODE_CONFLICT","BARCODE_CONFLICT","IDENTITY_CHANGE","TARGET_CODE_EXHAUSTED",
            "OPEN_EXCEPTION_CONFLICT").contains(errorCode));
        return service.list(status,errorCode,page,size);
    }

    @GetMapping("/exceptions/{id}")
    ExceptionService.Detail detail(@PathVariable long id) { return service.detail(id); }

    private long version(JsonNode body) {
        var v = body.path("version");
        require(v.isIntegralNumber() && v.canConvertToLong() && v.longValue() >= 0);
        return v.longValue();
    }

    @PatchMapping("/exceptions/{id}")
    ExceptionService.Detail edit(@PathVariable long id, @RequestBody JsonNode body) {
        var payload = body.path("workingPayload");
        String reason = body.path("reason").asText("").strip();
        require(body.size()==3 && payload.isObject() && body.path("reason").isTextual()
            && !reason.isEmpty() && reason.codePointCount(0,reason.length()) <= 500);
        payload.fields().forEachRemaining(e -> require(FIELDS.contains(e.getKey()) &&
            (e.getValue().isTextual() || e.getValue().isNull())));
        return service.edit(id,version(body),payload,reason);
    }

    @PostMapping("/exceptions/{id}/retry")
    ExceptionService.Outcome retry(@PathVariable long id, @RequestBody JsonNode body) {
        String requestId = body.path("requestId").asText("");
        require(body.size()==2 && requestId.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"));
        return service.retry(id,version(body),requestId.toLowerCase(Locale.ROOT));
    }

    @GetMapping("/audit-logs")
    Map<String,Object> logs(@RequestParam(required=false) String action,
            @RequestParam(required=false) String targetType, @RequestParam(required=false) String correlationId,
            @RequestParam(required=false) Instant from, @RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        page(page,size);
        require(from == null || to == null || from.isBefore(to));
        require(action == null || Set.of("PREVIEW","APPLY_JOB","APPLY_ROW","ADD_BARCODE",
            "EDIT_EXCEPTION","RETRY_EXCEPTION").contains(action));
        require(targetType == null || Set.of("IMPORT_JOB","IMPORT_ROW","SKU","EXCEPTION").contains(targetType));
        require(correlationId == null || (!correlationId.isBlank() && correlationId.length() <= 64));
        return service.logs(action,targetType,correlationId,from,to,page,size);
    }

    @ExceptionHandler({ResponseStatusException.class,HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> error(Exception ex) {
        var failure = ex instanceof ResponseStatusException e ? e :
            new ResponseStatusException(HttpStatus.BAD_REQUEST,"INVALID_REQUEST");
        String message = switch (failure.getReason()) {
            case "VERSION_CONFLICT" -> "최신 예외를 조회한 뒤 다시 시도하세요";
            case "ALREADY_RESOLVED" -> "이미 해결된 예외입니다";
            case "NOT_FOUND" -> "예외를 찾을 수 없습니다";
            default -> "요청 형식을 확인하세요";
        };
        return ResponseEntity.status(failure.getStatusCode()).body(
            Map.of("code",failure.getReason(),"message",message,"details",Map.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> failure(Exception ex) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Exception or audit operation failed",ex);
        return ResponseEntity.internalServerError().body(
            Map.of("code","INTERNAL_ERROR","message","처리 중 오류가 발생했습니다","details",Map.of()));
    }
}
