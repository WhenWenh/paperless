package at.fhtw.swen.batch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AccessLogJob {

    private static final Logger log = LoggerFactory.getLogger(AccessLogJob.class);

    private final Path inputDir;
    private final String filenamePattern;

    public AccessLogJob(
            @Value("${batch.input-dir}") Path inputDir,
            @Value("${batch.filename-pattern}") String filenamePattern) {
        this.inputDir = inputDir;
        this.filenamePattern = filenamePattern;
    }

    @Scheduled(cron = "${batch.cron}", zone = "${batch.zone}")
    public void findFiles() throws IOException {
        List<String> filenames = new ArrayList<>();

        try (var entries = Files.newDirectoryStream(inputDir, filenamePattern)) {
            for (Path entry : entries) {
                if (Files.isRegularFile(entry)) {
                    filenames.add(entry.getFileName().toString());
                }
            }
        }

        filenames.sort(String::compareTo);
        log.info("Dateisuche: Ordner={}, Muster={}, Treffer={}, Dateien={}",
                inputDir, filenamePattern, filenames.size(), filenames);
    }
}