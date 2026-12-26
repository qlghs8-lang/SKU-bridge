CREATE TABLE stores (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE skus (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    color VARCHAR(50) NOT NULL,
    size VARCHAR(50) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE source_mappings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id BIGINT NOT NULL,
    sku_id BIGINT NOT NULL UNIQUE,
    external_product_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    external_option_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    source_sku_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    target_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    created_at DATETIME(6) NOT NULL,
    UNIQUE (store_id, external_product_id, external_option_id),
    UNIQUE (store_id, source_sku_code),
    INDEX (source_sku_code),
    FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT,
    FOREIGN KEY (sku_id) REFERENCES skus(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE barcode_aliases (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku_id BIGINT NOT NULL,
    barcode VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (sku_id) REFERENCES skus(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE import_jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id BIGINT NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL CHECK (status IN ('PREVIEWED', 'APPLIED')),
    created_at DATETIME(6) NOT NULL,
    applied_at DATETIME(6),
    FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE import_rows (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_id BIGINT NOT NULL,
    row_no INT NOT NULL,
    original_payload JSON NOT NULL,
    normalized_payload JSON,
    preview_plan JSON NOT NULL,
    applied_action VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin,
    applied_error_code VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin,
    applied_target_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin,
    applied_sku_id BIGINT,
    UNIQUE (job_id, row_no),
    FOREIGN KEY (job_id) REFERENCES import_jobs(id) ON DELETE RESTRICT,
    FOREIGN KEY (applied_sku_id) REFERENCES skus(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE exception_cases (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    import_row_id BIGINT NOT NULL UNIQUE,
    original_payload JSON NOT NULL,
    working_payload JSON NOT NULL,
    error_code VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL CHECK (status IN ('OPEN', 'RESOLVED')),
    attempt_count INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6),
    latest_reason VARCHAR(500),
    INDEX (status, error_code),
    FOREIGN KEY (import_row_id) REFERENCES import_rows(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE retry_attempts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    exception_id BIGINT NOT NULL,
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    outcome_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    UNIQUE (exception_id, request_id),
    FOREIGN KEY (exception_id) REFERENCES exception_cases(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    target_id BIGINT,
    action VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    actor VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    before_json JSON,
    after_json JSON,
    reason VARCHAR(500),
    correlation_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    INDEX (occurred_at),
    INDEX (correlation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE write_guard (
    id INT PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO write_guard (id) VALUES (1);
