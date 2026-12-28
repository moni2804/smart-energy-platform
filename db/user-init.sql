
-- User Database - User Management
CREATE TABLE IF NOT EXISTS users (
    id       CHAR(36)     NOT NULL PRIMARY KEY,
    username VARCHAR(50)  NOT NULL UNIQUE,
    name     VARCHAR(100) NOT NULL,
    email    VARCHAR(100),
    address  VARCHAR(255),
    age      INT,
    role     VARCHAR(20)  NOT NULL
);
