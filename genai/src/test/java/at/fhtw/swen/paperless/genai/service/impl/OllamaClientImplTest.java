package at.fhtw.swen.paperless.genai.service.impl;

import at.fhtw.swen.paperless.genai.service.exception.GenaiException;
import at.fhtw.swen.paperless.genai.service.impl.StubHttpServer.Reply;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Failure cases wait through the client's real retry backoff (2 s + 4 s). */
class OllamaClientImplTest {

    private static final String PROMPT = "Summarize: the invoice totals 42 euros";

    @Test
    void generate_shouldReturnTrimmedSummaryAndSendCorrectRequest() {
        try (StubHttpServer server = new StubHttpServer(new Reply(200,
                "{\"model\":\"qwen-test\",\"response\":\"  A short summary.\\n\",\"done\":true}"))) {

            String summary = new OllamaClientImpl(server.baseUrl(), "qwen-test")
                    .generate(PROMPT);

            assertThat(summary).isEqualTo("A short summary.");
            assertThat(server.requests()).singleElement().satisfies(request -> {
                assertThat(request.method()).isEqualTo("POST");
                assertThat(request.path()).isEqualTo("/api/generate");
                assertThat(request.headers().getFirst("Content-Type"))
                        .startsWith("application/json");
                assertThat(request.body())
                        .contains("\"model\":\"qwen-test\"")
                        .contains("the invoice totals 42 euros")
                        .contains("\"stream\":false");
            });
        }
    }

    @Test
    void generate_shouldRetryAfterServerErrorAndThenSucceed() {
        try (StubHttpServer server = new StubHttpServer(
                new Reply(500, "{\"error\":\"overloaded\"}"),
                new Reply(200, "{\"response\":\"Second try\",\"done\":true}"))) {

            String summary = new OllamaClientImpl(server.baseUrl(), "m").generate(PROMPT);

            assertThat(summary).isEqualTo("Second try");
            assertThat(server.requests()).hasSize(2);
        }
    }

    @Test
    void generate_nonSuccessStatus_shouldThrowGenaiExceptionAfterThreeAttempts() {
        try (StubHttpServer server = new StubHttpServer(
                new Reply(503, "{\"error\":\"model not loaded\"}"))) {

            assertThatThrownBy(() -> new OllamaClientImpl(server.baseUrl(), "m").generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasMessage("Ollama generation failed after 3 attempts")
                    .hasCauseInstanceOf(RuntimeException.class);
            assertThat(server.requests()).hasSizeGreaterThanOrEqualTo(3);
        }
    }

    @Test
    void generate_malformedBody_shouldThrowGenaiException() {
        try (StubHttpServer server = new StubHttpServer(new Reply(200, "this is not json"))) {

            assertThatThrownBy(() -> new OllamaClientImpl(server.baseUrl(), "m").generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasMessage("Ollama generation failed after 3 attempts");
        }
    }

    @Test
    void generate_emptyAnswer_shouldThrowGenaiExceptionWithEmptyResponseCause() {
        try (StubHttpServer server = new StubHttpServer(new Reply(200, "{\"done\":true}"))) {

            assertThatThrownBy(() -> new OllamaClientImpl(server.baseUrl(), "m").generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause().hasMessage("Ollama returned an empty response");
        }
    }

    @Test
    void generate_interruptedWhileWaitingToRetry_shouldStopAndKeepInterruptFlag() {
        try (StubHttpServer server = new StubHttpServer(new Reply(500, "{}"))) {
            Thread.currentThread().interrupt();

            assertThatThrownBy(() -> new OllamaClientImpl(server.baseUrl(), "m").generate(PROMPT))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Interrupted while waiting to retry Ollama request");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
