package com.skubridge.imports;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Planner {
    public enum Action { CREATE, AUTO_MAP, UPDATE_NAME, UNCHANGED, REVIEW, SKIP }
    public record Key(String product, String option) {}
    public record Item(String externalProductId, String externalOptionId, String sourceSkuCode,
                       String name, String color, String size, String barcode) {
        Key key() { return new Key(externalProductId, externalOptionId); }

        private static String field(JsonNode row, String key, String fallback) {
            JsonNode v = row.path(key);
            if (v.isNull() || v.isMissingNode()) return fallback;
            if (!v.isTextual()) return null;
            return v.textValue().strip();
        }

        static Item normalize(JsonNode row) {
            String barcode = field(row, "barcode", "");
            // Keep other claims available to retries even for a non-string barcode.
            return new Item(field(row,"externalProductId",null), field(row,"externalOptionId",null),
                field(row,"sourceSkuCode",null), field(row,"name",null),
                field(row,"color","DEFAULT"), field(row,"size","DEFAULT"),
                barcode == null ? "" : barcode.isEmpty() ? null : barcode);
        }

        private static boolean label(String s, int limit) {
            return s != null && !s.isEmpty() && s.codePointCount(0,s.length()) <= limit;
        }

        boolean valid() {
            return Arrays.asList(externalProductId,externalOptionId,sourceSkuCode).stream()
                .allMatch(s -> s != null && s.matches("[a-zA-Z0-9._-]{1,64}"))
                && label(name,200) && label(color,50) && label(size,50)
                && (barcode == null || barcode.matches("[0-9]{1,32}"));
        }
    }

    public record Ref(long mappingId, long skuId, long version) {}
    public record Existing(Ref ref, String source, String target, String name, String color, String size) {}
    public record Catalog(Map<Key,Existing> identities, Map<String,Ref> sources,
                          Map<String,Ref> barcodes, Map<String,Ref> targets) {}
    public record Plan(int rowNo, Action action, String errorCode, String proposedTargetCode,
                       Ref existing, List<Ref> conflicts) {}

    private static final class Row {
        final int no;
        final Item item;
        Existing old;
        Plan plan;
        final List<Ref> conflicts = new ArrayList<>();

        Row(int no, Item item) {
            this.no = no;
            this.item = item;
            if (!item.valid()) review("INVALID_FIELD");
        }
        void finish(Action action, String error, String target) {
            plan = new Plan(no,action,error,target,old == null ? null : old.ref,List.copyOf(conflicts));
        }
        void review(String error) { finish(Action.REVIEW,error,null); }
    }

    private static void checkClaims(List<Row> rows, Function<Item,String> field,
                                    Map<String,Ref> owners, String error) {
        var groups = rows.stream().filter(r -> r.plan == null && field.apply(r.item) != null)
            .collect(Collectors.groupingBy(r -> field.apply(r.item)));
        groups.forEach((value, group) -> {
            Ref owner = owners.get(value);
            for (Row row : group) {
                boolean foreign = owner != null && (row.old == null || !owner.equals(row.old.ref));
                if (foreign) row.conflicts.add(owner);
                if (foreign || group.size() > 1) row.review(error);
            }
        });
    }

    public static List<Plan> plan(String store, List<Item> items, Catalog catalog) {
        List<Row> rows = new ArrayList<>();
        for (Item item : items) rows.add(new Row(rows.size()+1,item));
        var groups = rows.stream().filter(r -> r.plan == null)
            .collect(Collectors.groupingBy(r -> r.item.key()));
        for (var group : groups.values()) {
            Item first = group.get(0).item;
            if (group.stream().anyMatch(r -> !first.equals(r.item))) {
                group.forEach(r -> r.review("BATCH_IDENTITY_CONFLICT"));
                continue;
            }
            group.stream().skip(1).forEach(r -> r.finish(Action.SKIP,"BATCH_DUPLICATE",null));
            Row row = group.get(0);
            Existing old = row.old = catalog.identities.get(first.key());
            if (old != null && (!old.source.equals(first.sourceSkuCode) || !old.color.equals(first.color)
                || !old.size.equals(first.size) || (first.barcode != null &&
                    !old.ref.equals(catalog.barcodes.get(first.barcode))))) row.review("IDENTITY_CHANGE");
        }
        checkClaims(rows,Item::sourceSkuCode,catalog.sources,"SOURCE_CODE_CONFLICT");
        checkClaims(rows,Item::barcode,catalog.barcodes,"BARCODE_CONFLICT");
        Set<String> reserved = new HashSet<>();
        for (Row row : rows) {
            if (row.plan != null) continue;
            if (row.old != null) {
                row.finish(row.old.name.equals(row.item.name) ? Action.UNCHANGED : Action.UPDATE_NAME,
                    null,row.old.target);
                continue;
            }
            for (int attempt = -1; attempt < 10; attempt++) {
                String code = attempt < 0 ? row.item.sourceSkuCode : candidate(store,row.item.key(),attempt);
                Ref owner = catalog.targets.get(code);
                if (owner != null) row.conflicts.add(owner);
                else if (reserved.add(code)) {
                    row.finish(attempt < 0 ? Action.CREATE : Action.AUTO_MAP,null,code);
                    break;
                }
            }
            if (row.plan == null) row.review("TARGET_CODE_EXHAUSTED");
        }
        return rows.stream().map(r -> r.plan).toList();
    }

    static String candidate(String store, Key key, int attempt) {
        String input = store+"|"+key.product+"|"+key.option+"|"+attempt;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return "EC-"+store+"-"+HexFormat.of().formatHex(hash,0,10);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

