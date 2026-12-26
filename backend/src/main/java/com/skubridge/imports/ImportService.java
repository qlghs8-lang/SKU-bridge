package com.skubridge.imports;

import com.skubridge.persistence.*;
import com.skubridge.imports.Planner.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImportService {
    private final EntityManager em;
    private final ObjectMapper mapper;
    private final WriteGuardRepository guard;
    private final StoreRepository stores;
    private final ImportRowRepository rows;
    private final ExceptionCaseRepository cases;

    ImportService(EntityManager em, ObjectMapper mapper, WriteGuardRepository guard,
                  StoreRepository stores, ImportRowRepository rows, ExceptionCaseRepository cases) {
        this.em = em;
        this.mapper = mapper;
        this.guard = guard;
        this.stores = stores;
        this.rows = rows;
        this.cases = cases;
    }

    Catalog catalog(Long storeId) {
        Map<Key,Existing> identities = new HashMap<>();
        Map<String,Ref> sources = new HashMap<>(), targets = new HashMap<>(), barcodes = new HashMap<>();
        Map<Long,Ref> bySku = new HashMap<>();
        for (Object[] pair : em.createQuery("select m,s from SourceMapping m join Sku s on m.skuId=s.id",
                Object[].class).getResultList()) {
            SourceMapping m = (SourceMapping) pair[0];
            Sku s = (Sku) pair[1];
            Ref ref = new Ref(m.getId(),s.getId(),s.getVersion());
            bySku.put(s.getId(),ref);
            targets.put(m.getTargetCode(),ref);
            if (storeId.equals(m.getStoreId())) {
                sources.put(m.getSourceSkuCode(),ref);
                identities.put(new Key(m.getExternalProductId(),m.getExternalOptionId()),
                    new Existing(ref,m.getSourceSkuCode(),m.getTargetCode(),s.getName(),s.getColor(),s.getSize()));
            }
        }
        for (var a : em.createQuery("from BarcodeAlias",BarcodeAlias.class).getResultList())
            barcodes.put(a.getBarcode(),Objects.requireNonNull(bySku.get(a.getSkuId())));
        return new Catalog(identities,sources,barcodes,targets);
    }

    String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    <T> T read(String value, Class<T> type) {
        try { return mapper.readValue(value,type); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    private void audit(String type, Long id, String action, Object before, Object after, String correlation) {
        em.persist(new AuditLog(type,id,action,"LOCAL_OPERATOR",before == null ? null : json(before),
            json(after),null,correlation,Instant.now()));
    }

    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"NOT_FOUND");
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Result preview(String code, List<JsonNode> input) {
        Store store = stores.findByCode(code).orElseThrow(ImportService::missing);
        var items = input.stream().map(Item::normalize).toList();
        var plans = Planner.plan(code,items,catalog(store.getId()));
        var job = new ImportJob(store.getId(),"PREVIEWED",now());
        em.persist(job);
        for (Plan plan : plans) {
            int i = plan.rowNo()-1;
            Item item = items.get(i);
            em.persist(new ImportRow(job.getId(),plan.rowNo(),json(input.get(i)),
                item.valid() ? json(item) : null,json(plan)));
        }
        Result result = detail(job.getId());
        audit("IMPORT_JOB",job.getId(),"PREVIEW",null,result.counts(),UUID.randomUUID().toString());
        return result;
    }

    private static Instant now() { return Instant.now().truncatedTo(ChronoUnit.MICROS); }

    private ImportJob job(long id) {
        return Optional.ofNullable(em.find(ImportJob.class,id)).orElseThrow(ImportService::missing);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result apply(long id) {
        if (guard.lockSingleton() == null) throw new IllegalStateException("Missing write_guard");
        ImportJob job = job(id);
        if ("APPLIED".equals(job.getStatus())) return detail(id);
        var batch = rows.findByJobIdOrderByRowNo(id);
        var items = batch.stream().map(r -> Item.normalize(read(r.getOriginalPayload(),JsonNode.class))).toList();
        Store store = em.find(Store.class,job.getStoreId());
        var plans = Planner.plan(store.getCode(),items,catalog(store.getId()));
        // Typed record equality ignores MySQL JSON object key ordering.
        if (!plans.equals(batch.stream().map(r -> read(r.getPreviewPlan(),Plan.class)).toList()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"STALE_PREVIEW");
        String correlation = UUID.randomUUID().toString();
        Instant at = now();
        for (Plan plan : plans) {
            int i = plan.rowNo()-1;
            ImportRow row = batch.get(i);
            Item item = items.get(i);
            Object before = plan;
            if (plan.action() == Action.UPDATE_NAME)
                before = Map.of("name",em.find(Sku.class,plan.existing().skuId()).getName(),"plan",plan);
            if (plan.action() == Action.REVIEW) {
                String original = row.getOriginalPayload();
                em.persist(new ExceptionCase(row.getId(),original,original,plan.errorCode(),"OPEN",at));
            }
            Long skuId = applyProduct(store,item,plan,at);
            row.apply(plan.action().name(),plan.errorCode(),plan.proposedTargetCode(),skuId);
            RowResult outcome = view(row);
            audit("IMPORT_ROW",row.getId(),"APPLY_ROW",before,
                plan.action() == Action.UPDATE_NAME ? Map.of("name",item.name(),"result",outcome) : outcome,correlation);
        }
        job.apply(at);
        Result result = detail(id);
        audit("IMPORT_JOB",id,"APPLY_JOB","PREVIEWED",result,correlation);
        return result;
    }

    Long applyProduct(Store store, Item item, Plan plan, Instant at) {
        Long skuId = plan.existing() == null ? null : plan.existing().skuId();
        switch (plan.action()) {
            case CREATE, AUTO_MAP -> {
                Sku sku = new Sku(item.name(),item.color(),item.size(),at,at);
                em.persist(sku);
                skuId = sku.getId();
                em.persist(new SourceMapping(store.getId(),skuId,item.externalProductId(),
                    item.externalOptionId(),item.sourceSkuCode(),plan.proposedTargetCode(),at));
                if (item.barcode() != null) em.persist(new BarcodeAlias(skuId,item.barcode(),at));
            }
            case UPDATE_NAME -> {
                Sku sku = em.find(Sku.class,skuId);
                sku.rename(item.name(),at);
            }
            case UNCHANGED -> { }
            case REVIEW, SKIP -> { return null; }
        }
        return skuId;
    }

    record RowResult(int rowNo, Action action, String errorCode, String message, String sourceSkuCode,
                     String proposedTargetCode, Long skuId, String appliedAction, String appliedTargetCode,
                     Long exceptionId) {}
    record Result(Long jobId, String status, List<RowResult> rows, Map<Action,Integer> counts, Instant appliedAt) {}

    private RowResult view(ImportRow row) {
        Plan p = read(row.getPreviewPlan(),Plan.class);
        String source = read(row.getOriginalPayload(),JsonNode.class).path("sourceSkuCode").textValue();
        Long exception = "REVIEW".equals(row.getAppliedAction())
            ? cases.findByImportRowId(row.getId()).orElseThrow().getId() : null;
        String message = switch (p.action()) {
            case CREATE -> "신규 상품, 원본 코드 사용";
            case AUTO_MAP -> "대상 코드 중복, 별도 코드 제안";
            case UPDATE_NAME -> "상품명만 변경";
            case UNCHANGED -> "등록 정보 일치";
            case SKIP -> "배치 안의 동일 입력";
            case REVIEW -> switch (p.errorCode()) {
                case "INVALID_FIELD" -> "필수값 또는 형식 오류";
                case "IDENTITY_CHANGE" -> "기존 상품의 고정 정보 변경";
                case "BATCH_IDENTITY_CONFLICT" -> "같은 상품과 옵션에 서로 다른 입력";
                case "SOURCE_CODE_CONFLICT" -> "판매처 내 상품코드 중복";
                case "BARCODE_CONFLICT" -> "다른 상품과 바코드 중복";
                default -> "사용 가능한 대상 코드 후보 없음";
            };
        };
        Long sku = row.getAppliedSkuId();
        if (row.getAppliedAction() == null && p.existing() != null) sku = p.existing().skuId();
        return new RowResult(p.rowNo(),p.action(),p.errorCode(),message,source == null ? null : source.strip(),
            p.proposedTargetCode(),sku,row.getAppliedAction(),row.getAppliedTargetCode(),exception);
    }

    @Transactional(readOnly = true)
    public Result detail(long id) {
        ImportJob job = job(id);
        var results = rows.findByJobIdOrderByRowNo(id).stream().map(this::view).toList();
        var counts = new EnumMap<Action,Integer>(Action.class);
        for (Action action : Action.values()) counts.put(action,0);
        results.forEach(r -> counts.merge(r.action(),1,Integer::sum));
        return new Result(id,job.getStatus(),results,counts,job.getAppliedAt());
    }

    @Transactional(readOnly = true)
    public Map<String,Object> list(String status, String store, int page, int size) {
        String from = " from ImportJob j join Store s on j.storeId=s.id where "+
            "(:status is null or j.status=:status) and (:store is null or s.code=:store)";
        var items = em.createQuery("select new map(j.id as jobId,s.code as storeCode,j.status as status,"+
            "j.createdAt as createdAt,j.appliedAt as appliedAt)"+from+" order by j.id desc",Map.class)
            .setParameter("status",status).setParameter("store",store)
            .setFirstResult(page*size).setMaxResults(size).getResultList();
        long total = em.createQuery("select count(j)"+from,Long.class)
            .setParameter("status",status).setParameter("store",store).getSingleResult();
        return Map.of("items",items,"page",page,"size",size,"total",total);
    }
}
