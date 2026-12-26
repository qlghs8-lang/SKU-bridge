package com.skubridge.imports;

import com.skubridge.persistence.*;
import com.skubridge.imports.Planner.*;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly=true)
public class ExceptionService {
    private final EntityManager em;
    private final ImportService imports;
    private final WriteGuardRepository guard;
    private final RetryAttemptRepository attempts;

    ExceptionService(EntityManager em, ImportService imports, WriteGuardRepository guard,
                     RetryAttemptRepository attempts) {
        this.em = em;
        this.imports = imports;
        this.guard = guard;
        this.attempts = attempts;
    }

    record Detail(Long id, Long importRowId, String storeCode, JsonNode originalPayload,
                  JsonNode workingPayload, String errorCode, String status, int attemptCount,
                  long version, String latestReason, Instant createdAt, Instant resolvedAt) {}
    record Outcome(String requestId, Action action, String errorCode, Long skuId, Long exceptionId,
                   String status, int attemptCount, long version) {}
    record Log(Long id, String targetType, Long targetId, String action, String actor,
               JsonNode before, JsonNode after, String reason, String correlationId, Instant occurredAt) {}

    private JsonNode node(String json) {
        return json == null ? null : imports.read(json,JsonNode.class);
    }

    private ExceptionCase find(long id) {
        return Optional.ofNullable(em.find(ExceptionCase.class,id)).orElseThrow(ImportService::missing);
    }

    private Long jobId(ExceptionCase c) {
        return em.find(ImportRow.class,c.getImportRowId()).getJobId();
    }

    private Store store(ExceptionCase c) {
        return em.find(Store.class,em.find(ImportJob.class,jobId(c)).getStoreId());
    }

    private Detail view(ExceptionCase c) {
        return new Detail(c.getId(),c.getImportRowId(),store(c).getCode(),node(c.getOriginalPayload()),
            node(c.getWorkingPayload()),c.getErrorCode(),c.getStatus(),c.getAttemptCount(),
            c.getVersion(),c.getLatestReason(),c.getCreatedAt(),c.getResolvedAt());
    }

    public Detail detail(long id) { return view(find(id)); }

    private <T> Map<String,Object> page(Class<T> type, String where, String order, Map<String,Object> params,
                                        int page, int size, Function<T,?> view) {
        String from = " from "+type.getSimpleName()+" x where "+where;
        var data = em.createQuery(from+" order by "+order,type);
        var count = em.createQuery("select count(x)"+from,Long.class);
        params.forEach((key,value) -> {
            data.setParameter(key,value);
            count.setParameter(key,value);
        });
        var items = data.setFirstResult(page*size).setMaxResults(size).getResultList();
        return Map.of("items",items.stream().map(view).toList(),"page",page,"size",size,"total",count.getSingleResult());
    }

    public Map<String,Object> list(String status, String errorCode, int page, int size) {
        var params = new HashMap<String,Object>();
        String where = "1=1";
        if (status != null) { where += " and x.status=:status"; params.put("status",status); }
        if (errorCode != null) { where += " and x.errorCode=:error"; params.put("error",errorCode); }
        return page(ExceptionCase.class,where,"x.id desc",params,page,size,this::view);
    }

    public Map<String,Object> logs(String action, String type, String correlation, Instant from, Instant to,
                                    int page, int size) {
        var params = new HashMap<String,Object>();
        String where = "1=1";
        if (action != null) { where += " and x.action=:action"; params.put("action",action); }
        if (type != null) { where += " and x.targetType=:type"; params.put("type",type); }
        if (correlation != null) { where += " and x.correlationId=:cid"; params.put("cid",correlation); }
        if (from != null) { where += " and x.occurredAt>=:start"; params.put("start",from); }
        if (to != null) { where += " and x.occurredAt<:end"; params.put("end",to); }
        return page(AuditLog.class,where,"x.occurredAt desc,x.id desc",params,page,size,
            a -> new Log(a.getId(),a.getTargetType(),a.getTargetId(),a.getAction(),a.getActor(),
                node(a.getBeforeJson()),node(a.getAfterJson()),a.getReason(),a.getCorrelationId(),a.getOccurredAt()));
    }

    private void lock() {
        if (guard.lockSingleton() == null) throw new IllegalStateException("Missing write_guard");
    }

    private ExceptionCase open(long id, long version) {
        var c = find(id);
        if (!"OPEN".equals(c.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"ALREADY_RESOLVED");
        if (version != c.getVersion())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"VERSION_CONFLICT");
        return c;
    }

    private void audit(long id, String action, Object before, Object after, String reason, String correlation) {
        em.persist(new AuditLog("EXCEPTION",id,action,"LOCAL_OPERATOR",imports.json(before),
            imports.json(after),reason,correlation,Instant.now()));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Detail edit(long id, long version, JsonNode payload, String reason) {
        lock();
        var c = open(id,version);
        var before = view(c);
        // Even an identical replacement is a versioned edit.
        int changed = em.createNativeQuery("""
            update exception_cases set working_payload=:payload, latest_reason=:reason, version=version+1
            where id=:id and version=:version and status='OPEN'
            """).setParameter("payload",imports.json(payload)).setParameter("reason",reason)
            .setParameter("id",id).setParameter("version",version).executeUpdate();
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,"VERSION_CONFLICT");
        em.refresh(c);
        var after = view(c);
        audit(id,"EDIT_EXCEPTION",before,after,reason,UUID.randomUUID().toString());
        return after;
    }

    private boolean claimed(ExceptionCase c, Item item) {
        var others = em.createQuery("""
            select e.workingPayload from ExceptionCase e join ImportRow r on r.id=e.importRowId
            where r.jobId=:job and e.id<>:id and e.status='OPEN'
            """,String.class).setParameter("job",jobId(c)).setParameter("id",c.getId()).getResultList();
        return others.stream().map(json -> Item.normalize(node(json))).anyMatch(other ->
            item.key().equals(other.key()) || item.sourceSkuCode().equals(other.sourceSkuCode()) ||
            (item.barcode()!=null && item.barcode().equals(other.barcode())));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Outcome retry(long id, long version, String requestId) {
        lock();
        var prior = attempts.findByExceptionIdAndRequestId(id,requestId);
        if (prior.isPresent()) return imports.read(prior.get().getOutcomeJson(),Outcome.class);
        var c = open(id,version);
        var before = view(c);
        Store store = store(c);
        Item item = Item.normalize(before.workingPayload());
        Plan plan = Planner.plan(store.getCode(),List.of(item),imports.catalog(store.getId())).get(0);
        if (item.valid() && claimed(c,item))
            plan = new Plan(1,Action.REVIEW,"OPEN_EXCEPTION_CONFLICT",null,plan.existing(),plan.conflicts());
        Instant at = Instant.now();
        Long sku = imports.applyProduct(store,item,plan,at);
        c.recordAttempt(plan.errorCode(),at);
        em.flush();
        var result = new Outcome(requestId,plan.action(),plan.errorCode(),sku,id,c.getStatus(),
            c.getAttemptCount(),c.getVersion());
        em.persist(new RetryAttempt(id,requestId,imports.json(result),at));
        audit(id,"RETRY_EXCEPTION",before,result,c.getLatestReason(),requestId);
        return result;
    }
}
