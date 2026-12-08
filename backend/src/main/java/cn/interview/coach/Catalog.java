package cn.interview.coach;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

@Service
class Catalog implements ApplicationRunner {
    static final List<String> DIMENSIONS = List.of("correctness", "depth", "logic", "communication", "fit");
    private static final Logger LOG = LoggerFactory.getLogger(Catalog.class);
    private static final Pattern TERMS = Pattern.compile("[a-z][a-z0-9_.+-]*|[\\p{IsHan}]+");
    private static final Pattern QUESTION_ID = Pattern.compile("[JW][0-9]{2}");
    private static final RowMapper<Question> QUESTIONS = (rs, index) -> new Question(rs.getString("id"),
            rs.getString("role"), rs.getString("kind"), rs.getString("topic"), rs.getString("difficulty"),
            rs.getString("prompt"), rs.getString("rubric"));
    private static final RowMapper<Reference> REFERENCES = (rs, index) -> new Reference(rs.getString("id"),
            rs.getString("title"), rs.getString("content"), rs.getString("source"));

    record Role(String id, String name, String description, List<String> stack, List<Integer> weights) {}
    record Question(String id, String role, String kind, String topic, String difficulty, String prompt, String rubric) {}
    record Reference(String id, String title, String content, String source) {}
    record IndexState(int documents, int indexed, boolean building, String error) {}

    static final List<Role> ROLES = List.of(
            new Role("java", "Java 后端", "从接口设计、数据建模到性能排查", List.of("Java", "Spring Boot", "SQL"),
                    List.of(35, 25, 15, 10, 15)),
            new Role("web", "Web 前端", "从组件设计、交互状态到页面性能", List.of("Vue", "JavaScript", "浏览器"),
                    List.of(28, 20, 17, 15, 20)));

    private final JdbcTemplate db;
    private final TransactionTemplate transaction;
    private final Bailian bailian;
    private final AtomicBoolean building = new AtomicBoolean();
    private volatile String indexError = "";

    Catalog(JdbcTemplate db, TransactionTemplate transaction, Bailian bailian) {
        this.db = db;
        this.transaction = transaction;
        this.bailian = bailian;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        for (Role role : ROLES) {
            String markdown = new ClassPathResource("knowledge-base/" + role.id() + ".md")
                    .getContentAsString(StandardCharsets.UTF_8);
            List<String[]> rows = markdown.lines().filter(line -> line.startsWith("| "))
                    .map(line -> line.split("\\|", -1)).filter(row -> row.length == 10)
                    .map(row -> java.util.Arrays.stream(row).map(String::strip).toArray(String[]::new))
                    .filter(row -> QUESTION_ID.matcher(row[1]).matches()).toList();
            if (rows.isEmpty()) {
                throw new IllegalStateException("Empty question bank: " + role.id());
            }
            transaction.executeWithoutResult(status -> rows.forEach(row -> saveSeed(role.id(), row)));
        }
    }

    private void saveSeed(String role, String[] row) {
        db.update("""
                INSERT INTO question(id,role,kind,difficulty,topic,prompt,rubric) VALUES (?,?,?,?,?,?,?)
                ON CONFLICT (id) DO UPDATE SET kind=excluded.kind, difficulty=excluded.difficulty,
                topic=excluded.topic, prompt=excluded.prompt, rubric=excluded.rubric
                """, row[1], role, row[2], row[3], row[4], row[5], row[6]);
        db.update("""
                INSERT INTO knowledge(id,role,title,content,source) VALUES (?,?,?,?,?)
                ON CONFLICT (id) DO UPDATE SET title=excluded.title, content=excluded.content, source=excluded.source,
                embedding=CASE WHEN knowledge.content=excluded.content THEN knowledge.embedding END,
                embedding_model=CASE WHEN knowledge.content=excluded.content THEN knowledge.embedding_model END
                """, row[1], role, row[4], "评估要点：" + row[6] + "\n参考回答：" + row[7], row[8]);
    }

    Role role(String id) {
        return ROLES.stream().filter(role -> role.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择有效的岗位"));
    }

    Question question(String id) {
        return db.queryForObject("SELECT * FROM question WHERE id=?", QUESTIONS, id);
    }

    List<Question> questions(String role) {
        role(role);
        return db.query("SELECT * FROM question WHERE role=? ORDER BY id", QUESTIONS, role);
    }

    List<Reference> documents(String role) {
        role(role);
        return db.query("SELECT id,title,content,source FROM knowledge WHERE role=? ORDER BY id", REFERENCES, role);
    }

    List<Question> choose(String role, String practiceTopic) {
        List<Question> candidates = questions(role);
        if (practiceTopic != null && !practiceTopic.isBlank()) {
            return List.of(candidates.stream().filter(q -> q.topic().equals(practiceTopic)).findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "该岗位没有这个练习考点")));
        }
        var chosen = new ArrayList<Question>();
        chosen.add(candidates.getFirst());
        for (String type : List.of("TECH", "PROJECT", "BEHAVIOR")) {
            var typed = new ArrayList<>(candidates.stream().filter(q -> type.equals(q.kind())).toList());
            Collections.shuffle(typed);
            chosen.add(typed.getFirst());
        }
        return List.copyOf(chosen);
    }

    List<Reference> search(Question question, String answer) {
        List<Reference> corpus = documents(question.role());
        String query = question.topic() + " " + question.prompt() + " " + answer.strip();
        Set<String> terms = terms(query);
        List<Reference> lexical = corpus.stream()
                .sorted(Comparator.<Reference>comparingInt(d -> overlap(terms, terms(d.title() + " " + d.content())))
                        .reversed().thenComparing(Reference::id)).limit(8).toList();
        var scores = new HashMap<String, Double>();
        addRanks(scores, lexical.stream().map(Reference::id).toList());
        if (bailian.configured() && countIndexed() > 0) {
            try {
                String vector = bailian.embeddings(List.of(query)).getFirst();
                var nearest = db.queryForList("""
                        SELECT id FROM knowledge WHERE role=? AND embedding_model=? AND embedding IS NOT NULL
                        ORDER BY embedding <=> CAST(? AS vector), id LIMIT 8
                        """, String.class, question.role(), bailian.models().embeddingModel(), vector);
                addRanks(scores, nearest);
            } catch (ResponseStatusException ex) {
                LOG.info("Using lexical retrieval: {}", ex.getReason());
            }
        }
        var result = new ArrayList<Reference>();
        corpus.stream().filter(d -> d.id().equals(question.id())).findFirst().ifPresent(result::add);
        corpus.stream().filter(d -> !d.id().equals(question.id()) && scores.containsKey(d.id()))
                .sorted(Comparator.<Reference>comparingDouble(d -> scores.get(d.id())).reversed()
                        .thenComparing(Reference::id)).limit(2).forEach(result::add);
        return List.copyOf(result);
    }

    private static Set<String> terms(String input) {
        var result = new LinkedHashSet<String>();
        var matcher = TERMS.matcher(input.toLowerCase(java.util.Locale.ROOT));
        while (matcher.find()) {
            String term = matcher.group();
            if (Character.UnicodeScript.of(term.charAt(0)) != Character.UnicodeScript.HAN || term.length() < 2) {
                result.add(term);
            } else {
                for (int i = 0; i < term.length() - 1; i++) {
                    result.add(term.substring(i, i + 2));
                }
            }
        }
        return result;
    }

    private static int overlap(Set<String> query, Set<String> document) {
        return (int) query.stream().filter(document::contains).count();
    }

    private static void addRanks(Map<String, Double> scores, List<String> ids) {
        for (int i = 0; i < ids.size(); i++) {
            scores.merge(ids.get(i), 1.0 / (61 + i), Double::sum);
        }
    }

    private int countIndexed() {
        return db.queryForObject("SELECT count(*) FROM knowledge WHERE embedding_model=? AND embedding IS NOT NULL",
                Integer.class, bailian.models().embeddingModel());
    }

    IndexState indexState() {
        return new IndexState(db.queryForObject("SELECT count(*) FROM knowledge", Integer.class),
                countIndexed(), building.get(), indexError);
    }

    @Scheduled(initialDelay = 5000)
    void indexOnStartup() {
        if (bailian.configured()) {
            try {
                rebuild();
            } catch (ResponseStatusException ex) {
                LOG.info("Knowledge index startup: {}", ex.getReason());
            }
        }
    }

    IndexState rebuild() {
        if (!bailian.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "请先配置本机的百炼 API Key");
        }
        if (!building.compareAndSet(false, true)) {
            return indexState();
        }
        indexError = "";
        try {
            List<Reference> pending = db.query("""
                    SELECT id,title,content,source FROM knowledge
                    WHERE embedding IS NULL OR embedding_model IS DISTINCT FROM ? ORDER BY id
                    """, REFERENCES, bailian.models().embeddingModel());
            for (int start = 0; start < pending.size(); start += 20) {
                List<Reference> batch = pending.subList(start, Math.min(start + 20, pending.size()));
                List<String> vectors = bailian.embeddings(batch.stream()
                        .map(d -> d.title() + "\n" + d.content()).toList());
                transaction.executeWithoutResult(status -> {
                    for (int i = 0; i < batch.size(); i++) {
                        db.update("UPDATE knowledge SET embedding=CAST(? AS vector), embedding_model=? WHERE id=?",
                                vectors.get(i), bailian.models().embeddingModel(), batch.get(i).id());
                    }
                });
            }
        } catch (ResponseStatusException ex) {
            indexError = ex.getReason();
            throw ex;
        } finally {
            building.set(false);
        }
        return indexState();
    }
}
