-- Run once against the existing datasage database with a schema administrator.
USE datasage;
CREATE TABLE IF NOT EXISTS auth_attempts (
    attempt_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    attempts INT UNSIGNED NOT NULL DEFAULT 0,
    window_started DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_auth_attempts_window (window_started)
) ENGINE=InnoDB;
-- Optional maintenance: DELETE FROM auth_attempts WHERE window_started < NOW() - INTERVAL 1 DAY;
