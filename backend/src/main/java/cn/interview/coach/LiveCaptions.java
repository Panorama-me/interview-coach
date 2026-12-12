package cn.interview.coach;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.*;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
class LiveCaptions extends BinaryWebSocketHandler implements WebSocketConfigurer, HandshakeInterceptor {
    private final InterviewApi api;
    private final Interviews interviews;
    private final Bailian bailian;
    private final HttpClient client = HttpClient.newHttpClient();

    LiveCaptions(InterviewApi api, Interviews interviews, Bailian bailian) {
        this.api = api;
        this.interviews = interviews;
        this.bailian = bailian;
    }

    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(this, "/api/live/*").addInterceptors(this);
    }

    @Override public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
            WebSocketHandler handler, Map<String, Object> attributes) {
        var req = ((ServletServerHttpRequest) request).getServletRequest();
        var res = ((ServletServerHttpResponse) response).getServletResponse();
        try {
            String path = request.getURI().getPath();
            UUID id = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
            var round = interviews.session(api.owner(req,res), id, false);
            return bailian.configured() && round.status().equals("ACTIVE")
                    && String.valueOf(round.version()).equals(req.getParameter("version"));
        } catch (IllegalArgumentException | org.springframework.web.server.ResponseStatusException invalid) {
            return false;
        }
    }

    @Override public void afterHandshake(ServerHttpRequest req, ServerHttpResponse res,
            WebSocketHandler handler, Exception error) {}

    @Override public void afterConnectionEstablished(WebSocketSession browser) {
        var link = new Link(browser);
        browser.getAttributes().put("link", link);
        String gateway = bailian.gateway.replaceFirst("^http", "ws");
        client.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(7))
                .header("Authorization", "Bearer " + bailian.models().apiKey())
                .buildAsync(URI.create(gateway + "/api-ws/v1/realtime?model=qwen3-asr-flash-realtime"), link)
                .exceptionally(error -> { link.stop(); return null; });
        CompletableFuture.delayedExecutor(100, TimeUnit.SECONDS).execute(link::stop);
    }

    @Override protected void handleBinaryMessage(WebSocketSession browser, BinaryMessage message) {
        var link = (Link) browser.getAttributes().get("link");
        int length = message.getPayloadLength();
        if (length > 8192 || (link.bytes += length) > 90 * 32000) {
            link.stop();
            return;
        }
        byte[] pcm = new byte[length];
        message.getPayload().get(pcm);
        link.send("input_audio_buffer.append", "audio", Base64.getEncoder().encodeToString(pcm));
    }

    @Override public void afterConnectionClosed(WebSocketSession browser, CloseStatus status) {
        var link = (Link) browser.getAttributes().remove("link");
        if (link != null) link.stop();
    }

    private final class Link implements WebSocket.Listener {
        private final WebSocketSession browser;
        private final StringBuilder buffer = new StringBuilder();
        private volatile WebSocket upstream;
        private int bytes;

        Link(WebSocketSession browser) { this.browser = browser; }

        @Override public void onOpen(WebSocket socket) {
            upstream = socket;
            if (!browser.isOpen()) { stop(); return; }
            send("session.update", "session", Map.of("input_audio_format", "pcm", "sample_rate", 16000,
                    "input_audio_transcription", Map.of("language","zh"),
                    "turn_detection", Map.of("type","server_vad","threshold",0.0,"silence_duration_ms",400)));
            socket.request(1);
        }

        void send(String type, String field, Object payload) {
            if (upstream == null) return;
            try {
                var event = Map.of("event_id", "evt_" + UUID.randomUUID(), "type", type, field, payload);
                upstream.sendText(bailian.encode(event), true).orTimeout(3, TimeUnit.SECONDS).join();
            } catch (RuntimeException error) { stop(); }
        }

        @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            buffer.append(data);
            try {
                if (last) {
                    var event = bailian.decode(buffer.toString());
                    buffer.setLength(0);
                    switch (event.path("type").asText()) {
                        case "session.updated" -> forward("ready", "");
                        case "conversation.item.input_audio_transcription.text" ->
                                forward("partial", event.path("text").asText("") + event.path("stash").asText(""));
                        case "conversation.item.input_audio_transcription.completed" ->
                                forward("final", event.path("transcript").asText(""));
                        case "error", "conversation.item.input_audio_transcription.failed" -> stop();
                    }
                }
                socket.request(1);
            } catch (IOException | RuntimeException failure) { stop(); }
            return null;
        }

        void forward(String type, String text) throws IOException {
            browser.sendMessage(new TextMessage(bailian.encode(Map.of("type",type,"text",text))));
        }

        @Override public void onError(WebSocket socket, Throwable error) { stop(); }
        @Override public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
            stop();
            return null;
        }

        void stop() {
            if (upstream != null) upstream.abort();
            try { if (browser.isOpen()) browser.close(); } catch (IOException ignored) {}
        }
    }
}
