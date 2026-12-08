package pvrlabs.experiments.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.avaje.jex.Jex;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class SupportApplicationTest {
    @Test
    void startsServesTextAndStopsListening() throws Exception {
        Jex.Server server = new SupportApplication(SupportReplyServiceTest.fixed("mocked-reply")).start(0);
        int port = server.port();
        try (var client = HttpClient.newHttpClient()) {
            try {
                assertTrue(port > 0);
                var response = postJson(client, port, "/reply", "{\"q\":\"ping\"}");
                assertEquals(200, response.statusCode());
                assertEquals("mocked-reply", response.body());
            } finally {
                server.shutdown();
            }

            assertThrows(ConnectException.class, () -> postJson(client, port, "/reply", "{\"q\":\"ping\"}"));
        }
    }

    @Test
    void servesTheSummaryAsJson() throws Exception {
        ChatModel model = SupportReplyServiceTest.fixed("{\"title\":\"Outage notes\",\"itemCount\":2}");
        Jex.Server server = new SupportApplication(model).start(0);
        try (var client = HttpClient.newHttpClient()) {
            var response = postJson(client, server.port(), "/summary", "{\"notes\":\"database down\\nretries exhausted\"}");
            assertEquals(200, response.statusCode());
            assertTrue(response.headers().firstValue("content-type").orElseThrow().startsWith("application/json"));
            assertEquals(new SupportReplyService.Summary("Outage notes", 2),
                    new ObjectMapper().readValue(response.body(), SupportReplyService.Summary.class));
        } finally {
            server.shutdown();
        }
    }

    @Test
    void executesAnArithmeticToolOverHttp() throws Exception {
        var model = new SupportReplyServiceTest.ToolThenAnswer();
        Jex.Server server = new SupportApplication(model).start(0);
        try (var client = HttpClient.newHttpClient()) {
            var response = postJson(client, server.port(), "/calculate", "{\"q\":\"add 2 and 3\"}");
            assertEquals(200, response.statusCode());
            assertEquals("The sum is 5.", response.body());
            assertEquals("5", model.toolResultText);
        } finally {
            server.shutdown();
        }
    }

    @Test
    void rejectsGetUnsupportedMediaTypesAndInvalidJsonBeforeCallingTheModel() throws Exception {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse chat(ChatRequest request) {
                throw new AssertionError("Invalid input reached the model");
            }
        };
        Jex.Server server = new SupportApplication(model).start(0);
        try (var client = HttpClient.newHttpClient()) {
            for (String path : new String[]{"/reply", "/summary", "/calculate"}) {
                String name = path.equals("/summary") ? "notes" : "q";
                String valid = "{\"" + name + "\":\"text\"}";
                var get = send(client, request(server.port(), path + "?" + name + "=text").GET());
                assertTrue(get.statusCode() == 404 || get.statusCode() == 405, path);
                assertEquals(415, send(client, request(server.port(), path)
                        .POST(HttpRequest.BodyPublishers.ofString(valid))).statusCode(), path);
                assertEquals(415, send(client, request(server.port(), path)
                        .header("Content-Type", "text/plain")
                        .POST(HttpRequest.BodyPublishers.ofString(valid))).statusCode(), path);
                for (String invalid : new String[]{"", "{", "{}", "null", "[]", valid + " {}",
                        "{\"" + name + "\":\" \\t\"}", "{\"" + name + "\":3}"}) {
                    assertEquals(400, postJson(client, server.port(), path, invalid).statusCode(),
                            path + " body: " + invalid);
                }
            }
        } finally {
            server.shutdown();
        }
    }

    private static HttpResponse<String> postJson(HttpClient client, int port, String path, String body)
            throws Exception {
        return send(client, request(port, path)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private static HttpRequest.Builder request(int port, String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(5));
    }

    private static HttpResponse<String> send(HttpClient client, HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
