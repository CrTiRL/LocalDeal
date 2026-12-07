CREATE DATABASE IF NOT EXISTS localdeal CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE localdeal;

CREATE TABLE IF NOT EXISTS merchant_info (
    id BIGINT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(60) NOT NULL,
    address VARCHAR(255) NOT NULL,
    avg_price DECIMAL(10,2) NOT NULL DEFAULT 0,
    score DECIMAL(2,1) NOT NULL DEFAULT 0,
    open_hours VARCHAR(100) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_merchant_price CHECK(avg_price>=0),
    CONSTRAINT ck_merchant_score CHECK(score>=0 AND score<=5)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS seckill_voucher (
    id BIGINT PRIMARY KEY,
    merchant_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    pay_value DECIMAL(10,2) NOT NULL,
    actual_value DECIMAL(10,2) NOT NULL,
    stock INT NOT NULL,
    begin_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    version INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    KEY idx_voucher_merchant(merchant_id),
    CONSTRAINT fk_voucher_merchant FOREIGN KEY(merchant_id) REFERENCES merchant_info(id),
    CONSTRAINT ck_voucher_stock CHECK(stock>=0),
    CONSTRAINT ck_voucher_period CHECK(end_time>begin_time),
    CONSTRAINT ck_voucher_values CHECK(pay_value>=0 AND actual_value>=pay_value)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS voucher_order (
    id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    voucher_id BIGINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0待支付/1已支付/2超时已取消',
    pay_time DATETIME NULL,
    version INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_order_user_voucher(user_id,voucher_id),
    KEY idx_order_status_time(status,create_time),
    CONSTRAINT fk_order_voucher FOREIGN KEY(voucher_id) REFERENCES seckill_voucher(id),
    CONSTRAINT ck_order_status CHECK(status IN (0,1,2))
) ENGINE=InnoDB;
