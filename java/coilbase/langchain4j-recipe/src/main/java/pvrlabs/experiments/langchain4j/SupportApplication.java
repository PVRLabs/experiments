package pvrlabs.experiments.langchain4j;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import io.avaje.jex.Jex;
import io.avaje.jex.http.Context;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.BiConsumer;
import pvrlabs.coilbase.jex.CoilBaseJexApplication;

/** Jex application with no datasource. The model is supplied by the caller. */
public final class SupportApplication extends CoilBaseJexApplication {
    private final SupportReplyService replies;

    public SupportApplication(ChatModel model) {
        this.replies = new SupportReplyService(model, new SupportReplyService.Arithmetic());
    }

    public static void main(String[] args) throws InterruptedException {
        int port = httpPort();
        var model = OpenAiChatModel.builder()
                .apiKey(apiKey())
                .modelName(envOrDefault("OPENAI_MODEL", "gpt-4o-mini"))
                .baseUrl(baseUrl())
                .build();
        // Jex registers the JVM shutdown hook. Keep the Maven exec:java goal active
        // until Jex has stopped serving requests.
        var stopped = new CountDownLatch(1);
        var server = new SupportApplication(model).start(port);
        server.onShutdown(() -> {
            System.out.println("HTTP server stopped.");
            stopped.countDown();
        });
        System.out.println("Listening on http://127.0.0.1:" + server.port());
        try {
            stopped.await();
        } catch (InterruptedException interrupted) {
            server.shutdown();
            throw interrupted;
        }
    }

    @Override
    protected void registerRoutes(Jex jex) {
        jex.config(config -> config.host("127.0.0.1"));
        jex.post("/reply", ctx -> withJsonText(ctx, "q", (c, question) -> c.text(replies.reply(question))));
        jex.post("/summary", ctx -> withJsonText(ctx, "notes", (c, notes) -> c.json(replies.summarize(notes))));
        jex.post("/calculate", ctx -> withJsonText(ctx, "q", (c, request) -> c.text(replies.calculate(request))));
    }

    @Override
    protected ObjectMapper objectMapper() {
        return super.objectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    private static void withJsonText(Context ctx, String name, BiConsumer<Context, String> handler) {
        String contentType = ctx.header("Content-Type");
        if (contentType == null || !contentType.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
            ctx.status(415).json(Map.of("error", "Content-Type must be application/json."));
            return;
        }
        JsonNode body = ctx.bodyAsClass(JsonNode.class);
        JsonNode value = body == null ? null : body.get(name);
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            ctx.status(400).json(Map.of("error", "JSON field '" + name + "' must be a nonblank string."));
            return;
        }
        handler.accept(ctx, value.textValue());
    }

    private static String apiKey() {
        String key = System.getenv("OPENAI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Set OPENAI_API_KEY before starting the application.");
        }
        return key;
    }

    private static String baseUrl() {
        String value = envOrDefault("OPENAI_BASE_URL", "https://api.openai.com/v1");
        String error = "OPENAI_BASE_URL must be an HTTP or HTTPS API base URL.";
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException invalidUri) {
            throw new IllegalArgumentException(error);
        }
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException(error);
        }
        return value;
    }

    private static int httpPort() {
        String error = "PORT must be an integer from 1 to 65535.";
        int port;
        try {
            port = Integer.parseInt(envOrDefault("PORT", "8080"));
        } catch (NumberFormatException invalidPort) {
            throw new IllegalArgumentException(error);
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(error);
        }
        return port;
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}
