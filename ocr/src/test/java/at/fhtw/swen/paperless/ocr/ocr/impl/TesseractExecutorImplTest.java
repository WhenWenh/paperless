package at.fhtw.swen.paperless.ocr.ocr.impl;

import at.fhtw.swen.paperless.ocr.ocr.CommandExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TesseractExecutorImplTest {

    private static final Resource DOCUMENT =
            new ByteArrayResource(new byte[]{1, 2, 3});

    /** Records every command and answers like pdftoppm and tesseract would. */
    private static class FakeCommands implements CommandExecutor {

        final List<List<String>> calls = new ArrayList<>();
        final List<String> pageFiles;
        Path workDirectory;

        FakeCommands(String... pageFiles) {
            this.pageFiles = List.of(pageFiles);
        }

        @Override
        public String execute(String... command) throws IOException {
            calls.add(List.of(command));

            if ("pdftoppm".equals(command[0])) {
                workDirectory = Path.of(command[3]).getParent();
                for (String page : pageFiles) {
                    Files.write(workDirectory.resolve(page), new byte[]{9});
                }
                return "";
            }

            return "text of " + Path.of(command[1]).getFileName();
        }
    }

    @Test
    void extractText_pdf_shouldOcrPagesInNumericOrderAndJoinText() {
        FakeCommands commands =
                new FakeCommands("page-10.png", "page-2.png", "page-1.png");

        String text = new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "application/pdf");

        assertThat(text).isEqualTo(
                "text of page-1.png\ntext of page-2.png\ntext of page-10.png\n"
        );
        assertThat(commands.calls.get(0))
                .startsWith("pdftoppm", "-png");
        assertThat(commands.calls.get(0).get(2)).endsWith("input.pdf");
        assertThat(commands.calls.subList(1, 4))
                .allSatisfy(call -> {
                    assertThat(call.get(0)).isEqualTo("tesseract");
                    assertThat(call.get(2)).isEqualTo("stdout");
                });
        assertThat(commands.calls).hasSize(4);
    }

    @Test
    void extractText_pdf_shouldIgnoreFilesThatAreNotPageImages() {
        FakeCommands commands = new FakeCommands("page-1.png", "notes.txt", "page-1.jpg");

        String text = new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "application/pdf");

        assertThat(text).isEqualTo("text of page-1.png\n");
    }

    @Test
    void extractText_pdf_shouldDeleteTempDirectoryAfterwards() {
        FakeCommands commands = new FakeCommands("page-1.png", "page-2.png");

        new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "application/pdf");

        assertThat(commands.workDirectory).isNotNull().doesNotExist();
    }

    @Test
    void extractText_contentTypeShouldBeCaseInsensitive() {
        FakeCommands commands = new FakeCommands("page-1.png");

        String text = new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "Application/PDF");

        assertThat(text).isEqualTo("text of page-1.png\n");
    }

    @Test
    void extractText_pdfWithoutPages_shouldFailAndCleanUp() {
        FakeCommands commands = new FakeCommands();

        assertThatThrownBy(() -> new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "application/pdf"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("PDF conversion produced no page images");
        assertThat(commands.workDirectory).doesNotExist();
    }

    @Test
    void extractText_image_shouldCallTesseractDirectlyOnce() {
        FakeCommands commands = new FakeCommands();

        String text = new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "image/png");

        assertThat(text).isEqualTo("text of input.png");
        assertThat(commands.calls).hasSize(1);
        assertThat(commands.calls.get(0))
                .hasSize(3)
                .startsWith("tesseract")
                .endsWith("stdout");
        assertThat(commands.calls.get(0).get(1)).endsWith("input.png");
    }

    @Test
    void extractText_image_shouldUseExtensionOfContentType() {
        for (String[] pair : new String[][]{
                {"image/jpeg", "input.jpg"}, {"image/tiff", "input.tiff"},
                {"image/bmp", "input.bmp"}, {"image/gif", "input.gif"},
                {"image/webp", "input.webp"}}) {

            String text = new TesseractExecutorImpl(new FakeCommands())
                    .extractText(DOCUMENT, pair[0]);

            assertThat(text).isEqualTo("text of " + pair[1]);
        }
    }

    @Test
    void extractText_failingCommand_shouldSurfaceAsIllegalStateException() {
        CommandExecutor failing = command -> {
            throw new IOException("tesseract not installed");
        };

        assertThatThrownBy(() -> new TesseractExecutorImpl(failing)
                .extractText(DOCUMENT, "image/png"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("OCR processing failed")
                .hasRootCauseMessage("tesseract not installed");
    }

    @Test
    void extractText_commandExitFailure_shouldPropagateAndCleanUp() {
        List<Path> directories = new ArrayList<>();
        CommandExecutor failing = command -> {
            directories.add(Path.of(command[1]).getParent());
            throw new IllegalStateException("Command failed (1): tesseract");
        };

        assertThatThrownBy(() -> new TesseractExecutorImpl(failing)
                .extractText(DOCUMENT, "image/png"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Command failed");
        assertThat(directories).singleElement().satisfies(
                directory -> assertThat(directory).doesNotExist());
    }

    @Test
    void extractText_unsupportedContentType_shouldBeRejectedWithoutRunningCommands() {
        FakeCommands commands = new FakeCommands();

        assertThatThrownBy(() -> new TesseractExecutorImpl(commands)
                .extractText(DOCUMENT, "text/plain"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported content type: text/plain");
        assertThat(commands.calls).isEmpty();
    }

    @Test
    void extractText_unreadableDocument_shouldFailAsIllegalState() {
        Resource broken = new ByteArrayResource(new byte[0]) {
            @Override
            public java.io.InputStream getInputStream() throws IOException {
                throw new IOException("disk gone");
            }
        };

        assertThatThrownBy(() -> new TesseractExecutorImpl(new FakeCommands())
                .extractText(broken, "image/png"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("OCR processing failed");
    }
}
