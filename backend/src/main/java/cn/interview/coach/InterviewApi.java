package cn.interview.coach;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
class InterviewApi {
    private static final String OWNER_COOKIE = "interview_owner";
    private final Catalog catalog;
    private final Interviews interviews;
    private final Bailian bailian;

    private final Training training;
    private final Progress progress;

    record Start(@NotBlank @Size(max = 12) String role, @Size(max = 80) String topic,
                 String mode, String difficulty, String style, Integer minutes, String input,
                 @Size(max = 3000) String resume, @Size(max = 20) String questionId, @Size(max = 20) String excludeId) {}
    record Answer(@NotNull UUID requestId, @Min(0) int version, @NotBlank @Size(max = 4500) String text,
                  UUID transcriptId) {}
    record Health(boolean modelConfigured, Catalog.IndexState index, Map<String, String> models) {}

    InterviewApi(Catalog catalog, Interviews interviews, Bailian bailian, Training training, Progress progress) {
        this.training = training;
        this.progress = progress;
        this.catalog = catalog;
        this.interviews = interviews;
        this.bailian = bailian;
    }

    @GetMapping("/status")
    Health status(HttpServletRequest request, HttpServletResponse response) {
        owner(request, response);
        var settings = bailian.models();
        return new Health(bailian.configured(), catalog.indexState(), Map.of(
                "chat", settings.dialogueModel(), "report", settings.reportModel(), "embedding", settings.embeddingModel(),
                "asr", settings.asrModel(), "tts", settings.ttsModel()));
    }

    @GetMapping("/profile/{role}")
    Training.Profile profile(@PathVariable String role, HttpServletRequest request, HttpServletResponse response) {
        return training.profile(owner(request, response), role);
    }

    @GetMapping(value = "/sessions/{id}/events", produces = "text/event-stream")
    org.springframework.web.servlet.mvc.method.annotation.SseEmitter events(
            @PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
        interviews.session(owner(request, response), id, false);
        return progress.subscribe(id);
    }

    @PostMapping("/voice-test")
    Map<String,String> voiceTest() {
        return Map.of("url", bailian.synthesize("你好，欢迎来到面试练习室。准备好后，我们就开始。"));
    }

    @GetMapping("/roles")
    List<Catalog.Role> roles() {
        return Catalog.ROLES;
    }

    @GetMapping("/knowledge/{role}")
    List<Catalog.Reference> knowledge(@PathVariable String role) {
        return catalog.documents(role);
    }

    @PostMapping("/knowledge/index")
    Catalog.IndexState index() {
        return catalog.rebuild();
    }

    @GetMapping("/sessions")
    List<Interviews.History> history(HttpServletRequest request, HttpServletResponse response) {
        return interviews.history(owner(request, response));
    }

    @PostMapping("/sessions")
    Interviews.Detail start(@Valid @RequestBody Start input, HttpServletRequest request, HttpServletResponse response) {
        return interviews.start(owner(request, response), input);
    }

    @GetMapping("/sessions/{id}")
    Interviews.Detail session(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
        return interviews.detail(owner(request, response), id);
    }

    @PostMapping("/sessions/{id}/answers")
    Interviews.Detail submit(@PathVariable UUID id, @Valid @RequestBody Answer input,
                              HttpServletRequest request, HttpServletResponse response) {
        return interviews.answer(owner(request, response), id,
                new Interviews.Answer(input.requestId(), input.version(), input.text(), input.transcriptId()));
    }

    @PostMapping("/sessions/{id}/finish")
    Interviews.Detail finish(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
        return interviews.finish(owner(request, response), id);
    }

    @PostMapping("/sessions/{id}/retry")
    Interviews.Detail retry(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
        return interviews.retry(owner(request, response), id);
    }

    @PostMapping("/sessions/{id}/transcribe")
    Interviews.Transcription transcribe(@PathVariable UUID id, @RequestPart("audio") MultipartFile audio,
                                        @RequestParam(required=false) Integer version,
                                        HttpServletRequest request, HttpServletResponse response) throws IOException {
        return interviews.transcribe(owner(request, response), id, version, audio.getBytes());
    }

    @PostMapping("/sessions/{id}/speech")
    Map<String, String> speech(@PathVariable UUID id, @RequestParam int version,
                               HttpServletRequest request, HttpServletResponse response) {
        return Map.of("url", interviews.speak(owner(request, response), id, version));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> problem(ResponseStatusException error) {
        String message = error.getReason() == null ? "请求暂时无法完成" : error.getReason();
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> invalid() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "请检查输入内容和长度"));
    }

    UUID owner(HttpServletRequest request, HttpServletResponse response) {
        var account = Accounts.current(request);
        if (account != null) return account.id();
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (OWNER_COOKIE.equals(cookie.getName())) {
                    try {
                        UUID id = UUID.fromString(cookie.getValue());
                        if (id.version() == 4 && id.variant() == 2) {
                            return id;
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Treat an invalid cookie as a new local browser.
                    }
                }
            }
        }
        UUID id = UUID.randomUUID();
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(OWNER_COOKIE, id.toString()).httpOnly(true)
                .sameSite("Strict").secure(request.isSecure()).path("/api").maxAge(Duration.ofDays(365)).build().toString());
        return id;
    }
}
