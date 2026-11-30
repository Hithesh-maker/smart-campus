CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    department VARCHAR(100),
    register_number VARCHAR(50),
    role VARCHAR(50) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NULL
);

CREATE TABLE events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    department VARCHAR(255) NOT NULL,
    date DATE NOT NULL,
    time TIME NOT NULL,
    venue VARCHAR(255) NOT NULL,
    type VARCHAR(255) NOT NULL,
    capacity INT NOT NULL,
    price DOUBLE PRECISION,
    is_paid BOOLEAN,
    registration_type VARCHAR(32),
    min_team_size INT,
    max_team_size INT,
    speaker_name VARCHAR(255),
    speaker_title VARCHAR(255),
    speaker_company VARCHAR(255),
    speaker_bio VARCHAR(1000),
    speaker_avatar_url VARCHAR(255)
);

CREATE TABLE registrations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    department VARCHAR(255) NOT NULL,
    event_id BIGINT NOT NULL,
    tickets INT NOT NULL,
    registered_at TIMESTAMP NULL,
    status VARCHAR(255),
    token VARCHAR(64) UNIQUE,
    checked_in_at TIMESTAMP NULL,
    waitlist_position INT,
    payment_id VARCHAR(255),
    payment_amount DOUBLE PRECISION,
    CONSTRAINT fk_registration_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
);

CREATE INDEX idx_reg_event ON registrations(event_id);
CREATE INDEX idx_reg_email ON registrations(email);
CREATE INDEX idx_reg_status ON registrations(status);

CREATE TABLE teams (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    team_name VARCHAR(255) NOT NULL,
    event_id BIGINT NOT NULL,
    team_code VARCHAR(32) NOT NULL UNIQUE,
    lead_name VARCHAR(255) NOT NULL,
    lead_email VARCHAR(255) NOT NULL,
    lead_department VARCHAR(255),
    registered_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_team_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
);

CREATE INDEX idx_team_event ON teams(event_id);

CREATE TABLE team_members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    team_id BIGINT NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    department VARCHAR(255),
    role VARCHAR(32) NOT NULL,
    registration_id BIGINT,
    CONSTRAINT fk_member_team FOREIGN KEY (team_id) REFERENCES teams(id) ON DELETE CASCADE
);

CREATE INDEX idx_member_team ON team_members(team_id);
CREATE INDEX idx_member_email ON team_members(email);

CREATE TABLE certificates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    verification_code VARCHAR(64) NOT NULL UNIQUE,
    certificate_number VARCHAR(64) NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    student_email VARCHAR(255) NOT NULL,
    event_name VARCHAR(255) NOT NULL,
    department VARCHAR(255) NOT NULL,
    event_date DATE,
    issued_at TIMESTAMP NOT NULL,
    status VARCHAR(32) NOT NULL,
    registration_id BIGINT,
    event_id BIGINT
);

CREATE INDEX idx_cert_email ON certificates(student_email);

CREATE TABLE feedbacks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    student_name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    rating INT NOT NULL,
    comments VARCHAR(1000) NOT NULL,
    submitted_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_feedback_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
);

CREATE INDEX idx_feedback_event ON feedbacks(event_id);

CREATE TABLE questions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    student_name VARCHAR(255) NOT NULL,
    student_email VARCHAR(255),
    question_text TEXT NOT NULL,
    upvotes INT,
    created_at TIMESTAMP NULL,
    is_answered BOOLEAN
);

CREATE INDEX idx_question_event ON questions(event_id);

CREATE TABLE event_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT NOT NULL,
    session_title VARCHAR(255) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME,
    speaker VARCHAR(255),
    room_venue VARCHAR(255),
    session_type VARCHAR(32),
    session_order INT,
    CONSTRAINT fk_session_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
);

CREATE INDEX idx_session_event ON event_sessions(event_id);

CREATE TABLE notification_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_email VARCHAR(255),
    student_name VARCHAR(255),
    subject VARCHAR(255),
    event_type VARCHAR(255),
    body_html TEXT,
    sent_at TIMESTAMP NULL,
    status VARCHAR(255),
    channel VARCHAR(32)
);

CREATE INDEX idx_notif_email ON notification_logs(recipient_email);
CREATE INDEX idx_notif_channel ON notification_logs(channel);
