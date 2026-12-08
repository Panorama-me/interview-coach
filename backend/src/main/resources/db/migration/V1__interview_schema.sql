CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE question (
    id text PRIMARY KEY,
    role text NOT NULL,
    kind text NOT NULL,
    topic text NOT NULL,
    difficulty text NOT NULL,
    prompt text NOT NULL,
    rubric text NOT NULL,
    CHECK (role IN ('java', 'web')),
    CHECK (kind IN ('TECH', 'PROJECT', 'SCENARIO', 'BEHAVIOR'))
);
CREATE INDEX question_role_kind_idx ON question(role, kind, id);

CREATE TABLE knowledge (
    id text PRIMARY KEY REFERENCES question(id),
    role text NOT NULL,
    title text NOT NULL,
    content text NOT NULL,
    source text NOT NULL,
    embedding vector(1024),
    embedding_model text
);
CREATE INDEX knowledge_role_idx ON knowledge(role);

CREATE TABLE interview_session (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL,
    role text NOT NULL CHECK (role IN ('java', 'web')),
    status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'QUEUED', 'RUNNING', 'COMPLETE', 'FAILED')),
    question_ids text[] NOT NULL CHECK (cardinality(question_ids) > 0),
    question_index integer NOT NULL DEFAULT 0 CHECK (question_index >= 0),
    follow_up_count integer NOT NULL DEFAULT 0 CHECK (follow_up_count BETWEEN 0 AND 1),
    current_prompt text NOT NULL,
    version integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    finished_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX session_owner_idx ON interview_session(owner_id, created_at DESC);
CREATE INDEX session_job_idx ON interview_session(status, updated_at) WHERE status IN ('QUEUED', 'RUNNING');

CREATE TABLE interview_turn (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES interview_session(id) ON DELETE CASCADE,
    ordinal integer NOT NULL CHECK (ordinal >= 0),
    request_id uuid NOT NULL,
    question_id text NOT NULL REFERENCES question(id),
    prompt text NOT NULL,
    answer text NOT NULL,
    speech jsonb,
    is_follow_up boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (session_id, ordinal),
    UNIQUE (session_id, request_id)
);

CREATE TABLE speech_transcript (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES interview_session(id) ON DELETE CASCADE,
    result jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    used_at timestamptz
);

CREATE TABLE interview_report (
    session_id uuid PRIMARY KEY REFERENCES interview_session(id) ON DELETE CASCADE,
    role text NOT NULL,
    total_score integer NOT NULL CHECK (total_score BETWEEN 0 AND 100),
    payload jsonb NOT NULL,
    model text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
