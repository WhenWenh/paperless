package at.fhtw.swen.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "batch")
public record BatchProperties(
        String cron,
        String zone,
        Path inputDir,
        Path archiveDir,
        Path errorDir,
        String filenamePattern
) {
}
