CREATE TABLE local_account (
    id uuid PRIMARY KEY,
    username text NOT NULL UNIQUE,
    salt bytea NOT NULL,
    password_hash bytea NOT NULL
);
ALTER TABLE interview_session ADD COLUMN plan jsonb NOT NULL DEFAULT '{}';
ALTER TABLE interview_turn ADD COLUMN decision jsonb NOT NULL DEFAULT '{}';
ALTER TABLE speech_transcript ADD COLUMN version integer;
CREATE INDEX session_training ON interview_session(owner_id,role,created_at DESC);
CREATE INDEX turn_question ON interview_turn(question_id,session_id);
