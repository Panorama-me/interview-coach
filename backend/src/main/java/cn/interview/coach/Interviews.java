package cn.interview.coach;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
class Interviews {
    private static final String ACTIVE = "ACTIVE";
    record Session(UUID id, UUID ownerId, String role, String status, List<String> questions, int index,
                   int followUps, String prompt, int version, OffsetDateTime createdAt, String jobError, JsonNode plan) {
        String questionId() {
            return questions.get(index);
        }
    }

    record Turn(int ordinal, String questionId, String prompt, String answer, JsonNode speech, boolean followUp) {}
    record Detail(UUID id, String role, String status, OffsetDateTime createdAt, int questionNumber,
                  int totalQuestions, int version, String prompt, String topic, String kind,
                  boolean followUp, List<Turn> turns, JsonNode report, String jobError, JsonNode plan, String difficulty, List<JsonNode> decisions) {}
    record History(UUID id, String role, String status, OffsetDateTime createdAt, Integer score, JsonNode scores, String mode, int count) {}
    record Transcription(UUID id, String transcript, AudioMetrics metrics) {}
    record Answer(UUID requestId, int version, String text, UUID transcriptId) {}

    private Session mapSession(java.sql.ResultSet rs, int index) throws java.sql.SQLException {
        return new Session(
            rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class), rs.getString("role"),
            rs.getString("status"), List.of((String[]) rs.getArray("question_ids").getArray()),
            rs.getInt("question_index"), rs.getInt("follow_up_count"), rs.getString("current_prompt"),
            rs.getInt("version"), rs.getObject("created_at", OffsetDateTime.class), rs.getString("job_error"), bailian.decode(rs.getString("plan")));
    }

    private final JdbcTemplate db;
    private final TransactionTemplate transaction;
    private final Catalog catalog;
    private final Bailian bailian;

    private final InterviewAgent agent;
    private final Training training;
    private final Progress progress;

    Interviews(JdbcTemplate db, TransactionTemplate transaction, Catalog catalog, Bailian bailian,
               InterviewAgent agent, Training training, Progress progress) {
        this.agent = agent;
        this.training = training;
        this.progress = progress;
        this.db = db;
        this.transaction = transaction;
        this.catalog = catalog;
        this.bailian = bailian;
    }

    Detail start(UUID owner, InterviewApi.Start input) {
        var selection = training.plan(owner, input);
        var questions = selection.questions();
        UUID id = UUID.randomUUID();
        db.update((Connection connection) -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO interview_session(id,owner_id,role,question_ids,current_prompt,plan) VALUES (?,?,?,?,?,?::jsonb)
                    """);
            statement.setObject(1, id);
            statement.setObject(2, owner);
            statement.setString(3, input.role());
            statement.setString(6, bailian.encode(selection.plan()));
            statement.setArray(4, connection.createArrayOf("text",
                    questions.stream().map(Catalog.Question::id).toArray(String[]::new)));
            statement.setString(5, questions.getFirst().prompt());
            return statement;
        });
        return detail(owner, id);
    }

    Session session(UUID owner, UUID id, boolean lock) {
        List<Session> rows = db.query("SELECT * FROM interview_session WHERE owner_id=? AND id=?"
                + (lock ? " FOR UPDATE" : ""), this::mapSession, owner, id);
        return rows.stream().findFirst().orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "这个面试记录不存在"));
    }

    List<Turn> turns(UUID id) {
        return db.query("""
                SELECT ordinal,question_id,prompt,answer,speech,is_follow_up
                FROM interview_turn WHERE session_id=? ORDER BY ordinal
                """, (rs, index) -> new Turn(rs.getInt("ordinal"), rs.getString("question_id"), rs.getString("prompt"),
                rs.getString("answer"), bailian.decode(rs.getString("speech")), rs.getBoolean("is_follow_up")), id);
    }

    Detail detail(UUID owner, UUID id) {
        Session s = session(owner, id, false);
        Catalog.Question q = catalog.question(s.questionId());
        List<JsonNode> reports = db.query("SELECT payload FROM interview_report WHERE session_id=?",
                (rs, idx) -> bailian.decode(rs.getString(1)), id);
        return new Detail(id, s.role(), s.status(), s.createdAt(), s.index() + 1, s.questions().size(),
                s.version(), s.prompt(), q.topic(), q.kind(), s.followUps() == 1, turns(id),
                reports.isEmpty() ? null : reports.getFirst(), s.jobError(), s.plan(), q.difficulty(),
                reports.isEmpty() ? List.of() : db.query("SELECT decision FROM interview_turn WHERE session_id=? ORDER BY ordinal",
                        (rs, i) -> bailian.decode(rs.getString(1)), id));
    }

    List<History> history(UUID owner) {
        return db.query("""
                SELECT s.id,s.role,s.status,s.created_at,r.total_score,r.payload->'scores' AS scores,
                       s.plan->>'mode' AS mode, cardinality(s.question_ids) AS count
                FROM interview_session s LEFT JOIN interview_report r ON r.session_id=s.id
                WHERE s.owner_id=? ORDER BY s.created_at DESC,s.id DESC LIMIT 100
                """, (rs, idx) -> new History(rs.getObject("id", UUID.class), rs.getString("role"),
                rs.getString("status"), rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("total_score", Integer.class), bailian.decode(rs.getString("scores")), rs.getString("mode"), rs.getInt("count")), owner);
    }

    Detail answer(UUID owner, UUID id, Answer input) {
        Session initial = session(owner, id, false);
        if (alreadySubmitted(id, input.requestId())) {
            return detail(owner, id);
        }
        ensureCurrent(initial, input.version());
        String speech = transcriptMetrics(id, input.transcriptId(), input.version());
        Catalog.Question question = catalog.question(initial.questionId());
        var decision = agent.decide(initial, question, input.text().strip(), turns(id), speech);
        String followUp = decision.question();
        progress.send(id, "保存作答并更新进度");

        transaction.executeWithoutResult(status -> {
            Session locked = session(owner, id, true);
            if (alreadySubmitted(id, input.requestId())) {
                return;
            }
            ensureCurrent(locked, input.version());
            String metrics = transcriptMetrics(id, input.transcriptId(), input.version());
            if (input.transcriptId() != null) {
                db.update("UPDATE speech_transcript SET used_at=now() WHERE id=?", input.transcriptId());
            }
            db.update("""
                    INSERT INTO interview_turn(id,session_id,ordinal,request_id,question_id,prompt,answer,speech,is_follow_up,decision)
                    VALUES (?,?,?,?,?,?,?,CAST(? AS jsonb),?,?::jsonb)
                    """, UUID.randomUUID(), id, locked.version(), input.requestId(), question.id(), locked.prompt(),
                    input.text().strip(), metrics, locked.followUps() == 1, bailian.encode(decision));

            if (!followUp.isBlank()) {
                db.update("""
                        UPDATE interview_session SET follow_up_count=1, current_prompt=?, version=version+1,
                        updated_at=now() WHERE id=?
                        """, followUp, id);
            } else if (!decision.action().equals("FINISH") && locked.index() + 1 < locked.questions().size()) {
                Catalog.Question next = training.adjust(locked, decision.action());
                db.update("""
                        UPDATE interview_session SET question_index=question_index+1, follow_up_count=0,
                        current_prompt=?,version=version+1,updated_at=now(),
                        question_ids[question_index+2]=?,
                        plan=CASE WHEN jsonb_exists(plan, 'goals') THEN jsonb_set(plan, ARRAY['goals',(question_index+1)::text],
                            to_jsonb(?::text)) ELSE plan END WHERE id=?
                        """, next.prompt(), next.id(), next.topic(), id);
            } else {
                queue(id);
            }
        });
        return detail(owner, id);
    }

    private boolean alreadySubmitted(UUID id, UUID requestId) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM interview_turn WHERE session_id=? AND request_id=?)
                """, Boolean.class, id, requestId));
    }

    private String transcriptMetrics(UUID id, UUID transcriptId, int version) {
        if (transcriptId == null) {
            return null;
        }
        return db.query("SELECT result->'metrics' AS metrics FROM speech_transcript WHERE id=? AND session_id=? AND used_at IS NULL AND (version=? OR version IS NULL)",
                (rs, n) -> rs.getString("metrics"), transcriptId, id, version).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "这份录音转写已使用或不属于本场面试"));
    }

    private static void ensureCurrent(Session session, int version) {
        if (!ACTIVE.equals(session.status()) || session.version() != version) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "面试状态已更新，请刷新本轮后提交");
        }
    }

    Detail finish(UUID owner, UUID id) {
        transaction.executeWithoutResult(status -> {
            Session s = session(owner, id, true);
            if (!ACTIVE.equals(s.status())) {
                return;
            }
            if (turns(id).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "至少回答一道题后才能生成报告");
            }
            queue(id);
        });
        return detail(owner, id);
    }

    private void queue(UUID id) {
        db.update("""
                UPDATE interview_session SET status='QUEUED',finished_at=now(),updated_at=now(),
                version=version+1,job_error=NULL WHERE id=?
                """, id);
    }

    Detail retry(UUID owner, UUID id) {
        session(owner, id, false);
        db.update("""
                UPDATE interview_session SET status='QUEUED',updated_at=now(),version=version+1,job_error=NULL
                WHERE id=? AND owner_id=? AND status='FAILED'
                """, id, owner);
        return detail(owner, id);
    }

    Transcription transcribe(UUID owner, UUID id, Integer version, byte[] audio) {
        Session s = session(owner, id, false);
        ensureCurrent(s, version == null ? s.version() : version);
        AudioMetrics.Wave wave = AudioMetrics.inspect(audio);
        Bailian.AsrResult result = bailian.transcribe(audio);
        UUID transcriptId = UUID.randomUUID();
        Transcription transcript = new Transcription(transcriptId, result.transcript(), wave.summarize(result));
        transaction.executeWithoutResult(status -> {
            ensureCurrent(session(owner, id, true), s.version());
            db.update("INSERT INTO speech_transcript(id,session_id,result,version) VALUES (?,?,CAST(? AS jsonb),?)",
                    transcriptId, id, bailian.encode(transcript), s.version());
        });
        return transcript;
    }

    String speak(UUID owner, UUID id, int version) {
        Session s = session(owner, id, false);
        ensureCurrent(s, version);
        return bailian.synthesize(s.prompt());
    }
}
