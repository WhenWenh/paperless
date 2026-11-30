package at.fhtw.swen.batch.persistence.repository;

import at.fhtw.swen.batch.service.dto.AccessLog;
import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AccessLogRepository {

    private static final String INSERT_ACCESS_LOG = """
            INSERT INTO access_logs (source, event_id, accessed_at, document_id, action)
            VALUES (:source, :eventId, :accessedAt, :documentId, :action)
            ON CONFLICT (source, event_id) DO NOTHING
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public AccessLogRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void save(AccessLog accessLog) {
        SqlParameterSource[] rows = new SqlParameterSource[accessLog.entries().size()];
        for (int i = 0; i < rows.length; i++) {
            AccessLogEntry entry = accessLog.entries().get(i);
            rows[i] = new MapSqlParameterSource()
                    .addValue("source", accessLog.source())
                    .addValue("eventId", entry.id())
                    .addValue("accessedAt", entry.timestamp())
                    .addValue("documentId", entry.documentId())
                    .addValue("action", entry.action());
        }
        jdbc.batchUpdate(INSERT_ACCESS_LOG, rows);
    }
}
