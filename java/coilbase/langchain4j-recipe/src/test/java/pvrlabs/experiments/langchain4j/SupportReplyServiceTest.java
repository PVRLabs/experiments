package pvrlabs.experiments.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import org.junit.jupiter.api.Test;

class SupportReplyServiceTest {
    @Test
    void repliesWithTheModelText() {
        var service = service(fixed("CoilBase keeps the service explicit."));

        assertEquals("CoilBase keeps the service explicit.", service.reply("How is wiring done?"));
    }

    @Test
    void parsesATypedSummary() {
        var service = service(fixed("{\"title\":\"Outage notes\",\"itemCount\":2}"));

        var summary = service.summarize("database down; retries exhausted");

        assertEquals("Outage notes", summary.title());
        assertEquals(2, summary.itemCount());
    }

    @Test
    void executesADeclaredToolThenReturnsTheFollowUp() {
        var arithmetic = new SupportReplyService.Arithmetic();
        var model = new ToolThenAnswer();
        var service = new SupportReplyService(model, arithmetic);

        assertEquals("The sum is 5.", service.calculate("add 2 and 3"));
        assertEquals("5", model.toolResultText);
    }

    @Test
    void selectedArtifactsDoNotLoadSpring() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.springframework.context.ApplicationContext"));
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.springframework.boot.SpringApplication"));
    }

    private static SupportReplyService service(ChatModel model) {
        return new SupportReplyService(model, new SupportReplyService.Arithmetic());
    }

    private static ChatModel fixed(String text) {
        return new ChatModel() {
            @Override
            public ChatResponse chat(ChatRequest request) {
                return text(text);
            }
        };
    }

    private static ChatResponse text(String text) {
        return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
    }

    /** First call requests {@code add}; the second call answers after the tool result is present. */
    private static final class ToolThenAnswer implements ChatModel {
        String toolResultText;

        @Override
        public ChatResponse chat(ChatRequest request) {
            boolean toolResultPresent = request.messages().stream()
                    .anyMatch(ToolExecutionResultMessage.class::isInstance);
            if (toolResultPresent) {
                toolResultText = request.messages().stream()
                        .filter(ToolExecutionResultMessage.class::isInstance)
                        .map(ToolExecutionResultMessage.class::cast)
                        .findFirst()
                        .orElseThrow()
                        .text();
                return text("The sum is 5.");
            }
            var call = ToolExecutionRequest.builder()
                    .id("call-1")
                    .name("add")
                    .arguments("{\"a\":2,\"b\":3}")
                    .build();
            return ChatResponse.builder().aiMessage(AiMessage.from(call)).build();
        }
    }
}
