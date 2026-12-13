-- =============================================================================
-- V2: Phase 2 foundation (SePay reconciliation, in-app notifications)
-- V1__init_phase1.sql is immutable; every Phase 2 schema change lives here.
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. bank_transactions: every verified SePay webhook delivery (idempotent)
-- ---------------------------------------------------------------------------
CREATE TABLE bank_transactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  provider VARCHAR(30) NOT NULL,
  provider_transaction_id VARCHAR(100) NOT NULL,
  bank_reference_code VARCHAR(100) NULL,
  account_number VARCHAR(50) NOT NULL,
  transfer_type VARCHAR(10) NOT NULL,
  amount DECIMAL(15,2) NOT NULL,
  content VARCHAR(1000) NULL,
  transaction_time DATETIME(6) NOT NULL,
  matched_reference_code VARCHAR(32) NULL,
  status VARCHAR(20) NOT NULL,
  review_note VARCHAR(500) NULL,
  resolved_by BIGINT NULL,
  resolved_at DATETIME(6) NULL,
  raw_payload JSON NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_bank_tx_provider_tx (provider, provider_transaction_id),
  KEY ix_bank_tx_status_time (status, transaction_time),
  KEY ix_bank_tx_transaction_time (transaction_time),
  KEY ix_bank_tx_matched_ref (matched_reference_code),
  CONSTRAINT fk_bank_tx_resolved_by FOREIGN KEY (resolved_by) REFERENCES users(id),
  CONSTRAINT ck_bank_tx_amount CHECK (amount > 0),
  CONSTRAINT ck_bank_tx_status CHECK (status IN ('MATCHED','NEEDS_REVIEW','IGNORED','RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------------------------------------------------------------------
-- 2. payments: allow SEPAY method and link a payment to its bank transaction
--    The V1 CHECK on `method` is unnamed (auto-named payments_chk_N), so its real
--    name is resolved from information_schema before it is dropped.
-- ---------------------------------------------------------------------------
SET @payments_method_ck := (
  SELECT tc.CONSTRAINT_NAME
  FROM information_schema.TABLE_CONSTRAINTS tc
  JOIN information_schema.CHECK_CONSTRAINTS cc
    ON cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA
   AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
  WHERE tc.TABLE_SCHEMA = DATABASE()
    AND tc.TABLE_NAME = 'payments'
    AND tc.CONSTRAINT_TYPE = 'CHECK'
    AND cc.CHECK_CLAUSE LIKE '%method%'
  LIMIT 1
);
SET @drop_payments_method_ck := CONCAT('ALTER TABLE payments DROP CHECK `', @payments_method_ck, '`');
PREPARE stmt_drop_payments_method_ck FROM @drop_payments_method_ck;
EXECUTE stmt_drop_payments_method_ck;
DEALLOCATE PREPARE stmt_drop_payments_method_ck;

ALTER TABLE payments
  ADD COLUMN bank_transaction_id BIGINT NULL AFTER resident_contribution_id,
  ADD UNIQUE KEY uk_payments_bank_tx (bank_transaction_id),
  ADD CONSTRAINT fk_payments_bank_tx FOREIGN KEY (bank_transaction_id) REFERENCES bank_transactions(id),
  ADD CONSTRAINT ck_payments_method CHECK (method IN ('CASH','BANK_TRANSFER','SEPAY'));

-- ---------------------------------------------------------------------------
-- 3. notifications + notification_recipients (in-app inbox)
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  content TEXT NOT NULL,
  type VARCHAR(20) NOT NULL,
  collection_period_id BIGINT NULL,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_notifications_created_at (created_at),
  KEY ix_notifications_period (collection_period_id),
  CONSTRAINT fk_notifications_period FOREIGN KEY (collection_period_id) REFERENCES collection_periods(id),
  CONSTRAINT fk_notifications_created_by FOREIGN KEY (created_by) REFERENCES users(id),
  CONSTRAINT ck_notifications_type CHECK (type IN ('GENERAL','BILLING_MONTHLY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notification_recipients (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  notification_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  read_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_notif_recipient (notification_id, user_id),
  KEY ix_notif_recipient_user_read (user_id, read_at),
  CONSTRAINT fk_notif_recipient_notification FOREIGN KEY (notification_id) REFERENCES notifications(id),
  CONSTRAINT fk_notif_recipient_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
