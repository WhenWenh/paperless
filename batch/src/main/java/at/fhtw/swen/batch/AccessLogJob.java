package at.fhtw.swen.batch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import at.fhtw.swen.batch.persistence.repository.AccessLogRepository;
import at.fhtw.swen.batch.service.AccessLogParser;
import at.fhtw.swen.batch.service.dto.AccessLog;
import at.fhtw.swen.batch.service.exception.InvalidAccessLogException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

@Component
public class AccessLogJob {

    private static final Logger log = LoggerFactory.getLogger(AccessLogJob.class);

    private final Path inputDir;
    private final String filenamePattern;
    private final AccessLogParser parser;
    private final AccessLogRepository repository;

    public AccessLogJob(
            @Value("${batch.input-dir}") Path inputDir,
            @Value("${batch.filename-pattern}") String filenamePattern,
            AccessLogParser parser,
            AccessLogRepository repository) {
        this.inputDir = inputDir;
        this.filenamePattern = filenamePattern;
        this.parser = parser;
        this.repository = repository;
    }

    @Scheduled(cron = "${batch.cron}", zone = "${batch.zone}")
    public void findFiles() throws IOException {
        List<String> filenames = new ArrayList<>();

        try (var entries = Files.newDirectoryStream(inputDir, filenamePattern)) {
            for (Path entry : entries) {
                if (Files.isRegularFile(entry)) {
                    filenames.add(entry.getFileName().toString());
                    processFile(entry);
                }
            }
        }

        filenames.sort(String::compareTo);
        log.info("File scan complete: directory={}, pattern={}, matches={}, files={}",
                inputDir, filenamePattern, filenames.size(), filenames);
    }

    private void processFile(Path file) {
        try {
            AccessLog accessLog = parser.parse(file);

            repository.save(accessLog);
            log.info("Processed access log: file={}, source={}, entries={}",
                    file.getFileName(), accessLog.source(), accessLog.entries().size());

            // TODO: Archive the file after successful processing.
        } catch (InvalidAccessLogException | IOException e) {
            log.warn("Skipped access log: file={}, reason={}",
                    file.getFileName(), e.getMessage());
        } catch (DataAccessException | TransactionException e) {
            log.error("Could not store access log: file={}", file.getFileName(), e);
        }
    }
}
