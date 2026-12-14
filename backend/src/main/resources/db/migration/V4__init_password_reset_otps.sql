-- Phase 3 / P3-02: one-time password reset codes (SPEC 2.2).
-- The OTP is stored only as a BCrypt hash, expires after 5 minutes, is single-use and allows at most 5 wrong attempts.

CREATE TABLE password_reset_otps (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  otp_hash VARCHAR(100) NOT NULL,
  purpose VARCHAR(32) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  used_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_password_reset_otps_user_created (user_id, created_at),
  CONSTRAINT fk_password_reset_otps_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT ck_password_reset_otps_purpose CHECK (purpose = 'RESET_PASSWORD'),
  CONSTRAINT ck_password_reset_otps_attempts CHECK (attempt_count BETWEEN 0 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
