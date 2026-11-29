CREATE TABLE resources (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    subject_id UUID NOT NULL REFERENCES subjects(id),
    topic_id UUID REFERENCES topics(id),
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    kind VARCHAR(32) NOT NULL CHECK(kind IN ('DOCUMENT','IMAGE','REVISION_NOTE','PRACTICE','PAST_PAPER','STUDY_GUIDE','LECTURE','LINK','ANNOUNCEMENT')),
    visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE' CHECK(visibility IN ('PRIVATE','CLASSROOM','PUBLIC')),
    object_key TEXT UNIQUE,
    external_url TEXT,
    original_filename TEXT,
    content_type VARCHAR(160),
    size_bytes BIGINT CHECK(size_bytes >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK(NOT (object_key IS NOT NULL AND external_url IS NOT NULL)),
    UNIQUE(id,teacher_id)
);
CREATE TABLE resource_classrooms (
    resource_id UUID NOT NULL,
    classroom_id UUID NOT NULL,
    teacher_id UUID NOT NULL,
    FOREIGN KEY(resource_id,teacher_id) REFERENCES resources(id,teacher_id),
    FOREIGN KEY(classroom_id,teacher_id) REFERENCES classrooms(id,teacher_id),
    PRIMARY KEY(resource_id,classroom_id)
);
CREATE TABLE resource_bookmarks (
    resource_id UUID NOT NULL REFERENCES resources(id),
    user_id UUID NOT NULL REFERENCES users(id), PRIMARY KEY(resource_id,user_id)
);
CREATE TABLE resource_completions (
    resource_id UUID NOT NULL REFERENCES resources(id),
    student_id UUID NOT NULL REFERENCES student_profiles(user_id),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT now(), PRIMARY KEY(resource_id,student_id)
);
CREATE TABLE assignments (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL,
    classroom_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    instructions TEXT NOT NULL,
    due_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY(classroom_id,teacher_id) REFERENCES classrooms(id,teacher_id)
);
CREATE TABLE assignment_submissions (
    id UUID PRIMARY KEY,
    assignment_id UUID NOT NULL REFERENCES assignments(id),
    student_id UUID NOT NULL REFERENCES student_profiles(user_id),
    object_key TEXT,
    text TEXT,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    feedback TEXT,
    graded_by UUID REFERENCES users(id),
    UNIQUE(assignment_id,student_id)
);
CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user ON notifications(user_id,created_at DESC);
CREATE TABLE background_jobs (
    id UUID PRIMARY KEY,
    kind VARCHAR(64) NOT NULL,
    deduplication_key VARCHAR(255) UNIQUE NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','RUNNING','COMPLETED','FAILED')),
    available_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK(attempts >= 0),
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX jobs_due ON background_jobs(status,available_at);
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    actor_id UUID REFERENCES users(id),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id UUID,
    metadata JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX audit_actor ON audit_logs(actor_id,created_at DESC);
CREATE TABLE migration_runs (
    id UUID PRIMARY KEY,
    source_checksum CHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL CHECK(status IN ('VALIDATING','REJECTED','IMPORTED','VERIFIED')),
    report JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE legacy_id_mappings (
    source_type VARCHAR(64) NOT NULL,
    source_id VARCHAR(255) NOT NULL,
    target_id UUID NOT NULL,
    migration_run_id UUID NOT NULL REFERENCES migration_runs(id),
    PRIMARY KEY(source_type,source_id)
);
