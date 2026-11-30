-- ================================================================================
-- SMART CAMPUS: UNIVERSITY EVENT TICKETING & ACADEMIC CREDENTIALS PORTAL
-- Course: 10211CS224 - Full Stack Application Development (Java)
-- Student: E. HITHESH | Register No: 23UECS0209 | VTU No: 24775
-- Faculty Guide: Dr. RAJA J., Department of CSE
-- Institution: Vel Tech Rangarajan Dr. Sagunthala R&D Institute of Science and Technology
-- ================================================================================
-- Database Management System: MySQL 8.0 Enterprise / Community Server
-- Database Schema: smart_campus
-- Host: localhost:3306
-- ================================================================================

CREATE DATABASE IF NOT EXISTS smart_campus 
    CHARACTER SET utf8mb4 
    COLLATE utf8mb4_unicode_ci;

USE smart_campus;

-- --------------------------------------------------------------------------------
-- 1. TABLE: users
-- Core Identity, Role-Based Access Control (RBAC), and Matriculation Profile
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS users;
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL COMMENT 'BCrypt 10-round salted hash',
    full_name VARCHAR(100) NOT NULL,
    department VARCHAR(100) NULL,
    register_number VARCHAR(50) NULL COMMENT 'Collegiate Matriculation / Roll No e.g. 23UECS0209',
    role VARCHAR(50) NOT NULL COMMENT 'ROLE_STUDENT, ROLE_COORDINATOR, ROLE_ADMIN, ROLE_SUPER_ADMIN',
    enabled BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_user_username (username),
    INDEX idx_user_email (email),
    INDEX idx_user_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 2. TABLE: events
-- University Event Catalog, Capacity Quotas, Pricing, and Guest Lecturers
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS events;
CREATE TABLE events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    department VARCHAR(255) NOT NULL,
    date DATE NOT NULL,
    time TIME NOT NULL,
    venue VARCHAR(255) NOT NULL,
    type VARCHAR(255) NOT NULL COMMENT 'Workshop, Hackathon, Seminar, Conference, Cultural',
    capacity INT NOT NULL,
    is_paid BIT(1) DEFAULT b'0',
    price DOUBLE DEFAULT 0.0,
    registration_type VARCHAR(32) DEFAULT 'INDIVIDUAL' COMMENT 'INDIVIDUAL or TEAM',
    min_team_size INT DEFAULT 2,
    max_team_size INT DEFAULT 4,
    speaker_name VARCHAR(255) NULL,
    speaker_title VARCHAR(255) NULL,
    speaker_company VARCHAR(255) NULL,
    speaker_bio VARCHAR(1000) NULL,
    speaker_avatar_url VARCHAR(255) NULL,
    INDEX idx_event_date (date),
    INDEX idx_event_department (department),
    INDEX idx_event_type (type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 3. TABLE: registrations
-- Student Event Bookings, Unique Barcode Tokens, and Turnstile Admission State
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS registrations;
CREATE TABLE registrations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    department VARCHAR(255) NOT NULL,
    tickets INT NOT NULL DEFAULT 1,
    status VARCHAR(255) DEFAULT 'CONFIRMED' COMMENT 'CONFIRMED, CHECKED_IN, WAITLISTED, CANCELLED',
    token VARCHAR(64) UNIQUE COMMENT 'Unique Barcode/QR Token e.g. SC-E2-C131BA',
    registered_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6),
    checked_in_at DATETIME(6) NULL COMMENT 'Timestamp recorded by optical door turnstile',
    payment_amount DOUBLE DEFAULT 0.0,
    payment_id VARCHAR(255) NULL,
    waitlist_position INT NULL,
    CONSTRAINT fk_registration_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE,
    INDEX idx_reg_event (event_id),
    INDEX idx_reg_email (email),
    INDEX idx_reg_token (token),
    INDEX idx_reg_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 4. TABLE: teams
-- Multi-Disciplinary Hackathon Project Squads
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS teams;
CREATE TABLE teams (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    team_name VARCHAR(255) NOT NULL,
    event_id BIGINT NOT NULL,
    team_code VARCHAR(32) NOT NULL UNIQUE COMMENT 'Unique Invitation Code e.g. TEAM-BYTE-01',
    lead_name VARCHAR(255) NOT NULL,
    lead_email VARCHAR(255) NOT NULL,
    lead_department VARCHAR(255) NULL,
    registered_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_team_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE,
    INDEX idx_team_code (team_code),
    INDEX idx_team_event (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 5. TABLE: team_members
-- Individual Attendee Allocations within a Hackathon Squad
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS team_members;
CREATE TABLE team_members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    team_id BIGINT NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    department VARCHAR(255) NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'MEMBER' COMMENT 'LEADER or MEMBER',
    registration_id BIGINT NULL,
    CONSTRAINT fk_member_team FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE CASCADE,
    INDEX idx_member_team (team_id),
    INDEX idx_member_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 6. TABLE: certificates
-- Cryptographically Verifiable Academic Completion Credentials
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS certificates;
CREATE TABLE certificates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    verification_code VARCHAR(64) NOT NULL UNIQUE COMMENT 'Public verification code e.g. CERT-AI-2026-001',
    certificate_number VARCHAR(64) NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    student_email VARCHAR(255) NOT NULL,
    event_name VARCHAR(255) NOT NULL,
    department VARCHAR(255) NOT NULL,
    event_date DATE NULL,
    registration_id BIGINT NULL,
    event_id BIGINT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    issued_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_cert_code (verification_code),
    INDEX idx_cert_email (student_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 7. TABLE: feedbacks
-- Student Post-Event Star Ratings (1-5) and Sentiment Analysis Comments
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS feedbacks;
CREATE TABLE feedbacks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    student_name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    rating INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comments VARCHAR(1000) NOT NULL,
    submitted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_feedback_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE,
    INDEX idx_feedback_event (event_id),
    INDEX idx_feedback_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 8. TABLE: questions
-- Interactive Live Audience Q&A Forum with Real-Time Upvoting
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS questions;
CREATE TABLE questions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    student_email VARCHAR(255) NULL,
    question_text TEXT NOT NULL,
    upvotes INT DEFAULT 0,
    is_answered BIT(1) DEFAULT b'0',
    created_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_question_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE,
    INDEX idx_question_event (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 9. TABLE: event_sessions
-- Multi-Track Event Agendas, Keynotes, and Breakout Timetables
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS event_sessions;
CREATE TABLE event_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    session_title VARCHAR(255) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NULL,
    speaker VARCHAR(255) NULL,
    room_venue VARCHAR(255) NULL,
    session_type VARCHAR(32) DEFAULT 'SESSION',
    session_order INT DEFAULT 1,
    CONSTRAINT fk_session_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE,
    INDEX idx_session_event (event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- --------------------------------------------------------------------------------
-- 10. TABLE: notification_logs
-- Transactional Outbox for Admission Confirmations, QR Deliveries, and Alerts
-- --------------------------------------------------------------------------------
DROP TABLE IF EXISTS notification_logs;
CREATE TABLE notification_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_email VARCHAR(255) NULL,
    student_name VARCHAR(255) NULL,
    subject VARCHAR(255) NULL,
    event_type VARCHAR(255) NULL,
    body_html TEXT NULL,
    status VARCHAR(255) DEFAULT 'DELIVERED',
    channel VARCHAR(32) DEFAULT 'EMAIL',
    sent_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_notif_recipient (recipient_email),
    INDEX idx_notif_status (status),
    INDEX idx_notif_channel (channel)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ================================================================================
-- USEFUL VIVA DEMONSTRATION QUERIES FOR REVIEWER
-- ================================================================================

-- 1. View All Registered Users & Security Roles:
-- SELECT id, username, full_name, email, role, register_number, department FROM users;

-- 2. View Active Campus Events Catalog:
-- SELECT id, title, department, date, time, venue, capacity, type FROM events ORDER BY date ASC;

-- 3. View Student Ticket Bookings & Door Check-In Status:
-- SELECT id, student_name, email, department, token, status, checked_in_at FROM registrations ORDER BY id DESC LIMIT 10;

-- 4. Check Cryptographically Verifiable Credentials:
-- SELECT verification_code, student_name, event_name, department, issued_at FROM certificates;

-- 5. Check Live Turnstile Anti-Passback Audit Trail:
-- SELECT id, student_name, token, checked_in_at FROM registrations WHERE status = 'CHECKED_IN';
