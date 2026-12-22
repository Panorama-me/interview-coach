package cn.interview.coach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InterviewAgentTest {
    private final Bailian model = mock(Bailian.class);
    private final Catalog catalog = mock(Catalog.class);
    private final InterviewAgent agent = new InterviewAgent(model, mock(Training.class), catalog, mock(Progress.class));
    private final ObjectMapper mapper = new ObjectMapper();
    private final Catalog.Question question = new Catalog.Question("J01", "java", "场景", "性能定位", "中等", "如何定位？", "分段计时");

    private InterviewAgent.Decision decide(int followUps, int age, String action, String prompt) {
        var plan = mapper.createObjectNode().put("minutes", 10).put("difficulty", "固定").put("style", "标准");
        var session = new Interviews.Session(UUID.randomUUID(), UUID.randomUUID(), "java", "ACTIVE",
                List.of("J01", "J02"), 0, followUps, question.prompt(), 1, OffsetDateTime.now().minusMinutes(age), null, plan);
        when(catalog.role("java")).thenReturn(new Catalog.Role("java", "Java 后端", "", List.of(), List.of()));
        when(model.dialogue(anyString(), any(), anyMap())).thenReturn(mapper.createObjectNode()
                .put("tool", action.equals("NEXT") ? "RUBRIC" : "NONE").put("action", action).put("question", prompt));
        return agent.decide(session, question, "查慢 SQL", List.of(), "{}");
    }

    @Test void validFollowUp() {
        assertEquals("FOLLOW_UP", decide(0, 0, "FOLLOW_UP", "如何验证？").action());
    }

    @Test void alreadyAsked() {
        assertEquals("NEXT", decide(1, 0, "FOLLOW_UP", "如何验证？").action());
        verifyNoInteractions(model);
    }

    @Test void expired() {
        assertEquals("FINISH", decide(0, 11, "FOLLOW_UP", "如何验证？").action());
        verifyNoInteractions(model);
    }

    @Test void prematureFinish() {
        assertEquals("NEXT", decide(0, 0, "FINISH", "").action());
    }

    @Test void fixedDifficulty() {
        assertEquals("NEXT", decide(0, 0, "INCREASE_DIFFICULTY", "").action());
    }

    @Test void standardStyle() {
        assertEquals("CLARIFY", decide(0, 0, "HINT", "如何验证？").action());
    }

    @Test void emptyQuestion() {
        var error = assertThrows(ResponseStatusException.class, () -> decide(0, 0, "FOLLOW_UP", "  "));
        assertEquals("追问无效，请重试当前回答", error.getReason());
    }

    @Test void repeatedTool() {
        var result = decide(0, 0, "NEXT", "");
        assertEquals(List.of("题库检索 · 0 条", "RUBRIC"), result.tools());
        verify(model, times(2)).dialogue(anyString(), any(), anyMap());
        verify(catalog, times(2)).role("java");
    }
}
