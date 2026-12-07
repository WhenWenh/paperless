package at.fhtw.swen.batch.service.impl;

import at.fhtw.swen.batch.config.BatchProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class FileSystemLogFileStoreTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-02T01:00:00Z"), ZoneOffset.UTC);

    @TempDir Path root;
    private Path input;
    private Path archive;
    private Path error;
    private FileSystemLogFileStore store;

    @BeforeEach
    void setUp() throws IOException {
        input = root.resolve("input");
        archive = root.resolve("archive");
        error = root.resolve("error");
        store = new FileSystemLogFileStore(
                new BatchProperties("* * * * * *", "UTC", input, archive, error, "access-*.xml"), clock);
        store.createDirectories();
    }

    @Test
    void createDirectories_shouldCreateMissingDirectories() {
        assertThat(input).isDirectory();
        assertThat(archive).isDirectory();
        assertThat(error).isDirectory();
    }

    @Test
    void findInputFiles_shouldReturnMatchingRegularFilesSorted() throws IOException {
        Files.writeString(input.resolve("access-b.xml"), "b");
        Files.writeString(input.resolve("access-a.xml"), "a");
        Files.writeString(input.resolve("other.xml"), "x");
        Files.createDirectory(input.resolve("access-dir.xml"));

        assertThat(store.findInputFiles())
                .extracting(p -> p.getFileName().toString())
                .containsExactly("access-a.xml", "access-b.xml");
    }

    @Test
    void archive_shouldMoveFileToArchive() throws IOException {
        Path file = Files.writeString(input.resolve("access-a.xml"), "content");

        Path target = store.archive(file);

        assertThat(file).doesNotExist();
        assertThat(target).isEqualTo(archive.resolve("access-a.xml"));
        assertThat(target).hasContent("content");
    }

    @Test
    void reject_shouldMoveFileToErrorDirectory() throws IOException {
        Path file = Files.writeString(input.resolve("access-bad.xml"), "broken");

        Path target = store.reject(file);

        assertThat(file).doesNotExist();
        assertThat(target).isEqualTo(error.resolve("access-bad.xml"));
        assertThat(target).hasContent("broken");
    }

    @Test
    void archive_shouldNotOverwriteExistingFile() throws IOException {
        Files.writeString(archive.resolve("access-a.xml"), "old");
        Path file = Files.writeString(input.resolve("access-a.xml"), "new");

        Path target = store.archive(file);

        assertThat(archive.resolve("access-a.xml")).hasContent("old");
        assertThat(target.getFileName().toString()).isEqualTo("access-a-20261202010000.xml");
        assertThat(target).hasContent("new");
    }

    @Test
    void archive_shouldAppendCounterWhenTimestampNameIsTaken() throws IOException {
        Files.writeString(archive.resolve("access-a.xml"), "first");
        Files.writeString(archive.resolve("access-a-20261202010000.xml"), "second");
        Path file = Files.writeString(input.resolve("access-a.xml"), "third");

        Path target = store.archive(file);

        assertThat(target.getFileName().toString()).isEqualTo("access-a-20261202010000-2.xml");
        assertThat(archive.resolve("access-a.xml")).hasContent("first");
        assertThat(archive.resolve("access-a-20261202010000.xml")).hasContent("second");
        assertThat(target).hasContent("third");
    }

    @Test
    void archive_shouldHandleNamesWithoutExtension() throws IOException {
        Files.writeString(archive.resolve("access-a"), "old");
        Path file = Files.writeString(input.resolve("access-a"), "new");

        assertThat(store.archive(file).getFileName().toString()).isEqualTo("access-a-20261202010000");
    }
}
