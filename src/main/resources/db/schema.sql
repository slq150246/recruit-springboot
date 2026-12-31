-- 文件说明：数据库结构初始化脚本：创建账号、资料、岗位、投递、会话、审核、AI 和字典等业务表。
-- 实现说明：此文件为数据库结构初始化脚本，具体表和索引均在下方创建。

-- AI 招聘平台 MVP 数据库结构（MySQL 8，手工执行，Flyway 暂不启用）
-- 所有表使用 IF NOT EXISTS，应用每次启动会执行本文件。

CREATE TABLE IF NOT EXISTS user_account (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  phone VARCHAR(20) NOT NULL,
  email VARCHAR(128) DEFAULT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(64) NOT NULL DEFAULT '',
  avatar_url VARCHAR(512) DEFAULT NULL,
  user_type VARCHAR(16) NOT NULL COMMENT 'CANDIDATE/RECRUITER/ADMIN/AUDITOR',
  auditor_permissions VARCHAR(255) DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  last_login_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_phone (phone),
  KEY idx_user_type_status (user_type, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_consent (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  terms_version VARCHAR(32) NOT NULL,
  privacy_version VARCHAR(32) NOT NULL,
  consented_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_consent_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_auth_state (
  user_id BIGINT UNSIGNED NOT NULL,
  token_invalid_before BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS candidate_profile (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  real_name VARCHAR(64) DEFAULT NULL,
  current_city VARCHAR(64) DEFAULT NULL,
  education VARCHAR(32) DEFAULT NULL,
  major VARCHAR(128) DEFAULT NULL,
  work_years DECIMAL(4,1) DEFAULT NULL,
  current_title VARCHAR(128) DEFAULT NULL,
  current_company VARCHAR(255) DEFAULT NULL,
  job_intent VARCHAR(255) DEFAULT NULL,
  skills JSON DEFAULT NULL,
  resume_file_id BIGINT UNSIGNED DEFAULT NULL,
  resume_text LONGTEXT,
  resume_json JSON DEFAULT NULL,
  resume_visibility VARCHAR(24) NOT NULL DEFAULT 'PRIVATE',
  consent_ai_at DATETIME(3) DEFAULT NULL,
  consent_search_at DATETIME(3) DEFAULT NULL,
  completeness TINYINT UNSIGNED NOT NULL DEFAULT 0,
  last_active_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_candidate_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS candidate_resume_version (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  candidate_id BIGINT UNSIGNED NOT NULL,
  name VARCHAR(100) NOT NULL,
  structured_json LONGTEXT,
  resume_text LONGTEXT,
  file_id BIGINT UNSIGNED DEFAULT NULL,
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_resume_version_candidate (candidate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS candidate_preference (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  candidate_id BIGINT UNSIGNED NOT NULL,
  expected_titles JSON DEFAULT NULL,
  expected_industries JSON DEFAULT NULL,
  cities JSON DEFAULT NULL,
  salary_min INT DEFAULT NULL,
  salary_max INT DEFAULT NULL,
  work_modes JSON DEFAULT NULL,
  accept_outsourcing TINYINT(1) NOT NULL DEFAULT 1,
  accept_dispatch TINYINT(1) NOT NULL DEFAULT 1,
  accept_headhunter TINYINT(1) NOT NULL DEFAULT 1,
  exclude_company_ids JSON DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_pref_candidate (candidate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name VARCHAR(255) NOT NULL,
  unified_social_credit_code VARCHAR(32) DEFAULT NULL,
  company_type VARCHAR(16) NOT NULL DEFAULT 'GENERAL' COMMENT 'GENERAL/HR_SERVICE',
  industry VARCHAR(64) DEFAULT NULL,
  industries VARCHAR(512) DEFAULT NULL,
  size VARCHAR(32) DEFAULT NULL,
  city VARCHAR(64) DEFAULT NULL,
  address VARCHAR(255) DEFAULT NULL,
  website VARCHAR(255) DEFAULT NULL,
  logo_url VARCHAR(512) DEFAULT NULL,
  description TEXT,
  verified_status VARCHAR(16) NOT NULL DEFAULT 'UNVERIFIED' COMMENT 'UNVERIFIED/PENDING/VERIFIED/REJECTED',
  verified_at DATETIME(3) DEFAULT NULL,
  archived_at DATETIME(3) DEFAULT NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_company_credit (unified_social_credit_code),
  KEY idx_company_type (company_type),
  KEY idx_company_verified (verified_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_verification (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  submitted_by_user_id BIGINT UNSIGNED NOT NULL,
  business_license_file_id BIGINT UNSIGNED NOT NULL,
  business_license_name VARCHAR(255) DEFAULT NULL,
  authorization_file_id BIGINT UNSIGNED DEFAULT NULL,
  authorization_name VARCHAR(255) DEFAULT NULL,
  note VARCHAR(500) DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
  reviewer_user_id BIGINT UNSIGNED DEFAULT NULL,
  review_note VARCHAR(500) DEFAULT NULL,
  submitted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  reviewed_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_company_verification_company (company_id, id),
  KEY idx_company_verification_status (status, submitted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_verification_assessment (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  verification_id BIGINT UNSIGNED NOT NULL,
  company_id BIGINT UNSIGNED NOT NULL,
  provider VARCHAR(32) NOT NULL DEFAULT 'RULE',
  credit_code VARCHAR(32) DEFAULT NULL,
  risk_score INT NOT NULL DEFAULT 0,
  decision VARCHAR(24) NOT NULL COMMENT 'AUTO_APPROVED/MANUAL_REVIEW',
  sampled TINYINT(1) NOT NULL DEFAULT 0,
  reasons JSON DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_verification_assessment_verification (verification_id),
  KEY idx_verification_assessment_company (company_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_verification_reminder (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  reminder_type VARCHAR(16) NOT NULL COMMENT 'EXPIRING_30D',
  cycle_verified_at DATETIME(3) NOT NULL,
  sent_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_company_verification_reminder (company_id, reminder_type, cycle_verified_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_invite (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  code VARCHAR(32) NOT NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/USED/REVOKED/EXPIRED',
  expires_at DATETIME(3) NOT NULL,
  used_by_user_id BIGINT UNSIGNED DEFAULT NULL,
  used_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_company_invite_code (code),
  KEY idx_company_invite_company (company_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS recruiter_profile (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  company_id BIGINT UNSIGNED NOT NULL,
  real_name VARCHAR(64) DEFAULT NULL,
  job_title VARCHAR(64) DEFAULT NULL,
  work_phone VARCHAR(20) DEFAULT NULL,
  is_company_admin TINYINT(1) NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  last_effective_action_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_recruiter_user (user_id),
  KEY idx_recruiter_company (company_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  recruiter_id BIGINT UNSIGNED NOT NULL,
  title VARCHAR(200) NOT NULL,
  position_name VARCHAR(100) NOT NULL DEFAULT '' COMMENT '标准岗位分类',
  description TEXT,
  responsibilities TEXT,
  requirements TEXT,
  skills JSON DEFAULT NULL,
  industry VARCHAR(64) DEFAULT NULL,
  city VARCHAR(64) DEFAULT NULL,
  district VARCHAR(64) DEFAULT NULL,
  address VARCHAR(255) DEFAULT NULL,
  work_mode VARCHAR(16) NOT NULL DEFAULT 'ONSITE' COMMENT 'ONSITE/HYBRID/REMOTE',
  employment_type VARCHAR(16) DEFAULT NULL COMMENT 'DIRECT/OUTSOURCING/DISPATCH/HEADHUNTER',
  declaration_status VARCHAR(24) NOT NULL DEFAULT 'SELF_DECLARED',
  contract_signer VARCHAR(255) DEFAULT NULL,
  client_name VARCHAR(255) DEFAULT NULL,
  work_site_type VARCHAR(24) DEFAULT NULL COMMENT 'COMPANY_OFFICE/CLIENT_SITE/REMOTE/OTHER',
  salary_min INT DEFAULT NULL COMMENT '元/月',
  salary_max INT DEFAULT NULL COMMENT '元/月',
  salary_months TINYINT UNSIGNED NOT NULL DEFAULT 12,
  headcount INT UNSIGNED NOT NULL DEFAULT 1,
  education VARCHAR(32) DEFAULT NULL,
  experience_min TINYINT UNSIGNED DEFAULT NULL,
  experience_max TINYINT UNSIGNED DEFAULT NULL,
  benefits JSON DEFAULT NULL,
  lifecycle_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/PAUSED/CLOSED/EXPIRED',
  moderation_status VARCHAR(24) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/PENDING_REVIEW/SUSPENDED/REMOVED',
  activity_level VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/LOW/DORMANT',
  last_effective_action_at DATETIME(3) DEFAULT NULL,
  last_renewed_at DATETIME(3) DEFAULT NULL,
  expires_at DATETIME(3) DEFAULT NULL,
  published_at DATETIME(3) DEFAULT NULL,
  closed_at DATETIME(3) DEFAULT NULL,
  applications_30d INT UNSIGNED NOT NULL DEFAULT 0,
  handled_applications_30d INT UNSIGNED NOT NULL DEFAULT 0,
  interviews_30d INT UNSIGNED NOT NULL DEFAULT 0,
  reply_rate_30d DECIMAL(5,2) DEFAULT NULL,
  oldest_unhandled_application_at DATETIME(3) DEFAULT NULL,
  duplicate_group_id BIGINT UNSIGNED DEFAULT NULL,
  search_text TEXT,
  embedding_version VARCHAR(32) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_job_company (company_id, lifecycle_status),
  KEY idx_job_recruiter (recruiter_id),
  KEY idx_job_expire (lifecycle_status, expires_at),
  KEY idx_job_search (lifecycle_status, moderation_status, activity_level, city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE message MODIFY COLUMN content_type VARCHAR(32) NOT NULL DEFAULT 'TEXT';

CREATE TABLE IF NOT EXISTS job_application (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  job_id BIGINT UNSIGNED NOT NULL,
  candidate_id BIGINT UNSIGNED NOT NULL,
  resume_snapshot JSON DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED/VIEWED/SCREENING/INTERVIEW/OFFER/HIRED/REJECTED/WITHDRAWN',
  source VARCHAR(32) NOT NULL DEFAULT 'SEARCH',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  viewed_at DATETIME(3) DEFAULT NULL,
  responded_at DATETIME(3) DEFAULT NULL,
  last_status_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_application_job_candidate (job_id, candidate_id),
  KEY idx_application_candidate (candidate_id, created_at),
  KEY idx_application_job_status (job_id, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS file_object (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  owner_user_id BIGINT UNSIGNED NOT NULL,
  purpose VARCHAR(24) NOT NULL COMMENT 'RESUME/AVATAR/LOGO/EVIDENCE/OTHER',
  original_name VARCHAR(255) DEFAULT NULL,
  storage_path VARCHAR(512) NOT NULL COMMENT '相对存储根目录的路径',
  file_type VARCHAR(16) NOT NULL COMMENT 'IMAGE/TEXT/DOCUMENT',
  mime_type VARCHAR(128) DEFAULT NULL,
  size_bytes BIGINT UNSIGNED DEFAULT NULL,
  sha256 CHAR(64) DEFAULT NULL,
  access_level VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  retention_until DATE DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_file_owner (owner_user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_report (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  reporter_user_id BIGINT UNSIGNED NOT NULL,
  target_type VARCHAR(16) NOT NULL COMMENT 'JOB/COMPANY/RECRUITER/CANDIDATE/MESSAGE',
  target_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED DEFAULT NULL,
  reason_type VARCHAR(32) NOT NULL,
  description TEXT,
  job_snapshot JSON DEFAULT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',
  ai_confidence DECIMAL(5,2) DEFAULT NULL,
  ai_result JSON DEFAULT NULL,
  auto_actioned TINYINT(1) NOT NULL DEFAULT 0,
  human_review_required TINYINT(1) NOT NULL DEFAULT 1,
  assigned_reviewer_id BIGINT UNSIGNED DEFAULT NULL,
  resolution_action VARCHAR(32) DEFAULT NULL,
  resolution_note TEXT,
  resolved_by BIGINT UNSIGNED DEFAULT NULL,
  resolved_at DATETIME(3) DEFAULT NULL,
  second_reviewer_id BIGINT UNSIGNED DEFAULT NULL,
  second_reviewed_at DATETIME(3) DEFAULT NULL,
  second_review_note TEXT,
  pending_violation_type VARCHAR(32) DEFAULT NULL,
  merged_into_report_id BIGINT UNSIGNED DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_report_status (status, created_at),
  KEY idx_report_job (job_id, status),
  KEY idx_report_reporter (reporter_user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS report_evidence (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  report_id BIGINT UNSIGNED NOT NULL,
  file_object_id BIGINT UNSIGNED NOT NULL,
  uploader_user_id BIGINT UNSIGNED NOT NULL,
  ocr_text MEDIUMTEXT,
  masked_text MEDIUMTEXT,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_evidence_report (report_id),
  KEY idx_evidence_file (file_object_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS violation (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED DEFAULT NULL,
  report_id BIGINT UNSIGNED DEFAULT NULL,
  violation_type VARCHAR(32) NOT NULL,
  description TEXT,
  status VARCHAR(16) NOT NULL DEFAULT 'CONFIRMED',
  confirmed_by BIGINT UNSIGNED DEFAULT NULL,
  confirmed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  revoked_by BIGINT UNSIGNED DEFAULT NULL,
  revoked_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_violation_company (company_id, status, confirmed_at),
  KEY idx_violation_report (report_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS penalty (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  subject_type VARCHAR(16) NOT NULL DEFAULT 'COMPANY',
  subject_id BIGINT UNSIGNED NOT NULL,
  company_id BIGINT UNSIGNED NOT NULL,
  violation_id BIGINT UNSIGNED DEFAULT NULL,
  penalty_type VARCHAR(32) NOT NULL,
  duration_days INT UNSIGNED NOT NULL DEFAULT 0,
  start_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  end_at DATETIME(3) DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  reason VARCHAR(512) DEFAULT NULL,
  created_by BIGINT UNSIGNED DEFAULT NULL,
  revoked_by BIGINT UNSIGNED DEFAULT NULL,
  revoked_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_penalty_company (company_id, status),
  KEY idx_penalty_end (status, end_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS appeal (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  penalty_id BIGINT UNSIGNED NOT NULL,
  violation_id BIGINT UNSIGNED DEFAULT NULL,
  company_id BIGINT UNSIGNED NOT NULL,
  appellant_user_id BIGINT UNSIGNED NOT NULL,
  reason TEXT,
  evidence JSON DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  resolved_by BIGINT UNSIGNED DEFAULT NULL,
  resolution_note TEXT,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  resolved_at DATETIME(3) DEFAULT NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_appeal_penalty (penalty_id),
  KEY idx_appeal_company (company_id, status),
  KEY idx_appeal_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS outbox_event (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  aggregate_type VARCHAR(32) NOT NULL,
  aggregate_id BIGINT UNSIGNED NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  payload JSON DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  retry_count INT UNSIGNED NOT NULL DEFAULT 0,
  last_error VARCHAR(512) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  published_at DATETIME(3) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_outbox_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_task (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  task_type VARCHAR(64) NOT NULL,
  subject_type VARCHAR(32) NOT NULL,
  subject_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  model VARCHAR(128) DEFAULT NULL,
  prompt_version VARCHAR(64) DEFAULT NULL,
  input_hash CHAR(64) DEFAULT NULL,
  result JSON DEFAULT NULL,
  confidence DECIMAL(5,2) DEFAULT NULL,
  error_message VARCHAR(512) DEFAULT NULL,
  prompt_tokens INT UNSIGNED DEFAULT NULL,
  completion_tokens INT UNSIGNED DEFAULT NULL,
  latency_ms INT UNSIGNED DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  finished_at DATETIME(3) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_ai_subject (subject_type, subject_id),
  KEY idx_ai_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS audit_log (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  actor_user_id BIGINT UNSIGNED DEFAULT NULL,
  actor_type VARCHAR(16) NOT NULL,
  action VARCHAR(64) NOT NULL,
  target_type VARCHAR(32) DEFAULT NULL,
  target_id BIGINT UNSIGNED DEFAULT NULL,
  detail JSON DEFAULT NULL,
  ip VARCHAR(45) DEFAULT NULL,
  trace_id VARCHAR(64) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_audit_target (target_type, target_id, created_at),
  KEY idx_audit_actor (actor_user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS candidate_feedback (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  candidate_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED NOT NULL,
  feedback_type VARCHAR(32) NOT NULL,
  reason_codes JSON DEFAULT NULL,
  comment VARCHAR(500) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_feedback_candidate_job_type (candidate_id, job_id, feedback_type),
  KEY idx_feedback_job_type (job_id, feedback_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS conversation (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  job_id BIGINT UNSIGNED NOT NULL,
  candidate_id BIGINT UNSIGNED NOT NULL,
  recruiter_id BIGINT UNSIGNED NOT NULL,
  last_message_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_conversation_job_candidate (job_id, candidate_id),
  KEY idx_conversation_candidate (candidate_id, last_message_at),
  KEY idx_conversation_recruiter (recruiter_id, last_message_at),
  KEY idx_conversation_activity (last_message_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS message (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  conversation_id BIGINT UNSIGNED NOT NULL,
  sender_user_id BIGINT UNSIGNED NOT NULL,
  sender_role VARCHAR(16) NOT NULL COMMENT 'CANDIDATE/RECRUITER/SYSTEM',
  content MEDIUMTEXT NOT NULL,
  content_type VARCHAR(16) NOT NULL DEFAULT 'TEXT',
  read_at DATETIME(3) DEFAULT NULL,
  risk_status VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_message_conversation (conversation_id, id),
  KEY idx_message_unread (conversation_id, read_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS recruiter_candidate_mark (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  company_id BIGINT UNSIGNED NOT NULL,
  candidate_id BIGINT UNSIGNED NOT NULL,
  favorite TINYINT(1) NOT NULL DEFAULT 0,
  tags JSON DEFAULT NULL,
  note VARCHAR(1000) DEFAULT NULL,
  updated_by_user_id BIGINT UNSIGNED DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_recruiter_candidate_mark (company_id, candidate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_favorite (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  candidate_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_job_favorite (candidate_id, job_id),
  KEY idx_job_favorite_job (job_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS notification (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  type VARCHAR(32) NOT NULL,
  title VARCHAR(200) NOT NULL,
  content VARCHAR(500) DEFAULT NULL,
  link VARCHAR(255) DEFAULT NULL,
  read_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_notification_user (user_id, read_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_jd_check (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  job_id BIGINT UNSIGNED NOT NULL,
  content_hash VARCHAR(64) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/COMPLETED/FAILED',
  source VARCHAR(32) DEFAULT NULL,
  result LONGTEXT DEFAULT NULL,
  declared_conflict TINYINT(1) NOT NULL DEFAULT 0,
  blocking_count INT NOT NULL DEFAULT 0,
  error_message VARCHAR(500) DEFAULT NULL,
  requested_by_user_id BIGINT UNSIGNED DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  started_at DATETIME(3) DEFAULT NULL,
  finished_at DATETIME(3) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_jd_check_job_hash (job_id, content_hash, id),
  KEY idx_jd_check_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_jd_check_manual_request (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  check_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED NOT NULL,
  requested_by_user_id BIGINT UNSIGNED NOT NULL,
  note VARCHAR(500) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_jd_check_manual_request (check_id),
  KEY idx_jd_manual_request_job (job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_jd_check_admin_review (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  check_id BIGINT UNSIGNED NOT NULL,
  decision VARCHAR(16) NOT NULL COMMENT 'APPROVED/REJECTED',
  note VARCHAR(500) DEFAULT NULL,
  reviewed_by_user_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_jd_check_admin_review (check_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_jd_check_confirmation (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  check_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  note VARCHAR(255) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_jd_check_confirmation (check_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_collaborator (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  job_id BIGINT UNSIGNED NOT NULL,
  recruiter_id BIGINT UNSIGNED NOT NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_job_collaborator (job_id, recruiter_id),
  KEY idx_job_collaborator_recruiter (recruiter_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_interview_reschedule (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  interview_id BIGINT UNSIGNED NOT NULL,
  requested_by_user_id BIGINT UNSIGNED NOT NULL,
  proposed_at DATETIME(3) NOT NULL,
  reason VARCHAR(500) DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/ACCEPTED/REJECTED',
  resolved_by_user_id BIGINT UNSIGNED DEFAULT NULL,
  resolved_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_interview_reschedule (interview_id, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_interview_reminder (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  interview_id BIGINT UNSIGNED NOT NULL,
  reminder_type VARCHAR(16) NOT NULL COMMENT '24H/1H',
  scheduled_at DATETIME(3) NOT NULL,
  sent_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_interview_reminder (interview_id, reminder_type, scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_interview (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  application_id BIGINT UNSIGNED NOT NULL,
  job_id BIGINT UNSIGNED NOT NULL,
  candidate_id BIGINT UNSIGNED NOT NULL,
  company_id BIGINT UNSIGNED NOT NULL,
  recruiter_id BIGINT UNSIGNED NOT NULL,
  round_no TINYINT UNSIGNED NOT NULL DEFAULT 1,
  scheduled_at DATETIME(3) NOT NULL,
  duration_min SMALLINT UNSIGNED NOT NULL DEFAULT 60,
  location_type VARCHAR(16) NOT NULL DEFAULT 'ONLINE' COMMENT 'ONLINE/ONSITE/PHONE',
  location VARCHAR(255) DEFAULT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PROPOSED' COMMENT 'PROPOSED/CONFIRMED/DECLINED/CANCELED/COMPLETED/NO_SHOW',
  note VARCHAR(512) DEFAULT NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  confirmed_at DATETIME(3) DEFAULT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_interview_application (application_id, scheduled_at),
  KEY idx_interview_candidate (candidate_id, scheduled_at),
  KEY idx_interview_company (company_id, scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS dictionary_option (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  option_type VARCHAR(16) NOT NULL COMMENT 'INDUSTRY/JOB_POSITION',
  category VARCHAR(32) DEFAULT NULL,
  name VARCHAR(100) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_dictionary_option_type_name (option_type, name),
  KEY idx_dictionary_option_type (option_type, active, sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Normalize legacy seed/demo taxonomy into the built-in dictionaries.
UPDATE job SET title = '前端开发工程师' WHERE title = '前端开发工程师（Vue）';
UPDATE job SET title = '产品经理' WHERE title = '产品经理（企业服务方向）';
UPDATE job SET title = '算法工程师' WHERE title = '算法工程师（推荐方向）';
UPDATE job SET title = 'Java 开发工程师' WHERE title = 'Java 开发工程师（驻场某银行）';
UPDATE candidate_profile SET job_intent = 'Java 后端工程师' WHERE job_intent = 'Java后端';
UPDATE candidate_profile SET job_intent = '后端开发工程师' WHERE job_intent = '后端开发';
UPDATE candidate_preference
SET expected_titles = REPLACE(REPLACE(expected_titles, '"Java后端"', '"Java 后端工程师"'), '"后端开发"', '"后端开发工程师"')
WHERE expected_titles IS NOT NULL;
