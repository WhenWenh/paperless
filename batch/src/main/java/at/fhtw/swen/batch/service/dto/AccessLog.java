package at.fhtw.swen.batch.service.dto;

import java.util.List;

public record AccessLog(
        String source,
        List<AccessLogEntry> entries
) {
}
