CREATE TABLE question_banks (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    name VARCHAR(160) NOT NULL,
    UNIQUE(id,teacher_id)
);
CREATE TABLE questions (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    bank_id UUID NOT NULL,
    topic_id UUID REFERENCES topics(id),
    FOREIGN KEY(bank_id,teacher_id) REFERENCES question_banks(id,teacher_id),
    UNIQUE(id,teacher_id)
);
CREATE TABLE question_versions (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL,
    teacher_id UUID NOT NULL,
    version INTEGER NOT NULL CHECK(version > 0),
    kind VARCHAR(24) NOT NULL CHECK(kind IN ('SINGLE_CHOICE','MULTIPLE_CHOICE','NUMERIC','SHORT_TEXT')),
    prompt TEXT NOT NULL,
    image_url TEXT,
    marks NUMERIC(10,2) NOT NULL CHECK(marks > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY(question_id,teacher_id) REFERENCES questions(id,teacher_id),
    UNIQUE(question_id,version), UNIQUE(id,teacher_id)
);
CREATE TABLE question_options (
    question_version_id UUID NOT NULL REFERENCES question_versions(id),
    option_key VARCHAR(16) NOT NULL,
    text TEXT NOT NULL,
    position INTEGER NOT NULL CHECK(position > 0),
    PRIMARY KEY(question_version_id,option_key), UNIQUE(question_version_id,position)
);
CREATE TABLE answer_keys (
    question_version_id UUID PRIMARY KEY REFERENCES question_versions(id),
    answer JSONB NOT NULL,
    explanation TEXT NOT NULL DEFAULT '',
    numeric_tolerance NUMERIC(16,6) NOT NULL DEFAULT 0 CHECK(numeric_tolerance >= 0)
);
CREATE TABLE examinations (
    id UUID PRIMARY KEY,
    teacher_id UUID NOT NULL REFERENCES teacher_profiles(user_id),
    classroom_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED','ARCHIVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY(classroom_id,teacher_id) REFERENCES classrooms(id,teacher_id),
    UNIQUE(id,teacher_id)
);
CREATE TABLE examination_versions (
    id UUID PRIMARY KEY,
    examination_id UUID NOT NULL,
    teacher_id UUID NOT NULL,
    version INTEGER NOT NULL CHECK(version > 0),
    duration_seconds INTEGER NOT NULL CHECK(duration_seconds > 0),
    pass_percentage NUMERIC(5,2) NOT NULL CHECK(pass_percentage BETWEEN 0 AND 100),
    attempt_limit INTEGER NOT NULL DEFAULT 1 CHECK(attempt_limit > 0),
    mode VARCHAR(16) NOT NULL DEFAULT 'EXAMINATION' CHECK(mode IN ('EXAMINATION','PRACTICE')),
    opens_at TIMESTAMPTZ,
    closes_at TIMESTAMPTZ,
    explanations_release_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    FOREIGN KEY(examination_id,teacher_id) REFERENCES examinations(id,teacher_id),
    UNIQUE(examination_id,version), UNIQUE(id,teacher_id),
    CHECK(closes_at IS NULL OR opens_at IS NULL OR closes_at > opens_at)
);
CREATE TABLE examination_version_questions (
    examination_version_id UUID NOT NULL,
    question_version_id UUID NOT NULL,
    teacher_id UUID NOT NULL,
    position INTEGER NOT NULL CHECK(position > 0),
    FOREIGN KEY(examination_version_id,teacher_id) REFERENCES examination_versions(id,teacher_id),
    FOREIGN KEY(question_version_id,teacher_id) REFERENCES question_versions(id,teacher_id),
    PRIMARY KEY(examination_version_id,question_version_id), UNIQUE(examination_version_id,position)
);
CREATE TABLE attempts (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES student_profiles(user_id),
    examination_version_id UUID NOT NULL REFERENCES examination_versions(id),
    attempt_number INTEGER NOT NULL CHECK(attempt_number > 0),
    started_at TIMESTAMPTZ NOT NULL,
    deadline_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    status VARCHAR(16) NOT NULL DEFAULT 'IN_PROGRESS' CHECK(status IN ('IN_PROGRESS','SUBMITTED')),
    revision BIGINT NOT NULL DEFAULT 0,
    current_position INTEGER NOT NULL DEFAULT 1 CHECK(current_position > 0),
    CHECK(deadline_at > started_at),
    CHECK((status = 'IN_PROGRESS' AND submitted_at IS NULL) OR (status = 'SUBMITTED' AND submitted_at IS NOT NULL)),
    UNIQUE(student_id,examination_version_id,attempt_number), UNIQUE(id,examination_version_id)
);
CREATE INDEX attempts_due ON attempts(deadline_at) WHERE status = 'IN_PROGRESS';
CREATE TABLE responses (
    attempt_id UUID NOT NULL,
    examination_version_id UUID NOT NULL,
    question_version_id UUID NOT NULL,
    answer JSONB,
    flagged BOOLEAN NOT NULL DEFAULT false,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY(attempt_id,examination_version_id) REFERENCES attempts(id,examination_version_id),
    FOREIGN KEY(examination_version_id,question_version_id) REFERENCES examination_version_questions(examination_version_id,question_version_id),
    PRIMARY KEY(attempt_id,question_version_id)
);
CREATE TABLE results (
    attempt_id UUID PRIMARY KEY REFERENCES attempts(id),
    marks_obtained NUMERIC(10,2) NOT NULL CHECK(marks_obtained >= 0),
    total_marks NUMERIC(10,2) NOT NULL CHECK(total_marks > 0),
    percentage NUMERIC(5,2) NOT NULL CHECK(percentage BETWEEN 0 AND 100),
    passed BOOLEAN NOT NULL,
    graded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK(marks_obtained <= total_marks)
);
CREATE TABLE result_items (
    attempt_id UUID NOT NULL REFERENCES results(attempt_id),
    question_version_id UUID NOT NULL,
    awarded_marks NUMERIC(10,2) NOT NULL CHECK(awarded_marks >= 0),
    correct BOOLEAN NOT NULL,
    FOREIGN KEY(attempt_id,question_version_id) REFERENCES responses(attempt_id,question_version_id),
    PRIMARY KEY(attempt_id,question_version_id)
);
