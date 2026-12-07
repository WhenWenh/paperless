package at.fhtw.swen.batch.persistence.repository;

import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JdbcTest(properties = "spring.sql.init.schema-locations=classpath:schema-h2.sql")
@Import(AccessLogRepository.class)
class AccessLogRepositoryTest {

    private static final Instant IMPORTED_AT = Instant.parse("2026-12-02T01:00:00Z");

    @Autowired private AccessLogRepository repository;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void documentExists_shouldOnlyMatchStoredDocuments() {
        UUID known = createDocument("Invoice");

        assertThat(repository.documentExists(known)).isTrue();
        assertThat(repository.documentExists(UUID.randomUUID())).isFalse();
    }

    @Test
    void insert_shouldPersistAllColumns() {
        UUID documentId = createDocument("Invoice");

        repository.insert("partner-portal", entry("evt-1", documentId, "anna.huber"), IMPORTED_AT);

        var row = jdbc.queryForMap("SELECT * FROM document_access");
        assertThat(row.get("DOCUMENT_ID")).isEqualTo(documentId);
        assertThat(row.get("SOURCE")).isEqualTo("partner-portal");
        assertThat(row.get("EVENT_ID")).isEqualTo("evt-1");
        assertThat(row.get("ACCESSED_BY")).isEqualTo("anna.huber");
        assertThat(row.get("ACTION")).isEqualTo("VIEW");
        assertThat(row.get("ID")).isNotNull();
        assertThat(((OffsetDateTime) row.get("ACCESSED_AT")).toInstant())
                .isEqualTo(Instant.parse("2026-12-01T14:32:10Z"));
        assertThat(((OffsetDateTime) row.get("IMPORTED_AT")).toInstant()).isEqualTo(IMPORTED_AT);
    }

    @Test
    void insert_shouldAllowMissingAccessedBy() {
        UUID documentId = createDocument("Invoice");

        repository.insert("partner-portal", entry("evt-1", documentId, null), IMPORTED_AT);

        assertThat(jdbc.queryForObject("SELECT accessed_by FROM document_access", String.class)).isNull();
    }

    @Test
    void accessExists_shouldMatchSourceAndEventId() {
        UUID documentId = createDocument("Invoice");
        repository.insert("partner-portal", entry("evt-1", documentId, null), IMPORTED_AT);

        assertThat(repository.accessExists("partner-portal", "evt-1")).isTrue();
        assertThat(repository.accessExists("partner-portal", "evt-2")).isFalse();
        assertThat(repository.accessExists("other-portal", "evt-1")).isFalse();
    }

    @Test
    void insert_shouldRejectDuplicateEvent() {
        UUID documentId = createDocument("Invoice");
        repository.insert("partner-portal", entry("evt-1", documentId, null), IMPORTED_AT);

        assertThatThrownBy(() ->
                repository.insert("partner-portal", entry("evt-1", documentId, null), IMPORTED_AT))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void insert_shouldRejectUnknownDocument() {
        assertThatThrownBy(() ->
                repository.insert("partner-portal", entry("evt-1", UUID.randomUUID(), null), IMPORTED_AT))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID createDocument(String title) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO documents (id, title) VALUES (?, ?)", id, title);
        return id;
    }

    private static AccessLogEntry entry(String eventId, UUID documentId, String accessedBy) {
        return new AccessLogEntry(eventId, OffsetDateTime.parse("2026-12-01T14:32:10Z"),
                documentId, "VIEW", accessedBy);
    }
}
