package pvrlabs.experiments.langchain4j;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.UserMessage;

/**
 * Ordinary application service. The caller supplies a {@link ChatModel} and any tool objects.
 * LangChain4j builds the assistant; this class does not use a DI container.
 */
public final class SupportReplyService {
    private final Assistant assistant;
    private final Calculator calculator;

    public SupportReplyService(ChatModel model, Arithmetic arithmetic) {
        this.assistant = AiServices.builder(Assistant.class)
                .chatModel(model)
                .build();
        this.calculator = AiServices.builder(Calculator.class)
                .chatModel(model)
                .tools(arithmetic)
                .build();
    }

    public String reply(String question) {
        return assistant.reply(question);
    }

    public Summary summarize(String notes) {
        return assistant.summarize(notes);
    }

    public String calculate(String request) {
        return calculator.calculate(request);
    }

    /** Declared next to the service and implemented by {@link AiServices}. */
    public interface Assistant {
        String reply(String question);

        @UserMessage("Summarize these notes as JSON with title and itemCount: {{it}}")
        Summary summarize(String notes);
    }

    public interface Calculator {
        @UserMessage("Use the add tool to answer this addition request: {{it}}")
        String calculate(String request);
    }

    public record Summary(String title, int itemCount) {}

    /** Application tool. The model decides whether to call it; this class performs the arithmetic. */
    public static final class Arithmetic {
        @Tool("Add two integers")
        public int add(@P(name = "a") int a, @P(name = "b") int b) {
            return a + b;
        }
    }
}
