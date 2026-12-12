package cn.interview.coach;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class Bailian {
    @ConfigurationProperties("interview.bailian")
    record Settings(String apiKey, String workspaceId, String baseUrl, String dialogueModel,
                    String reportModel, String embeddingModel, String asrModel, String ttsModel) {}

    static final Map<String, String> JSON_STRING = Map.of("type", "string");
    private static final String CHAT = "/compatible-mode/v1/chat/completions";
    private static final String GENERATION = "/api/v1/services/aigc/multimodal-generation/generation";

    final String gateway;
    private final Settings settings;
    private final ObjectMapper json;
    private final RestClient client;
    private final RestClient reportClient;

    Bailian(Settings settings, ObjectMapper json) {
        this.settings = settings;
        this.json = json;
        String base = settings.baseUrl();
        if (base.isBlank()) {
            base = settings.workspaceId().isBlank() ? "https://dashscope.aliyuncs.com"
                    : "https://" + settings.workspaceId() + ".cn-beijing.maas.aliyuncs.com";
        }
        this.gateway = base;
        this.client = createClient(base, Duration.ofSeconds(35));
        this.reportClient = createClient(base, Duration.ofSeconds(110));
    }

    private RestClient createClient(String base, Duration readTimeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(base).requestFactory(factory).build();
    }

    boolean configured() {
        return !settings.apiKey().isBlank();
    }

    Settings models() {
        return settings;
    }

    JsonNode dialogue(String system, Object input, Map<String, ?> schema) {
        return structured(client, settings.dialogueModel(), system, input, schema, false, 800);
    }

    JsonNode assess(String system, Object input, Map<String, ?> schema) {
        return structured(reportClient, settings.reportModel(), system, input, schema, null, 9500);
    }

    private JsonNode structured(RestClient rest, String model, String system, Object input, Map<String, ?> schema,
                                Boolean thinking, int maxTokens) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", List.of(Map.of("role", "system", "content", system),
                Map.of("role", "user", "content", encode(input))));
        body.put("max_tokens", maxTokens);
        if (thinking != null) {
            body.put("enable_thinking", thinking);
        }
        body.put("response_format", Map.of("type", "json_schema",
                "json_schema", Map.of("name", "interview_result", "strict", true, "schema", schema)));
        String content = post(rest, CHAT, body).path("choices").path(0).path("message").path("content").asText();
        try {
            JsonNode parsed = json.readTree(content);
            if (parsed != null && parsed.isObject()) {
                return parsed;
            }
        } catch (IOException ex) {
            throw badReply("百炼返回的结构化数据无法解析");
        }
        throw badReply("百炼未返回有效的结构化数据");
    }

    List<String> embeddings(List<String> text) {
        JsonNode data = post(client, "/compatible-mode/v1/embeddings",
                Map.of("model", settings.embeddingModel(), "input", text)).path("data");
        var result = new ArrayList<String>();
        for (int i = 0; i < text.size(); i++) {
            result.add(null);
        }
        for (JsonNode item : data) {
            int index = item.path("index").asInt(-1);
            JsonNode embedding = item.path("embedding");
            if (index < 0 || index >= result.size() || result.get(index) != null || embedding.size() != 1024) {
                throw badReply("百炼向量维度或顺序与本地索引不匹配");
            }
            result.set(index, embedding.toString());
        }
        if (result.contains(null)) {
            throw badReply("百炼向量结果缺少条目");
        }
        return result;
    }

    AsrResult transcribe(byte[] wav) {
        String url = "data:audio/wav;base64," + Base64.getEncoder().encodeToString(wav);
        JsonNode message = post(client, CHAT, Map.of("model", settings.asrModel(),
                "stream", false, "asr_options", Map.of("enable_itn", false),
                "messages", List.of(Map.of("role", "user", "content", List.of(
                        Map.of("type", "input_audio", "input_audio", Map.of("data", url)))))))
                .path("choices").path(0).path("message");
        String transcript = message.path("content").asText("").strip();
        if (transcript.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "未识别到讲话，请重新录制或使用文字回答");
        }
        var emotions = new ArrayList<String>();
        for (JsonNode annotation : message.path("annotations")) {
            String emotion = annotation.path("emotion").asText("");
            if (emotion.matches("[a-zA-Z_-]{2,32}") && !emotions.contains(emotion)) {
                emotions.add(emotion);
            }
        }
        return new AsrResult(transcript, List.copyOf(emotions));
    }

    record AsrResult(String transcript, List<String> emotions) {}

    String synthesize(String text) {
        String url = post(client, GENERATION, Map.of("model", settings.ttsModel(),
                "input", Map.of("text", text, "voice", "Cherry", "language_type", "Chinese")))
                .path("output").path("audio").path("url").asText();
        if (url.startsWith("http://")) {
            url = "https://" + url.substring(7);
        }
        if (!url.startsWith("https://")) {
            throw badReply("百炼未返回有效的语音播放链接");
        }
        return url;
    }

    private JsonNode post(RestClient rest, String path, Object body) {
        if (!configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "请先配置本机的百炼 API Key");
        }
        try {
            JsonNode response = rest.post().uri(path).headers(headers -> headers.setBearerAuth(settings.apiKey()))
                    .body(body).retrieve().body(JsonNode.class);
            if (response != null) {
                return response;
            }
        } catch (org.springframework.web.client.RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            String reason = switch (status) {
                case 401, 403 -> "百炼鉴权失败，请检查 API Key、业务空间和模型权限";
                case 429 -> "百炼调用受限，请稍后重试";
                case 400, 404 -> "百炼拒绝请求，请检查地域、模型 ID 和接口配置";
                default -> "百炼暂时不可用，请稍后重试";
            };
            throw badReply(reason);
        } catch (RestClientException ex) {
            org.slf4j.LoggerFactory.getLogger(Bailian.class).warn("Bailian request failed: {} / {}",
                    ex.getClass().getSimpleName(), ex.getMostSpecificCause().getClass().getSimpleName());
            throw badReply("连接百炼超时或失败，请检查网络后重试");
        }
        throw badReply("百炼响应为空");
    }

    String encode(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot encode interview data", ex);
        }
    }

    JsonNode decode(String value) {
        try {
            return value == null ? json.nullNode() : json.readTree(value);
        } catch (IOException ex) {
            throw new IllegalStateException("Invalid interview JSON in database", ex);
        }
    }

    static Map<String, Object> objectSchema(Map<String, ?> fields) {
        return Map.of("type", "object", "additionalProperties", false,
                "properties", fields, "required", List.copyOf(fields.keySet()));
    }

    static ResponseStatusException badReply(String message) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
    }
}
