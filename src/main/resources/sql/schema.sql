-- ============================================================
-- 中医理疗馆预约系统（最小版）建表脚本 - MySQL 8.0
-- 5 张表：sys_user / therapist / therapy_item / schedule / appointment
-- ============================================================
CREATE DATABASE IF NOT EXISTS `tcm_mini` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `tcm_mini`;

DROP TABLE IF EXISTS `appointment`;
DROP TABLE IF EXISTS `schedule`;
DROP TABLE IF EXISTS `therapy_item`;
DROP TABLE IF EXISTS `therapist`;
DROP TABLE IF EXISTS `sys_user`;

CREATE TABLE `sys_user` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `phone`         VARCHAR(20)  NOT NULL COMMENT '手机号',
    `password_hash` VARCHAR(128) NOT NULL COMMENT 'BCrypt 密码哈希',
    `nickname`      VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    `role`          VARCHAR(20)  NOT NULL DEFAULT 'CUSTOMER' COMMENT 'CUSTOMER / ADMIN',
    `status`        TINYINT      NOT NULL DEFAULT 1 COMMENT '1-启用 0-禁用',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_phone` (`phone`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

CREATE TABLE `therapist` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(50)  NOT NULL COMMENT '姓名',
    `title`       VARCHAR(50)  DEFAULT NULL COMMENT '职称，如 高级理疗师',
    `specialty`   VARCHAR(255) DEFAULT NULL COMMENT '擅长方向',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1-在职 0-停用',
    `deleted`     TINYINT      NOT NULL DEFAULT 0,
    `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '理疗师表';

CREATE TABLE `therapy_item` (
    `id`               BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`             VARCHAR(100)   NOT NULL COMMENT '项目名称',
    `duration_minutes` INT            NOT NULL COMMENT '时长（分钟）',
    `price`            DECIMAL(10, 2) NOT NULL COMMENT '价格',
    `description`      VARCHAR(500)   DEFAULT NULL COMMENT '项目介绍',
    `status`           TINYINT        NOT NULL DEFAULT 1 COMMENT '1-上架 0-下架',
    `deleted`          TINYINT        NOT NULL DEFAULT 0,
    `created_at`       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '理疗项目表';

-- 排班表是防超卖的核心：同一理疗师同一日期同一开始时间只能有一条记录
CREATE TABLE `schedule` (
    `id`           BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    `therapist_id` BIGINT     NOT NULL COMMENT '理疗师ID',
    `work_date`    DATE       NOT NULL COMMENT '排班日期',
    `start_time`   TIME       NOT NULL COMMENT '开始时间',
    `end_time`     TIME       NOT NULL COMMENT '结束时间',
    `status`       VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT 'AVAILABLE-可约 BOOKED-已约 CLOSED-停诊',
    `deleted`      TINYINT    NOT NULL DEFAULT 0,
    `created_at`   DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`   DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_therapist_slot` (`therapist_id`, `work_date`, `start_time`),
    KEY `idx_date` (`work_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '排班表';

CREATE TABLE `appointment` (
    `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`      BIGINT      NOT NULL COMMENT '预约用户ID',
    `schedule_id`  BIGINT      NOT NULL COMMENT '排班ID',
    `therapist_id` BIGINT      NOT NULL COMMENT '理疗师ID',
    `item_id`      BIGINT      NOT NULL COMMENT '理疗项目ID',
    `appoint_date` DATE        NOT NULL COMMENT '预约日期',
    `start_time`   TIME        NOT NULL COMMENT '开始时间',
    `end_time`     TIME        NOT NULL COMMENT '结束时间',
    `status`       VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING-待确认 CONFIRMED-已确认 COMPLETED-已完成 CANCELLED-已取消',
    `remark`       VARCHAR(500) DEFAULT NULL COMMENT '备注',
    `deleted`      TINYINT     NOT NULL DEFAULT 0,
    `created_at`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user` (`user_id`),
    KEY `idx_schedule` (`schedule_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '预约订单表';

-- ---------------- 演示数据 ----------------
INSERT INTO `therapist` (`name`, `title`, `specialty`) VALUES
('张明', '高级理疗师', '颈椎病、腰椎间盘突出'),
('李静', '中医推拿师', '肩颈劳损、失眠调理'),
('王强', '康复理疗师', '运动损伤、关节疼痛');

INSERT INTO `therapy_item` (`name`, `duration_minutes`, `price`, `description`) VALUES
('中医推拿', 60, 128.00, '疏通经络、缓解肩颈腰背酸痛'),
('艾灸调理', 45, 98.00, '温经散寒、调理气血'),
('拔罐祛湿', 30, 68.00, '祛风散寒、行气活血'),
('刮痧理疗', 30, 78.00, '活血化瘀、缓解疲劳');

-- 每位理疗师未来 3 天各放 3 个号源
INSERT INTO `schedule` (`therapist_id`, `work_date`, `start_time`, `end_time`) VALUES
(1, CURDATE() + INTERVAL 1 DAY, '09:00:00', '10:00:00'),
(1, CURDATE() + INTERVAL 1 DAY, '10:00:00', '11:00:00'),
(1, CURDATE() + INTERVAL 1 DAY, '14:00:00', '15:00:00'),
(2, CURDATE() + INTERVAL 1 DAY, '09:00:00', '10:00:00'),
(2, CURDATE() + INTERVAL 1 DAY, '10:00:00', '11:00:00'),
(2, CURDATE() + INTERVAL 1 DAY, '15:00:00', '16:00:00'),
(3, CURDATE() + INTERVAL 1 DAY, '09:00:00', '10:00:00'),
(3, CURDATE() + INTERVAL 1 DAY, '14:00:00', '15:00:00'),
(3, CURDATE() + INTERVAL 1 DAY, '16:00:00', '17:00:00'),
(1, CURDATE() + INTERVAL 2 DAY, '09:00:00', '10:00:00'),
(1, CURDATE() + INTERVAL 2 DAY, '14:00:00', '15:00:00'),
(2, CURDATE() + INTERVAL 2 DAY, '10:00:00', '11:00:00'),
(2, CURDATE() + INTERVAL 2 DAY, '15:00:00', '16:00:00'),
(3, CURDATE() + INTERVAL 2 DAY, '09:00:00', '10:00:00'),
(3, CURDATE() + INTERVAL 2 DAY, '16:00:00', '17:00:00');
