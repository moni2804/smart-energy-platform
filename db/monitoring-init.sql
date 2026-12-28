-- Monitoring Database - hourly energy history and replicated device ownership
CREATE TABLE IF NOT EXISTS device_owners (
    device_id CHAR(36) NOT NULL PRIMARY KEY,
    user_id   CHAR(36) NULL,
    INDEX idx_device_owners_user_id (user_id)
);

CREATE TABLE IF NOT EXISTS hourly_consumption (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    device_id CHAR(36) NOT NULL,
    user_id CHAR(36) NULL,
    hour_start DATETIME NOT NULL,
    energy_kwh DOUBLE NOT NULL DEFAULT 0,
    CONSTRAINT uk_device_hour UNIQUE (device_id, hour_start),
    INDEX idx_hourly_user_date (user_id, hour_start),
    INDEX idx_hourly_device_date (device_id, hour_start)
);
