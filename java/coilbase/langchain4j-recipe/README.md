# LangChain4j with CoilBase: AI-powered Java applications without Spring Boot

## Overview

Run a small Java HTTP application that answers questions, turns notes into a typed summary, and lets a model call a Java addition tool. CoilBase 0.1.0 and Avaje Jex host the routes. LangChain4j 1.24.1 handles model requests, response parsing, and tool execution. Ordinary Java constructors wire the application, so it needs no Spring Boot, Spring AI, DI container, or database.

## Quick start

Install a JDK (Java 21 or later), Maven 3.9 or later, Git, and curl. Check that `mvn -version` reports Java 21 or later.

```sh
git clone https://github.com/PVRLabs/experiments.git
cd experiments/java/coilbase/langchain4j-recipe

printf 'OpenAI API key: '
read -rs OPENAI_API_KEY
printf '\n'
export OPENAI_API_KEY
mvn compile exec:java
```

The shell commands above work in Bash and Zsh. The first build downloads dependencies from Maven Central and the PVR Labs Maven repository. The application listens on `127.0.0.1:8080` by default. Press Ctrl+C to stop it.

| Environment variable | Value |
| --- | --- |
| `OPENAI_API_KEY` | Required. Use an API key for the selected endpoint. |
| `OPENAI_MODEL` | Defaults to `gpt-4o-mini`. Choose a model that supports function calling to exercise the arithmetic route. |
| `OPENAI_BASE_URL` | Defaults to `https://api.openai.com/v1`. Set the API base URL, including its version prefix if required. |
| `PORT` | Defaults to `8080`. Accepts integers from 1 to 65535. |

For a local OpenAI-compatible endpoint, set `OPENAI_BASE_URL` to its API base URL and `OPENAI_MODEL` to the model it serves. Set `OPENAI_API_KEY=unused` if the endpoint accepts a placeholder bearer token. It must implement Chat Completions, including tool calls and tool-result messages for the arithmetic example. Live compatibility with individual local providers is unverified. [LangChain4j OpenAI-compatible models](https://docs.langchain4j.dev/integrations/language-models/openai-compatible/)

## Try the application

Run these in another terminal while the application is up. Replace `8080` if you set a custom port.

**Plain text chat**

```sh
curl --fail-with-body 'http://127.0.0.1:8080/reply' \
  -H 'Content-Type: application/json' \
  --data '{"q":"What is constructor wiring in Java?"}'
```

```text
Constructor wiring passes a class its dependencies through its constructor.
```

**Structured summary**

```sh
curl --fail-with-body 'http://127.0.0.1:8080/summary' \
  -H 'Content-Type: application/json' \
  --data '{"notes":"- API returned errors\n- Retries exhausted"}'
```

```json
{"title":"API outage","itemCount":2}
```

**Arithmetic tool call**

```sh
curl --fail-with-body 'http://127.0.0.1:8080/calculate' \
  -H 'Content-Type: application/json' \
  --data '{"q":"Use the addition tool to add 2 and 3."}'
```

```text
The sum is 5.
```

These are representative responses. The wording and summary can vary, and the model decides whether to request the tool. Each route accepts POST with `Content-Type: application/json`. Unsupported content types return HTTP 415. Malformed JSON and missing, non-string, or blank fields return HTTP 400. If a request returns HTTP 500, check the application logs and verify your endpoint, key, and model settings.

## How it works

[SupportApplication](src/main/java/pvrlabs/experiments/langchain4j/SupportApplication.java) builds the model explicitly and passes it into the application constructor. CoilBase starts Jex with the registered routes and JSON serialization. Jex handles JVM shutdown. Inside the application constructor, the same model is passed into the service.

```java
var model = OpenAiChatModel.builder()
        .apiKey(apiKey())
        .modelName(envOrDefault("OPENAI_MODEL", "gpt-4o-mini"))
        .baseUrl(baseUrl())
        .build();
new SupportApplication(model).start(port);
```

[SupportReplyService](src/main/java/pvrlabs/experiments/langchain4j/SupportReplyService.java) uses `AiServices` to implement Java interfaces. For the summary, LangChain4j parses model-generated JSON into the record and Jex serializes it as the HTTP response. The model is prompted for JSON, with no provider JSON Schema mode enabled.

```java
@UserMessage("Summarize these notes as JSON with title and itemCount: {{it}}")
Summary summarize(String notes);

public record Summary(String title, int itemCount) {}
```

The arithmetic AI service gets a plain Java object via `.tools(arithmetic)`. When the model requests the tool, LangChain4j invokes the method and sends the result back to the model. `@P` supplies stable argument names.

```java
@Tool("Add two integers")
public int add(@P(name = "a") int a, @P(name = "b") int b) {
    return a + b;
}
```

## Run the tests offline

```sh
mvn test
```

The tests drive the service and all three Jex routes with deterministic stand-in models. They require no API key, external model, or database. Once Maven has cached the dependencies and plugins, use `mvn -o test` to disable Maven network access too.

## Integration findings

See the [integration findings](integration-findings.md) for verified versions, dependency resolution, historical trees, and limitations. The runnable example adds LangChain4j’s OpenAI provider module. Its [dependency tree](results/dependency-tree-runnable.txt) contains no Spring dependencies.

## Further reading

- [CoilBase](https://github.com/PVRLabs/coilbase)
- [CoilBase LangChain4j integration guide](https://github.com/PVRLabs/coilbase/blob/main/docs/langchain4j.md)
- [LangChain4j AI Services](https://docs.langchain4j.dev/tutorials/ai-services)
- [LangChain4j structured outputs](https://docs.langchain4j.dev/tutorials/structured-outputs)
- [LangChain4j tools](https://docs.langchain4j.dev/tutorials/tools)
- [LangChain4j OpenAI model integration](https://docs.langchain4j.dev/integrations/language-models/open-ai/)
