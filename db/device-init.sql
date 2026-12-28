
-- Device Database - Device Management
CREATE TABLE IF NOT EXISTS devices (
    id              CHAR(36)     NOT NULL PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    description     VARCHAR(255),
    manufacturer    VARCHAR(100),
    max_consumption DOUBLE       NOT NULL,
    user_id         CHAR(36)     NULL,
    INDEX idx_devices_user_id (user_id)
);
