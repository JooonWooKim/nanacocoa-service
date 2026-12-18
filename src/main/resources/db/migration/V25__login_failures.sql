CREATE TABLE login_failures (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email_hash VARCHAR(64) NOT NULL UNIQUE,
    failures INT NOT NULL,
    expires_at_ms BIGINT NOT NULL
);
CREATE INDEX idx_login_failures_expiry ON login_failures (expires_at_ms);
