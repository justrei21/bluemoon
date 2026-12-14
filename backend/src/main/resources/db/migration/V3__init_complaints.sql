-- Phase 3 / P3-01: resident complaints (Phản ánh cư dân).
-- Owner household and author are fixed server-side from the caller's PortalContext.

CREATE TABLE complaints (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  created_by_user_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  content TEXT NOT NULL,
  category VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  admin_response TEXT NULL,
  handled_by BIGINT NULL,
  handled_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_complaints_household_created (household_id, created_at),
  KEY ix_complaints_status_created (status, created_at),
  CONSTRAINT fk_complaints_household FOREIGN KEY (household_id) REFERENCES households(id),
  CONSTRAINT fk_complaints_created_by FOREIGN KEY (created_by_user_id) REFERENCES users(id),
  CONSTRAINT fk_complaints_handled_by FOREIGN KEY (handled_by) REFERENCES users(id),
  CONSTRAINT ck_complaints_status CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
  CONSTRAINT ck_complaints_category CHECK (category IN ('FACILITY','SECURITY','HYGIENE','NOISE','FEE','OTHER')),
  CONSTRAINT ck_complaints_title_not_blank CHECK (CHAR_LENGTH(TRIM(title)) > 0),
  CONSTRAINT ck_complaints_handled_pair CHECK ((handled_by IS NULL) = (handled_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
