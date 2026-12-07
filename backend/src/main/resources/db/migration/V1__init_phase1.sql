CREATE TABLE residents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  full_name VARCHAR(150) NOT NULL,
  date_of_birth DATE NOT NULL,
  gender VARCHAR(10) NOT NULL,
  identity_number VARCHAR(30) NULL,
  phone VARCHAR(20) NULL,
  relationship_to_head VARCHAR(50) NOT NULL,
  residence_type VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_residents_identity (identity_number),
  KEY ix_residents_household (household_id, status),
  KEY ix_residents_name (full_name),
  CHECK (gender IN ('MALE','FEMALE','OTHER')),
  CHECK (residence_type IN ('PERMANENT','TEMPORARY')),
  CHECK (status IN ('ACTIVE','MOVED_OUT','DECEASED','INACTIVE'))
);

CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  full_name VARCHAR(150) NOT NULL,
  email VARCHAR(254) NOT NULL,
  phone VARCHAR(20) NOT NULL,
  role VARCHAR(10) NOT NULL,
  status VARCHAR(10) NOT NULL,
  token_version INT NOT NULL DEFAULT 0,
  resident_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_users_username (username),
  UNIQUE KEY uk_users_email (email),
  UNIQUE KEY uk_users_resident (resident_id),
  KEY ix_users_role_status (role, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (role IN ('ADMIN','USER')),
  CHECK (status IN ('PENDING','ACTIVE','REJECTED','LOCKED'))
);

CREATE TABLE floors (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  number INT NOT NULL,
  type VARCHAR(20) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_floors_number (number),
  CHECK (number BETWEEN 1 AND 30),
  CHECK (type IN ('KIOT','PODIUM','RESIDENTIAL','PENTHOUSE'))
);

CREATE TABLE apartments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  floor_id BIGINT NOT NULL,
  code VARCHAR(20) NOT NULL,
  area DECIMAL(15,2) NOT NULL,
  type VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_apartments_code (code),
  KEY ix_apartments_floor_status (floor_id, status),
  FOREIGN KEY (floor_id) REFERENCES floors(id),
  CHECK (area > 0),
  CHECK (type IN ('KIOT','STANDARD','PENTHOUSE')),
  CHECK (status IN ('NOT_HANDED_OVER','VACANT','OCCUPIED'))
);

CREATE TABLE households (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  apartment_id BIGINT NOT NULL,
  head_resident_id BIGINT NULL,
  code VARCHAR(30) NOT NULL,
  status VARCHAR(10) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  active_apartment_id BIGINT GENERATED ALWAYS AS
    (IF(status = 'ACTIVE' AND deleted = FALSE, apartment_id, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_households_code (code),
  UNIQUE KEY uk_households_active (active_apartment_id),
  KEY ix_households_apartment_dates (apartment_id, start_date, end_date),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  CHECK (status IN ('ACTIVE','ENDED')),
  CHECK (end_date IS NULL OR end_date >= start_date),
  CHECK (status <> 'ENDED' OR end_date IS NOT NULL)
);

ALTER TABLE residents
  ADD CONSTRAINT fk_residents_household FOREIGN KEY (household_id) REFERENCES households(id);
-- Bỏ khóa ngoại composite (head_resident_id, id) để không chặn TRANSFER khi hộ cũ đã ENDED;
-- quy tắc "chủ hộ thuộc chính hộ đó" được kiểm tra ở tầng Service kèm khóa dòng Household và Resident.
ALTER TABLE households
  ADD CONSTRAINT fk_households_head FOREIGN KEY (head_resident_id) REFERENCES residents(id);

CREATE TABLE residency_changes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  from_household_id BIGINT NULL,
  to_household_id BIGINT NULL,
  recorded_by BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL,
  effective_date DATE NOT NULL,
  reason VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_changes_resident_date (resident_id, effective_date),
  KEY ix_changes_type_date (type, effective_date),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  FOREIGN KEY (from_household_id) REFERENCES households(id),
  FOREIGN KEY (to_household_id) REFERENCES households(id),
  FOREIGN KEY (recorded_by) REFERENCES users(id),
  CHECK (type IN ('MOVE_IN','MOVE_OUT','TRANSFER','BIRTH','DEATH','HEAD_CHANGE','CORRECTION'))
);

CREATE TABLE temporary_residences (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  household_id BIGINT NOT NULL,
  from_date DATE NOT NULL,
  to_date DATE NOT NULL,
  permanent_address VARCHAR(500) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_tr_resident_dates (resident_id, from_date, to_date),
  KEY ix_tr_dates (from_date, to_date, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  FOREIGN KEY (household_id) REFERENCES households(id),
  CHECK (to_date >= from_date),
  CHECK (status IN ('ACTIVE','ENDED','CANCELLED'))
);

CREATE TABLE temporary_absences (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  from_date DATE NOT NULL,
  to_date DATE NOT NULL,
  destination VARCHAR(500) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_ta_resident_dates (resident_id, from_date, to_date),
  KEY ix_ta_dates (from_date, to_date, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (to_date >= from_date),
  CHECK (status IN ('ACTIVE','ENDED','CANCELLED'))
);

CREATE TABLE vehicles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  plate VARCHAR(20) NOT NULL,
  type VARCHAR(15) NOT NULL,
  registered_from DATE NOT NULL,
  registered_to DATE NULL,
  status VARCHAR(10) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  active_plate VARCHAR(20) GENERATED ALWAYS AS
    (IF(status = 'ACTIVE' AND deleted = FALSE, plate, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_vehicles_active_plate (active_plate),
  KEY ix_vehicles_household (household_id, status),
  KEY ix_vehicles_cutoff (registered_from, registered_to),
  FOREIGN KEY (household_id) REFERENCES households(id),
  CHECK (type IN ('MOTORBIKE','CAR')),
  CHECK (status IN ('ACTIVE','CANCELLED')),
  CHECK (registered_to IS NULL OR registered_to >= registered_from),
  CHECK (status <> 'CANCELLED' OR registered_to IS NOT NULL)
);

CREATE TABLE fee_types (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(30) NOT NULL,
  name VARCHAR(100) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_fee_types_code (code),
  CHECK (code IN ('SERVICE','MANAGEMENT','PARKING_MOTORBIKE','PARKING_CAR',
                  'ELECTRICITY','WATER','INTERNET'))
);

CREATE TABLE fee_rates (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  fee_type_id BIGINT NOT NULL,
  apartment_type VARCHAR(20) NULL,
  apartment_type_key VARCHAR(20) GENERATED ALWAYS AS (IFNULL(apartment_type, 'ALL')) STORED,
  unit_price DECIMAL(15,2) NOT NULL,
  effective_from DATE NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_fee_rates (fee_type_id, apartment_type_key, effective_from),
  FOREIGN KEY (fee_type_id) REFERENCES fee_types(id),
  CHECK (apartment_type IS NULL OR apartment_type IN ('KIOT','STANDARD','PENTHOUSE')),
  CHECK (unit_price > 0),
  CHECK (DAYOFMONTH(effective_from) = 1)
);

CREATE TABLE collection_periods (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  year SMALLINT NOT NULL,
  month TINYINT NOT NULL,
  due_date DATE NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_periods (year, month),
  CHECK (month BETWEEN 1 AND 12),
  CHECK (year BETWEEN 2000 AND 2100)
);

CREATE TABLE bills (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  apartment_id BIGINT NOT NULL,
  collection_period_id BIGINT NOT NULL,
  fee_type_id BIGINT NOT NULL,
  fee_rate_id BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  status VARCHAR(10) NOT NULL,
  due_date DATE NOT NULL,
  apartment_code VARCHAR(20) NOT NULL,
  unit_price DECIMAL(15,2) NULL,
  area DECIMAL(15,2) NULL,
  vehicle_count INT NULL,
  vehicle_plates TEXT NULL,
  usage_quantity DECIMAL(15,2) NULL,
  provider_notice_code VARCHAR(100) NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  cancel_reason VARCHAR(500) NULL,
  cancelled_at DATETIME(6) NULL,
  active_marker TINYINT GENERATED ALWAYS AS (IF(status = 'CANCELLED', NULL, 1)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_bills_active (apartment_id, collection_period_id, fee_type_id, active_marker),
  UNIQUE KEY uk_bills_reference (payment_reference_code),
  KEY ix_bills_household_status (household_id, status),
  KEY ix_bills_period_status (collection_period_id, status),
  KEY ix_bills_status_due (status, due_date),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  FOREIGN KEY (collection_period_id) REFERENCES collection_periods(id),
  FOREIGN KEY (fee_type_id) REFERENCES fee_types(id),
  FOREIGN KEY (fee_rate_id) REFERENCES fee_rates(id),
  CHECK (amount > 0),
  CHECK (status IN ('UNPAID','PAID','CANCELLED')),
  CHECK (status <> 'CANCELLED' OR (cancel_reason IS NOT NULL AND cancelled_at IS NOT NULL))
);

CREATE TABLE invoices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  apartment_id BIGINT NOT NULL,
  number VARCHAR(40) NOT NULL,
  total_amount DECIMAL(15,2) NOT NULL,
  status VARCHAR(10) NOT NULL,
  due_date DATE NOT NULL,
  apartment_code VARCHAR(20) NOT NULL,
  head_name VARCHAR(150) NOT NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  cancel_reason VARCHAR(500) NULL,
  cancelled_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_invoices_number (number),
  UNIQUE KEY uk_invoices_reference (payment_reference_code),
  KEY ix_invoices_household_status (household_id, status),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  CHECK (total_amount > 0),
  CHECK (status IN ('UNPAID','PAID','CANCELLED')),
  CHECK (status <> 'CANCELLED' OR (cancel_reason IS NOT NULL AND cancelled_at IS NOT NULL))
);

CREATE TABLE invoice_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_id BIGINT NOT NULL,
  bill_id BIGINT NOT NULL,
  fee_type_code VARCHAR(30) NOT NULL,
  amount DECIMAL(15,2) NOT NULL,
  unit_price DECIMAL(15,2) NULL,
  area DECIMAL(15,2) NULL,
  vehicle_count INT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  active_bill_id BIGINT GENERATED ALWAYS AS (IF(active = TRUE, bill_id, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_invoice_items_pair (invoice_id, bill_id),
  UNIQUE KEY uk_invoice_items_active_bill (active_bill_id),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  CHECK (amount > 0)
);

CREATE TABLE contribution_types (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(150) NOT NULL,
  description VARCHAR(1000) NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_contribution_types_name (name)
);

CREATE TABLE contributions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  contribution_type_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  target_amount DECIMAL(15,2) NULL,
  current_amount DECIMAL(15,2) NOT NULL DEFAULT 0,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_contributions_status_dates (status, start_date, end_date),
  FOREIGN KEY (contribution_type_id) REFERENCES contribution_types(id),
  CHECK (end_date >= start_date),
  CHECK (target_amount IS NULL OR target_amount > 0),
  CHECK (current_amount >= 0),
  CHECK (status IN ('ACTIVE','CLOSED','CANCELLED'))
);

CREATE TABLE resident_contributions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  contribution_id BIGINT NOT NULL,
  household_id BIGINT NOT NULL,
  resident_id BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  payer_name VARCHAR(150) NOT NULL,
  status VARCHAR(10) NOT NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  idempotency_key VARCHAR(64) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_rc_reference (payment_reference_code),
  UNIQUE KEY uk_rc_idempotency (idempotency_key),
  KEY ix_rc_contribution_status (contribution_id, status),
  KEY ix_rc_household (household_id),
  FOREIGN KEY (contribution_id) REFERENCES contributions(id),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (amount > 0),
  CHECK (status IN ('PENDING','PAID','CANCELLED'))
);

CREATE TABLE payments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_id BIGINT NULL,
  bill_id BIGINT NULL,
  resident_contribution_id BIGINT NULL,
  collected_by BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  method VARCHAR(20) NOT NULL,
  payer_name VARCHAR(150) NOT NULL,
  paid_at DATETIME(6) NOT NULL,
  note VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_payments_invoice (invoice_id),
  UNIQUE KEY uk_payments_bill (bill_id),
  UNIQUE KEY uk_payments_rc (resident_contribution_id),
  KEY ix_payments_paid_at (paid_at),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  FOREIGN KEY (resident_contribution_id) REFERENCES resident_contributions(id),
  FOREIGN KEY (collected_by) REFERENCES users(id),
  CONSTRAINT ck_payments_one_target CHECK (
    (invoice_id IS NOT NULL) + (bill_id IS NOT NULL)
    + (resident_contribution_id IS NOT NULL) = 1),
  CHECK (amount > 0),
  CHECK (method IN ('CASH','BANK_TRANSFER'))
);

CREATE TABLE payment_references (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL,
  invoice_id BIGINT NULL,
  bill_id BIGINT NULL,
  resident_contribution_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_refs_code (code),
  UNIQUE KEY uk_refs_invoice (invoice_id),
  UNIQUE KEY uk_refs_bill (bill_id),
  UNIQUE KEY uk_refs_rc (resident_contribution_id),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  FOREIGN KEY (resident_contribution_id) REFERENCES resident_contributions(id),
  CONSTRAINT ck_refs_one_target CHECK (
    (invoice_id IS NOT NULL) + (bill_id IS NOT NULL)
    + (resident_contribution_id IS NOT NULL) = 1),
  CHECK (code LIKE 'RF%')
);

CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  actor_user_id BIGINT NULL,
  action VARCHAR(60) NOT NULL,
  entity_type VARCHAR(60) NOT NULL,
  entity_id BIGINT NULL,
  detail JSON NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_audit_entity (entity_type, entity_id),
  KEY ix_audit_actor_time (actor_user_id, created_at),
  KEY ix_audit_time (created_at),
  FOREIGN KEY (actor_user_id) REFERENCES users(id)
);
