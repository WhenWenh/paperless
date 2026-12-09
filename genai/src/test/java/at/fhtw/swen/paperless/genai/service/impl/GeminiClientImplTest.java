package at.fhtw.swen.paperless.genai.service.impl;

import at.fhtw.swen.paperless.genai.service.exception.GenaiException;
import at.fhtw.swen.paperless.genai.service.impl.StubHttpServer.Reply;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Failure cases wait through the client's real retry backoff (2 s + 4 s). */
class GeminiClientImplTest {

    private static final String PROMPT = "Summarize: the invoice totals 42 euros";

    private static String answer(String text) {
        return "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\""
                + text + "\"}]},\"finishReason\":\"STOP\"}]}";
    }

    private static GeminiClientImpl client(StubHttpServer server) {
        return new GeminiClientImpl("test-key", "gemini-test", server.baseUrl());
    }

    @Test
    void generate_shouldReturnTrimmedSummaryAndSendCorrectRequest() {
        try (StubHttpServer server = new StubHttpServer(
                new Reply(200, answer("  Gemini summary.\\n")))) {

            String summary = client(server).generate(PROMPT);

            assertThat(summary).isEqualTo("Gemini summary.");
            assertThat(server.requests()).singleElement().satisfies(request -> {
                assertThat(request.method()).isEqualTo("POST");
                assertThat(request.path())
                        .isEqualTo("/v1beta/models/gemini-test:generateContent");
                assertThat(request.headers().getFirst("x-goog-api-key"))
                        .isEqualTo("test-key");
                assertThat(request.body()).contains("the invoice totals 42 euros");
            });
        }
    }

    @Test
    void generate_shouldRetryAfterServerErrorAndThenSucceed() {
        try (StubHttpServer server = new StubHttpServer(
                new Reply(500, "{\"error\":{\"code\":500,\"message\":\"boom\",\"status\":\"INTERNAL\"}}"),
                new Reply(200, answer("Second try")))) {

            assertThat(client(server).generate(PROMPT)).isEqualTo("Second try");
            assertThat(server.requests()).hasSize(2);
        }
    }

    @Test
    void generate_nonSuccessStatus_shouldThrowGenaiExceptionAfterThreeAttempts() {
        try (StubHttpServer server = new StubHttpServer(new Reply(403,
                "{\"error\":{\"code\":403,\"message\":\"bad key\",\"status\":\"PERMISSION_DENIED\"}}"))) {

            assertThatThrownBy(() -> client(server).generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasMessage("Gemini generation failed after 3 attempts")
                    .hasCauseInstanceOf(RuntimeException.class);
            assertThat(server.requests()).hasSize(3);
        }
    }

    @Test
    void generate_malformedBody_shouldThrowGenaiException() {
        try (StubHttpServer server = new StubHttpServer(new Reply(200, "this is not json"))) {

            assertThatThrownBy(() -> client(server).generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasMessage("Gemini generation failed after 3 attempts");
        }
    }

    @Test
    void generate_emptyAnswer_shouldThrowGenaiExceptionWithEmptyResponseCause() {
        try (StubHttpServer server = new StubHttpServer(new Reply(200, "{}"))) {

            assertThatThrownBy(() -> client(server).generate(PROMPT))
                    .isInstanceOf(GenaiException.class)
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause().hasMessage("Gemini returned an empty response");
        }
    }

    @Test
    void generate_interruptedWhileWaitingToRetry_shouldStopAndKeepInterruptFlag() {
        try (StubHttpServer server = new StubHttpServer(new Reply(500, "{}"))) {
            Thread.currentThread().interrupt();

            assertThatThrownBy(() -> client(server).generate(PROMPT))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Interrupted while waiting to retry Gemini request");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void constructor_withoutBaseUrl_shouldUseSdkDefaults() {
        GeminiClientImpl client = new GeminiClientImpl("test-key", "gemini-test");

        assertThat(client).isNotNull();
    }
}
