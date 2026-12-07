package at.fhtw.swen.batch.persistence.repository;

import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
public class AccessLogRepository {

    private static final String DOCUMENT_EXISTS =
            "SELECT COUNT(*) FROM documents WHERE id = :id";

    private static final String EVENT_EXISTS = """
            SELECT COUNT(*) FROM document_access
            WHERE source = :source AND event_id = :eventId
            """;

    private static final String INSERT_ACCESS = """
            INSERT INTO document_access
                (id, document_id, source, event_id, accessed_by, action, accessed_at, imported_at)
            VALUES
                (:id, :documentId, :source, :eventId, :accessedBy, :action, :accessedAt, :importedAt)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public AccessLogRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean documentExists(UUID documentId) {
        return count(DOCUMENT_EXISTS, new MapSqlParameterSource("id", documentId)) > 0;
    }

    public boolean accessExists(String source, String eventId) {
        return count(EVENT_EXISTS, new MapSqlParameterSource()
                .addValue("source", source)
                .addValue("eventId", eventId)) > 0;
    }

    public void insert(String source, AccessLogEntry entry, Instant importedAt) {
        jdbc.update(INSERT_ACCESS, new MapSqlParameterSource()
                .addValue("id", UUID.randomUUID())
                .addValue("documentId", entry.documentId())
                .addValue("source", source)
                .addValue("eventId", entry.id())
                .addValue("accessedBy", entry.accessedBy())
                .addValue("action", entry.action())
                .addValue("accessedAt", entry.timestamp())
                .addValue("importedAt", OffsetDateTime.ofInstant(importedAt, ZoneOffset.UTC)));
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long result = jdbc.queryForObject(sql, params, Long.class);
        return result == null ? 0 : result;
    }
}
