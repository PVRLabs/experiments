# LangChain4j with CoilBase, without Spring

A small application that wires [LangChain4j](https://docs.langchain4j.dev/) 1.24.1 into CoilBase 0.1.0 and Avaje Jex.
The CoilBase guide is [Building AI Applications with CoilBase and LangChain4j](https://github.com/PVRLabs/coilbase/blob/main/docs/langchain4j.md).

This project is not a CoilBase module. It does not call a model API.

## Question

Can an ordinary Java service use LangChain4j for a chat reply, a typed record, and one tool call, with no Spring
artifact on the classpath?

## Method

Checked on 2026-12-04 with Temurin 25.0.4.1. The compiler release is 21 because Jex requires it.

- Compile dependencies: `dev.langchain4j:langchain4j:1.24.1` and `xyz.pvrlabs:coilbase-jex:0.1.0` from the PVR Labs
  Maven repository. No provider module and no `langchain4j-spring-boot` starter.
- `SupportReplyService` takes a `ChatModel` and an `Arithmetic` tool object and builds an `AiServices` proxy in its
  constructor.
- Tests implement `ChatModel` and return canned responses. No API key, database, or local model.
- The tool test returns a call to `add` with `{"a":2,"b":3}`. The service must put the tool text `5` on the next
  request. Argument names come from `@P(name = ...)`, because `-parameters` is off.
- `SupportApplication` extends `CoilBaseJexApplication` with no datasource. `SupportApplicationTest` starts it on
  port 0, reads `GET /reply` over loopback HTTP, and checks that the port refuses connections after `shutdown()`.
  The class is named `*Test` so Surefire's default includes run it.
- Spring check: `Class.forName` for `ApplicationContext` and `SpringApplication`, plus the dependency trees below.

From this directory:

```sh
mvn test
mvn dependency:tree
```

## Result

`mvn test` passed five tests: text reply, `Summary` record, tool result `5`, Spring classes absent, and the Jex
start, request, and shutdown check.

The high-level `langchain4j` jar brings `opennlp-tools` 2.5.12, Jackson 2.23, JSpecify, SLF4J API 2.0.20, and Mutiny
Zero, plus `langchain4j-core`. JUnit 5.13.4 is test-scoped. No `org.springframework` coordinate appears.

Not run: a real provider, JSON Schema enforcement, chat memory, RAG, streaming, embeddings, MCP, and Native Image.
`AiServices` is a reflective proxy. GraalVM reachability was not checked.

## Dependency trees

| File | What it resolves |
| --- | --- |
| [results/dependency-tree.txt](results/dependency-tree.txt) | `langchain4j` 1.24.1 alone, before Jex was added |
| [results/dependency-tree-jex.txt](results/dependency-tree-jex.txt) | This application: `langchain4j` plus `coilbase-jex` 0.1.0, verbose |
| [results/dependency-tree-openai-module.txt](results/dependency-tree-openai-module.txt) | `langchain4j-open-ai` 1.24.1 alone, not compiled into this app |
| [results/dependency-tree-openai-java.txt](results/dependency-tree-openai-java.txt) | `com.openai:openai-java` 4.117.0 alone, not compiled into this app |

With `coilbase-jex` 0.1.0, Maven keeps Jackson 2.23.0 from LangChain4j and omits CoilBase's Jackson 2.22.4.
`jackson-datatype-jsr310` 2.22.4 stays. SLF4J API 2.0.20 wins over 2.0.17 (Jdbi) and 2.0.18 (OpenNLP). The Jex test
ran on that mix. Jackson was not pinned.

`langchain4j-open-ai` without the high-level `langchain4j` jar has no OpenNLP. `ChatModel` lives in `langchain4j-core`.
That tree still includes Jackson 2.23, JTokkit 1.1.0, Mutiny Zero, the JDK HTTP client, and
`langchain4j-reactive-streaming` 1.24.1-beta34. `AiServices` and the record parser stay on the high-level jar, which is
what brings OpenNLP. That provider module was not wired in.

`com.openai:openai-java` 4.117.0 has no OpenNLP and no LangChain4j. It pulls OkHttp 4.12, Kotlin stdlib 1.8, Jackson
2.18.9, and victools jsonschema. It is a provider-specific client, not a stand-in for `AiServices`, and it was not
integrated here.
