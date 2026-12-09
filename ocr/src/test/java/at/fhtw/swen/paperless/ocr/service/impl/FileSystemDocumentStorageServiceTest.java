package at.fhtw.swen.paperless.ocr.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The service reads from the fixed directory /tmp/paperless (the shared
 * volume of the containers), so the test writes a uniquely named file there.
 */
class FileSystemDocumentStorageServiceTest {

    private static final Path STORAGE = Path.of("/tmp/paperless");

    private final FileSystemDocumentStorageService service =
            new FileSystemDocumentStorageService();

    @Test
    void load_existingFile_shouldReturnItsContent() throws IOException {
        UUID id = UUID.randomUUID();
        Files.createDirectories(STORAGE);
        Path file = STORAGE.resolve(id.toString());
        Files.writeString(file, "stored bytes");

        try {
            Resource resource = service.load(id);

            assertThat(resource.exists()).isTrue();
            assertThat(resource.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                    .isEqualTo("stored bytes");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void load_missingFile_shouldThrowWithStorageUuid() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> service.load(id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Document not found: " + id);
    }
}
