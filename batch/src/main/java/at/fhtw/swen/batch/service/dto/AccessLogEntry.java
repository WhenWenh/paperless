package at.fhtw.swen.batch.service.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AccessLogEntry(
        String id,
        OffsetDateTime timestamp,
        UUID documentId,
        String action
) {
}
