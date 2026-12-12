package cn.interview.coach;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "INTERVIEW_TEST_DB_URL", matches = ".+")
class InterviewFlowTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicBoolean FAIL_REPORT = new AtomicBoolean(true);
    private static final HttpServer PROVIDER = provider();

    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("INTERVIEW_TEST_DB_URL"));
        properties.add("interview.bailian.base-url", () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort());
        properties.add("interview.bailian.api-key", () -> "local-test-token");
    }

    @AfterAll
    static void close() {
        PROVIDER.stop(0);
    }

    @Test
    void flowsThroughPostgresAndTheBailianHttpAdapter() throws Exception {
        Cookie owner = mvc.perform(get("/api/status")).andExpect(status().isOk()).andReturn()
                .getResponse().getCookie("interview_owner");
        assertThat(owner).isNotNull();
        assertThat(read(mvc.perform(get("/api/knowledge/java"))).size()).isEqualTo(50);
        assertThat(read(mvc.perform(get("/api/knowledge/web"))).size()).isEqualTo(50);
        mvc.perform(post("/api/knowledge/index")).andExpect(status().isOk());
        assertThat(read(mvc.perform(get("/api/status"))).path("index").path("indexed").asInt()).isEqualTo(100);

        JsonNode java = read(postJson("/api/sessions", owner, Map.of("role", "java")));
        JsonNode web = read(postJson("/api/sessions", owner, Map.of("role", "web")));
        assertThat(java.path("kind").asText()).isEqualTo("SCENARIO");
        assertThat(web.path("plan").path("goals").size()).isEqualTo(4);
        String session = "/api/sessions/" + java.path("id").asText();
        mvc.perform(get(session)).andExpect(status().isNotFound());

        JsonNode speech = read(mvc.perform(post(session + "/speech").param("version", "0").cookie(owner)));
        assertThat(speech.path("url").asText()).isEqualTo("https://example.com/interviewer.wav");
        var recording = new MockMultipartFile("audio", "answer.wav", "audio/wav", AudioMetricsTest.sample(3, true));
        JsonNode transcript = read(mvc.perform(multipart(session + "/transcribe").file(recording).cookie(owner)));
        assertThat(transcript.path("metrics").path("longPauses").asInt()).isEqualTo(1);

        var first = Map.of("requestId", UUID.randomUUID(), "version", 0, "text", "先检查数据库连接池。",
                "transcriptId", transcript.path("id").asText());
        JsonNode follow = read(postJson(session + "/answers", owner, first));
        assertThat(follow.path("followUp").asBoolean()).isTrue();
        assertThat(follow.path("prompt").asText()).contains("数据库");
        assertThat(read(postJson(session + "/answers", owner, first)).path("turns").size()).isEqualTo(1);
        postJson(session + "/answers", owner, Map.of("requestId", UUID.randomUUID(), "version", 0,
                "text", "这次提交使用旧版本")).andExpect(status().isConflict());
        JsonNode resumed = read(mvc.perform(get(session).cookie(owner)));
        assertThat(resumed.path("version").asInt()).isEqualTo(1);
        assertThat(read(postJson(session + "/answers", owner,
                Map.of("requestId", UUID.randomUUID(), "version", 1, "text", "先量化连接池等待和 SQL 延迟")))
                .path("questionNumber").asInt()).isEqualTo(2);

        read(mvc.perform(post(session + "/finish").cookie(owner)));
        awaitStatus(session, owner, "FAILED");
        read(mvc.perform(post(session + "/retry").cookie(owner)));
        JsonNode report = awaitStatus(session, owner, "COMPLETE").path("report");
        assertThat(report.path("totalScore").asInt()).isEqualTo(76);
        assertThat(report.path("turns").size()).isEqualTo(2);
        assertThat(report.path("turns").path(0).path("quote").asText()).isEqualTo("先检查数据库连接池。");
        assertThat(report.path("turns").path(0).path("references").size()).isEqualTo(1);
        assertThat(report.path("plan").path(0).path("topic").asText()).isEqualTo(java.path("topic").asText());
        assertThat(report.path("speech").path("samples").asInt()).isEqualTo(1);
        assertThat(read(mvc.perform(get("/api/sessions").cookie(owner))).size()).isEqualTo(2);

        var profile = read(mvc.perform(get("/api/profile/java").cookie(owner)));
        assertThat(profile.at("/skills/0/latest").asInt()).isEqualTo(76);
        assertThat(read(mvc.perform(get(session).cookie(owner))).at("/decisions/0/tools/1").asText()).isEqualTo("PROFILE");
        var other = read(postJson("/api/sessions", owner, Map.of("role","java","topic",java.get("topic").asText())));
        assertThat(other.path("prompt")).isNotEqualTo(java.path("prompt"));
        var original = read(postJson("/api/sessions", owner, Map.of("role","java","topic",java.get("topic").asText(),
                "questionId",report.at("/turns/0/questionId").asText())));
        assertThat(original.path("prompt")).isEqualTo(java.path("prompt"));
        JsonNode practice = read(postJson("/api/sessions", owner, Map.of("role", "java", "topic", "性能定位")));
        assertThat(practice.path("totalQuestions").asInt()).isEqualTo(1);
    }

    @Test
    void policyLimitsActionsAndRejectsStaleRecordings() throws Exception {
        Cookie owner = new Cookie("interview_owner", UUID.randomUUID().toString());
        var round = read(postJson("/api/sessions", owner, Map.of("role","web","mode","压力")));
        assertThat(round.at("/plan/style").asText()).isEqualTo("压力");
        String path = "/api/sessions/" + round.get("id").asText();
        var next = read(postJson(path + "/answers", owner, Map.of("requestId", UUID.randomUUID(),
                "text","提高难度测试","version",0)));
        assertThat(next.path("difficulty").asText()).isEqualTo("困难");
        assertThat(next.at("/plan/goals/1")).isEqualTo(next.get("topic"));
        assertThat(next.path("decisions").size()).isZero();
        var recording = new MockMultipartFile("audio","answer.wav","audio/wav", AudioMetricsTest.sample(3,true));
        mvc.perform(multipart(path + "/transcribe").file(recording).param("version","0").cookie(owner))
                .andExpect(status().isConflict());
        var advanced = read(postJson(path + "/answers", owner, Map.of("requestId", UUID.randomUUID(),
                "text","提前结束测试","version",1)));
        assertThat(advanced.path("questionNumber").asInt()).isEqualTo(3);
        assertThat(advanced.path("status").asText()).isEqualTo("ACTIVE");
        postJson("/api/sessions",owner,Map.of("role","web","topic","性能定位","questionId","J01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void separateAccountsAndValidateResumeTopics() throws Exception {
        String name = "u" + UUID.randomUUID().toString().substring(0,8);
        var credentials = Map.of("name", name, "password", "examplepass");
        var owner = new Cookie("interview_owner", UUID.randomUUID().toString());
        var login = postJson("/api/account/register", owner, credentials).andExpect(status().isOk());
        var session = (org.springframework.mock.web.MockHttpSession)login.andReturn().getRequest().getSession();
        var interview = read(mvc.perform(post("/api/sessions").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("role","java","resume","优化慢查询","mode","自适应")))));
        assertThat(interview.at("/plan/matches").size()).isEqualTo(1);
        assertThat(interview.path("topic").asText()).isEqualTo("性能定位");
        String path = "/api/sessions/" + interview.path("id").asText();
        mvc.perform(get(path).cookie(owner)).andExpect(status().isNotFound());
        mvc.perform(post("/api/account/logout").session(session)).andExpect(status().isOk());
        var again = postJson("/api/account/login", owner, credentials).andExpect(status().isOk());
        mvc.perform(get(path).session((org.springframework.mock.web.MockHttpSession)
                again.andReturn().getRequest().getSession())).andExpect(status().isOk());
    }

    private ResultActions postJson(String path, Cookie owner, Object body) throws Exception {
        return mvc.perform(post(path).cookie(owner).contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(body)));
    }

    private static JsonNode read(ResultActions result) throws Exception {
        return JSON.readTree(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode awaitStatus(String session, Cookie owner, String wanted) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(12));
        JsonNode result;
        do {
            result = read(mvc.perform(get(session).cookie(owner)));
            if (wanted.equals(result.path("status").asText())) {
                return result;
            }
            Thread.sleep(140);
        } while (Instant.now().isBefore(deadline));
        throw new AssertionError("Expected " + wanted + ", response was " + result);
    }

    private static HttpServer provider() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", InterviewFlowTest::reply);
            server.start();
            return server;
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void reply(HttpExchange exchange) throws IOException {
        try (exchange) {
            JsonNode body = JSON.readTree(exchange.getRequestBody());
            String model = body.path("model").asText();
            Object response;
            switch (model) {
                case "qwen3.7-text-embedding-flash" -> {
                    List<Object> embeddings = new ArrayList<>();
                    for (int i = 0; i < body.path("input").size(); i++) {
                        embeddings.add(Map.of("index", i, "embedding", Collections.nCopies(1024, 0.25)));
                    }
                    response = Map.of("data", embeddings);
                }
                case "qwen3-asr-flash" -> response = message(Map.of("content", "先检查数据库连接池。",
                        "annotations", List.of(Map.of("emotion", "neutral"))));
                case "qwen3-tts-flash" -> response = Map.of("output",
                        Map.of("audio", Map.of("url", "https://example.com/interviewer.wav")));
                case "qwen3.8-flash" -> {
                    var input = JSON.readTree(body.at("/messages/1/content").asText());
                    if (input.path("answer").asText().equals("提高难度测试")) {
                        response = chat(Map.of("action","INCREASE_DIFFICULTY"));
                    } else if (input.path("answer").asText().equals("提前结束测试")) {
                        response = chat(Map.of("action","FINISH"));
                    } else response = input.has("resume") ? chat(Map.of("topics", List.of("性能定位","无效"),"project","查询优化"))
                            : chat(Map.of("action", "FOLLOW_UP", "question", "怎样确认数据库连接池是主要瓶颈？",
                            "tool", input.has("result") ? "NONE" : "PROFILE"));
                }
                case "qwen3.7-plus" -> {
                    if (FAIL_REPORT.getAndSet(false)) {
                        exchange.sendResponseHeaders(429, -1);
                        return;
                    }
                    JsonNode input = JSON.readTree(body.path("messages").path(1).path("content").asText());
                    var results = new ArrayList<Object>();
                    for (JsonNode turn : input.path("turns")) {
                        results.add(Map.of("ordinal", turn.path("ordinal").asInt(), "scores", Map.of(
                                        "correctness", 76, "depth", 76, "logic", 76, "communication", 76, "fit", 76),
                                "strength", "识别了连接池问题", "gap", "没有给出性能基线", "advice", "补充对照压测",
                                "quote", turn.path("answer").asText(), "references", List.of(turn.path("questionId").asText(), "W01")));
                    }
                    response = chat(Map.of("summary", "补充对照压测", "turns", results));
                }
                default -> {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
            }
            byte[] bytes = JSON.writeValueAsString(response).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private static Object message(Object payload) {
        return Map.of("choices", List.of(Map.of("message", payload)));
    }

    private static Object chat(Object payload) throws IOException {
        return message(Map.of("content", JSON.writeValueAsString(payload)));
    }
}
