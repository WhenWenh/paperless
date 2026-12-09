package at.fhtw.swen.batch.service.impl;

import at.fhtw.swen.batch.service.exception.InvalidAccessLogException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlAccessLogParserTest {

    private static final Path MULTIPLE = Path.of("examples", "access-multiple.xml");
    private static ValidatorFactory validatorFactory;
    private static XmlAccessLogParser parser;

    @BeforeAll
    static void createParser() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        parser = new XmlAccessLogParser(validatorFactory.getValidator());
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void readsSingleAccessWithAllFields() throws IOException {
        var log = parser.parse(Path.of("examples", "access-single.xml"));

        assertEquals("partner-portal", log.source());
        assertEquals(1, log.entries().size());
        var entry = log.entries().getFirst();
        assertEquals("evt-001", entry.id());
        assertEquals(Instant.parse("2026-11-30T08:15:00Z"), entry.timestamp().toInstant());
        assertEquals(UUID.fromString("00000000-0000-4000-8000-000000000001"), entry.documentId());
        assertEquals("DOWNLOAD", entry.action());
    }

    @Test
    void readsBothEntriesInFileOrder() throws IOException {
        var entries = parser.parse(MULTIPLE).entries();

        assertEquals(2, entries.size());
        assertEquals("evt-002", entries.getFirst().id());
        assertEquals("VIEW", entries.getFirst().action());
        assertEquals("evt-003", entries.getLast().id());
        assertEquals("DOWNLOAD", entries.getLast().action());
    }

    @Test
    void rejectsFileWhenSecondActionIsInvalid(@TempDir Path directory) throws IOException {
        String xml = Files.readString(MULTIPLE).replace("action=\"DOWNLOAD\"", "action=\"PRINT\"");
        Path file = Files.writeString(directory.resolve("access-invalid.xml"), xml);

        var error = assertThrows(InvalidAccessLogException.class, () -> parser.parse(file));

        assertTrue(error.getMessage().contains("entries[1].action"), error::getMessage);
    }

    @Test
    void rejectsDuplicateEventId(@TempDir Path directory) throws IOException {
        String xml = Files.readString(MULTIPLE).replace("id=\"evt-003\"", "id=\"evt-002\"");
        Path file = Files.writeString(directory.resolve("access-duplicate.xml"), xml);

        var error = assertThrows(InvalidAccessLogException.class, () -> parser.parse(file));

        assertEquals("Duplicate event ID in the file: evt-002", error.getMessage());
    }

    @Test
    void readsOptionalAccessedBy() throws IOException {
        var entries = parser.parse(Path.of("src", "test", "resources", "access-logs", "valid.xml")).entries();

        assertEquals(2, entries.size());
        assertEquals("anna.huber", entries.getFirst().accessedBy());
        assertNull(entries.getLast().accessedBy());
    }

    @Test
    void rejectsMalformedXml() {
        Path file = Path.of("src", "test", "resources", "access-logs", "malformed.xml");

        var error = assertThrows(InvalidAccessLogException.class, () -> parser.parse(file));

        assertTrue(error.getMessage().startsWith("Could not read the XML file"), error::getMessage);
    }

    @Test
    void rejectsEmptyFile() {
        Path file = Path.of("src", "test", "resources", "access-logs", "empty.xml");

        assertThrows(InvalidAccessLogException.class, () -> parser.parse(file));
    }

    @Test
    void parsesEntryWithUnknownDocumentId() throws IOException {
        // Whether the document exists is decided by the import, not by the parser.
        var log = parser.parse(Path.of("src", "test", "resources", "access-logs", "unknown-document.xml"));

        assertEquals(new UUID(0, 0), log.entries().getFirst().documentId());
    }

    @Test
    void rejectsWrongRootElement(@TempDir Path directory) throws IOException {
        Path file = Files.writeString(directory.resolve("access-root.xml"), "<other/>");

        var error = assertThrows(InvalidAccessLogException.class, () -> parser.parse(file));

        assertEquals("The root element must be <accessLog>", error.getMessage());
    }
}
