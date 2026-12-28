-- PlateScan ANPR system-of-record schema (MySQL / MariaDB)

CREATE DATABASE IF NOT EXISTS `platescan`
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `platescan`;

-- ---------------------------------------------------------------------------
-- Accounts, roles and permissions
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS roles (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(50) NOT NULL,
  description VARCHAR(255) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_roles_name (name)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS permissions (
  id INT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(80) NOT NULL,
  description VARCHAR(255) NULL,
  UNIQUE KEY uq_permissions_code (code)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS role_permissions (
  role_id INT NOT NULL,
  permission_id INT NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
  CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(80) NOT NULL,
  email VARCHAR(190) NULL,
  full_name VARCHAR(190) NULL,
  password_hash VARCHAR(255) NOT NULL,
  role_id INT NOT NULL,
  status ENUM('active','disabled') NOT NULL DEFAULT 'active',
  last_login_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_users_username (username),
  KEY idx_users_role (role_id),
  CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL,
  token_hash CHAR(64) NOT NULL,
  device_id VARCHAR(120) NULL,
  device_name VARCHAR(190) NULL,
  user_agent VARCHAR(255) NULL,
  ip VARCHAR(64) NULL,
  expires_at DATETIME NOT NULL,
  revoked_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_refresh_hash (token_hash),
  KEY idx_refresh_user (user_id),
  CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Vehicles & documents
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS vehicles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  plate_number VARCHAR(32) NOT NULL,
  vehicle_make VARCHAR(120) NULL,
  vehicle_model VARCHAR(120) NULL,
  vehicle_type VARCHAR(80) NULL,
  vehicle_colour VARCHAR(80) NULL,
  chassis_number VARCHAR(120) NULL,
  engine_number VARCHAR(120) NULL,
  owner_name VARCHAR(190) NULL,
  owner_contact VARCHAR(190) NULL,
  owner_address VARCHAR(255) NULL,
  registration_date DATE NULL,
  status VARCHAR(50) NOT NULL DEFAULT 'active',
  raw_payload JSON NULL,
  last_checked_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_vehicles_plate (plate_number)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS documents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  vehicle_id BIGINT NOT NULL,
  document_type VARCHAR(120) NOT NULL,
  issue_date DATE NULL,
  expiry_date DATE NULL,
  status ENUM('valid','expired','expiring_soon') NOT NULL DEFAULT 'valid',
  renewal_date DATE NULL,
  data_source VARCHAR(120) NULL,
  duration_months INT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_document_vehicle_type (vehicle_id, document_type),
  KEY idx_documents_expiry (expiry_date),
  KEY idx_documents_status (status),
  CONSTRAINT fk_documents_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Search audit log
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS search_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id INT NULL,
  username VARCHAR(80) NULL,
  device_id VARCHAR(120) NULL,
  device_name VARCHAR(190) NULL,
  plate_number VARCHAR(32) NOT NULL,
  searched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  status VARCHAR(30) NOT NULL,
  result_summary VARCHAR(500) NULL,
  vehicle_id BIGINT NULL,
  latitude DECIMAL(10,7) NULL,
  longitude DECIMAL(10,7) NULL,
  location_accuracy_m DOUBLE NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_search_plate (plate_number),
  KEY idx_search_user (user_id),
  KEY idx_search_time (searched_at),
  KEY idx_search_status (status),
  KEY idx_search_vehicle (vehicle_id),
  KEY idx_search_device (device_id),
  CONSTRAINT fk_search_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
  CONSTRAINT fk_search_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Devices & push messages
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS devices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id VARCHAR(120) NOT NULL,
  device_name VARCHAR(190) NULL,
  model VARCHAR(190) NULL,
  os_version VARCHAR(80) NULL,
  app_version VARCHAR(40) NULL,
  status ENUM('active','suspended') NOT NULL DEFAULT 'active',
  suspended_at DATETIME NULL,
  suspended_reason VARCHAR(255) NULL,
  last_seen_at DATETIME NULL,
  last_seen_ip VARCHAR(64) NULL,
  latitude DECIMAL(10,7) NULL,
  longitude DECIMAL(10,7) NULL,
  location_accuracy_m DOUBLE NULL,
  location_updated_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_devices_device_id (device_id),
  KEY idx_devices_status (status),
  KEY idx_devices_last_seen (last_seen_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS message_templates (
  id INT AUTO_INCREMENT PRIMARY KEY,
  template_key VARCHAR(80) NOT NULL,
  category ENUM('admin','customer','predefined') NOT NULL DEFAULT 'predefined',
  title VARCHAR(190) NOT NULL,
  body VARCHAR(1000) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_message_templates_key (template_key)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS device_messages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id VARCHAR(120) NOT NULL,
  category ENUM('admin','customer','predefined') NOT NULL DEFAULT 'admin',
  title VARCHAR(190) NOT NULL,
  body VARCHAR(1000) NOT NULL,
  template_key VARCHAR(80) NULL,
  created_by INT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  delivered_at DATETIME NULL,
  read_at DATETIME NULL,
  KEY idx_messages_device (device_id),
  KEY idx_messages_read (read_at),
  KEY idx_messages_created (created_at),
  CONSTRAINT fk_messages_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE,
  CONSTRAINT fk_messages_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB;
