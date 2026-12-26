package com.skubridge.dashboard;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class DashboardService {
    record ErrorCount(String errorCode, long count) {}
    record Job(long jobId, String storeCode, String status, Instant createdAt, Instant appliedAt) {}
    record Summary(long appliedJobs, long appliedRows, long autoMappedRows, long unchangedRows,
                   long openExceptions, long resolvedExceptions, long totalSkus, double autoMappingRate,
                   List<ErrorCount> exceptionByError, List<Job> recentJobs) {}

    private final JdbcTemplate db;

    DashboardService(JdbcTemplate db) { this.db = db; }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary() {
        var errors = db.query("""
            SELECT error_code, COUNT(*) AS n FROM exception_cases
            WHERE status = 'OPEN' GROUP BY error_code ORDER BY n DESC, error_code
            """, (rs, i) -> new ErrorCount(rs.getString(1), rs.getLong(2)));
        var recent = db.query("""
            SELECT j.id, s.code, j.status, j.created_at, j.applied_at
            FROM import_jobs j JOIN stores s ON s.id = j.store_id
            ORDER BY j.created_at DESC, j.id DESC LIMIT 5
            """, (rs, i) -> new Job(rs.getLong(1), rs.getString(2), rs.getString(3),
                utc(rs.getObject(4, LocalDateTime.class)), utc(rs.getObject(5, LocalDateTime.class))));
        return db.queryForObject("""
            SELECT COUNT(DISTINCT j.id) AS jobs, COUNT(r.id) AS total,
                   COUNT(CASE WHEN r.applied_action = 'AUTO_MAP' THEN 1 END) AS mapped,
                   COUNT(CASE WHEN r.applied_action = 'UNCHANGED' THEN 1 END) AS unchanged,
                   (SELECT COUNT(*) FROM exception_cases WHERE status = 'RESOLVED') AS resolved,
                   (SELECT COUNT(*) FROM skus) AS skus
            FROM import_jobs j LEFT JOIN import_rows r ON r.job_id = j.id
            WHERE j.status = 'APPLIED'
            """, (rs, i) -> {
                long total = rs.getLong("total"), mapped = rs.getLong("mapped");
                return new Summary(rs.getLong("jobs"), total, mapped, rs.getLong("unchanged"),
                    errors.stream().mapToLong(ErrorCount::count).sum(), rs.getLong("resolved"),
                    rs.getLong("skus"), total == 0 ? 0 : 100.0 * mapped / total, errors, recent);
            });
    }

    private static Instant utc(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
