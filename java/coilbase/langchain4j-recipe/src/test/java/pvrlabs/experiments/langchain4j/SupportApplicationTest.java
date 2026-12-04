package pvrlabs.experiments.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.avaje.jex.Jex;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class SupportApplicationTest {
    @Test
    void startsServesTheAssistantAndStopsListening() throws Exception {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse chat(ChatRequest request) {
                return ChatResponse.builder().aiMessage(AiMessage.from("mocked-reply")).build();
            }
        };
        SupportApplication app = new SupportApplication(model);
        Jex.Server server = app.start(0);
        try {
            assertTrue(server.port() > 0);
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/reply?q=ping")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertEquals("mocked-reply", response.body());
        } finally {
            server.shutdown();
        }

        assertInstanceOf(ConnectException.class, sendAfterStop(server.port()));
    }

    private static Throwable sendAfterStop(int port) {
        try {
            HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/reply?q=ping")).build(),
                    HttpResponse.BodyHandlers.ofString());
            return new AssertionError("server still accepted a request");
        } catch (Exception failure) {
            return failure instanceof ConnectException ? failure : failure.getCause();
        }
    }
}
