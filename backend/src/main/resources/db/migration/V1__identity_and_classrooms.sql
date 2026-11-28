CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255),
    full_name VARCHAR(160) NOT NULL,
    email_verified_at TIMESTAMPTZ,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_VERIFICATION'
        CHECK (status IN ('PENDING_VERIFICATION','ACTIVE','SUSPENDED','RESET_REQUIRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (email = lower(trim(email)))
);
CREATE UNIQUE INDEX users_email_unique ON users(email);
CREATE TABLE roles (name VARCHAR(16) PRIMARY KEY CHECK (name IN ('STUDENT','TEACHER','ADMIN')));
INSERT INTO roles(name) VALUES ('STUDENT'),('TEACHER'),('ADMIN');
CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id),
    role VARCHAR(16) NOT NULL REFERENCES roles(name),
    PRIMARY KEY(user_id, role)
);
CREATE TABLE teacher_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id),
    biography TEXT NOT NULL DEFAULT '',
    verification_status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING','APPROVED','REJECTED'))
);
CREATE TABLE student_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id),
    legacy_student_id VARCHAR(100),
    legacy_batch VARCHAR(160)
);
CREATE TABLE teacher_verifications (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    reviewer_id UUID NOT NULL REFERENCES users(id),
    decision VARCHAR(16) NOT NULL CHECK (decision IN ('APPROVED','REJECTED')),
    reason TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE account_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    token_hash CHAR(64) UNIQUE NOT NULL,
    purpose VARCHAR(24) NOT NULL CHECK (purpose IN ('VERIFY_EMAIL','RESET_PASSWORD')),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX account_tokens_expiry ON account_tokens(expires_at);
CREATE TABLE qualifications (id UUID PRIMARY KEY, name VARCHAR(160) UNIQUE NOT NULL);
CREATE TABLE subjects (
    id UUID PRIMARY KEY,
    qualification_id UUID NOT NULL REFERENCES qualifications(id),
    code VARCHAR(32) NOT NULL,
    name VARCHAR(160) NOT NULL,
    UNIQUE(qualification_id,code)
);
CREATE TABLE chapters (
    id UUID PRIMARY KEY, subject_id UUID NOT NULL REFERENCES subjects(id),
    name VARCHAR(160) NOT NULL, UNIQUE(subject_id,name)
);
CREATE TABLE topics (
    id UUID PRIMARY KEY, chapter_id UUID NOT NULL REFERENCES chapters(id),
    name VARCHAR(160) NOT NULL, UNIQUE(chapter_id,name)
);
CREATE TABLE teacher_subjects (
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    subject_id UUID NOT NULL REFERENCES subjects(id), PRIMARY KEY(teacher_id,subject_id)
);
CREATE TABLE classrooms (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    subject_id UUID NOT NULL REFERENCES subjects(id),
    name VARCHAR(160) NOT NULL,
    batch VARCHAR(160) NOT NULL,
    auto_enroll BOOLEAN NOT NULL DEFAULT false,
    archived BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(id,teacher_id)
);
CREATE INDEX classrooms_teacher ON classrooms(teacher_id);
CREATE TABLE classroom_invitation_codes (
    id UUID PRIMARY KEY,
    classroom_id UUID NOT NULL REFERENCES classrooms(id),
    code_hash CHAR(64) UNIQUE NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE enrollments (
    classroom_id UUID NOT NULL REFERENCES classrooms(id),
    student_id UUID NOT NULL REFERENCES student_profiles(user_id),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED','REMOVED')),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    reviewed_at TIMESTAMPTZ,
    reviewed_by UUID REFERENCES users(id),
    PRIMARY KEY(classroom_id,student_id)
);
CREATE INDEX enrollments_student ON enrollments(student_id,status);

-- Spring Session JDBC schema, owned by Flyway rather than runtime DDL.
CREATE TABLE spring_session (
    primary_id CHAR(36) PRIMARY KEY,
    session_id CHAR(36) NOT NULL UNIQUE,
    creation_time BIGINT NOT NULL,
    last_access_time BIGINT NOT NULL,
    max_inactive_interval INTEGER NOT NULL,
    expiry_time BIGINT NOT NULL,
    principal_name VARCHAR(100)
);
CREATE INDEX spring_session_expiry ON spring_session(expiry_time);
CREATE INDEX spring_session_principal ON spring_session(principal_name);
CREATE TABLE spring_session_attributes (
    session_primary_id CHAR(36) NOT NULL REFERENCES spring_session(primary_id) ON DELETE CASCADE,
    attribute_name VARCHAR(200) NOT NULL,
    attribute_bytes BYTEA NOT NULL,
    PRIMARY KEY(session_primary_id,attribute_name)
);
