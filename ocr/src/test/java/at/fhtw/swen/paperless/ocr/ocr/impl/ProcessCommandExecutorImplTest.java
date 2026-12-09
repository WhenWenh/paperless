package at.fhtw.swen.paperless.ocr.ocr.impl;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessCommandExecutorImplTest {

    private final ProcessCommandExecutorImpl executor =
            new ProcessCommandExecutorImpl();

    private static String java() {
        return ProcessHandle.current().info().command().orElseThrow();
    }

    @Test
    void execute_shouldReturnStandardOutputOfSuccessfulCommand() throws IOException {
        // "--version" prints to stdout, "-version" would print to stderr
        String output = executor.execute(java(), "--version");

        assertThat(output).isNotBlank();
        assertThat(output).contains(System.getProperty("java.specification.version"));
    }

    @Test
    void execute_nonZeroExit_shouldThrowWithCommandAndExitCode() {
        assertThatThrownBy(() -> executor.execute(java(), "--no-such-option-xyz"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Command failed (")
                .hasMessageContaining("--no-such-option-xyz");
    }

    @Test
    void execute_missingExecutable_shouldThrowIoException() {
        assertThatThrownBy(() -> executor.execute("paperless-no-such-binary-xyz"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void execute_interruptedThread_shouldThrowIoExceptionAndKeepInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> executor.execute(java(), "--version"))
                    .isInstanceOf(IOException.class)
                    .hasMessage("Command interrupted");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
