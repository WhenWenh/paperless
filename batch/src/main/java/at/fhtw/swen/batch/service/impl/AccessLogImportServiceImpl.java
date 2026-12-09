package at.fhtw.swen.batch.service.impl;

import org.springframework.beans.factory.annotation.Autowired;
import at.fhtw.swen.batch.persistence.repository.AccessLogRepository;
import at.fhtw.swen.batch.service.AccessLogImportService;
import at.fhtw.swen.batch.service.AccessLogParser;
import at.fhtw.swen.batch.service.LogFileStore;
import at.fhtw.swen.batch.service.dto.AccessLog;
import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import at.fhtw.swen.batch.service.dto.ImportSummary;
import at.fhtw.swen.batch.service.exception.InvalidAccessLogException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionOperations;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

@Service
public class AccessLogImportServiceImpl implements AccessLogImportService {

    private static final Logger log = LoggerFactory.getLogger(AccessLogImportServiceImpl.class);

    private final AccessLogParser parser;
    private final AccessLogRepository repository;
    private final LogFileStore fileStore;
    private final TransactionOperations transactions;
    private final Clock clock;

    @Autowired
    public AccessLogImportServiceImpl(AccessLogParser parser,
                                      AccessLogRepository repository,
                                      LogFileStore fileStore,
                                      TransactionOperations transactions) {
        this(parser, repository, fileStore, transactions, Clock.systemUTC());
    }

    AccessLogImportServiceImpl(AccessLogParser parser,
                               AccessLogRepository repository,
                               LogFileStore fileStore,
                               TransactionOperations transactions,
                               Clock clock) {
        this.parser = parser;
        this.repository = repository;
        this.fileStore = fileStore;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public ImportSummary importAll() {
        List<Path> files;
        try {
            files = fileStore.findInputFiles();
        } catch (IOException e) {
            log.error("Could not list the input directory", e);
            return new ImportSummary(0, 0, 0, 0, 0, 0, 0);
        }

        Counters total = new Counters();
        for (Path file : files) {
            importFile(file, total);
        }

        ImportSummary summary = new ImportSummary(files.size(), total.archived, total.rejected,
                total.deferred, total.imported, total.skipped, total.duplicate);
        log.info("Import run finished: filesSeen={}, archived={}, rejected={}, deferred={}, "
                        + "entriesImported={}, entriesSkipped={}, entriesDuplicate={}",
                summary.filesSeen(), summary.filesArchived(), summary.filesRejected(),
                summary.filesDeferred(), summary.entriesImported(), summary.entriesSkipped(),
                summary.entriesDuplicate());
        return summary;
    }

    private void importFile(Path file, Counters total) {
        AccessLog accessLog;
        try {
            accessLog = parser.parse(file);
        } catch (InvalidAccessLogException | IOException e) {
            log.warn("Rejected access log: file={}, reason={}", file.getFileName(), e.getMessage());
            move(file, total, false);
            return;
        }

        Counters fileCounters = new Counters();
        try {
            transactions.executeWithoutResult(status -> store(accessLog, fileCounters));
        } catch (DataAccessException | TransactionException e) {
            // The database, not the file, is at fault: leave the file for the next run.
            log.error("Could not store access log, leaving it in place: file={}", file.getFileName(), e);
            total.deferred++;
            return;
        }

        total.add(fileCounters);
        log.info("Imported access log: file={}, source={}, imported={}, skipped={}, duplicate={}",
                file.getFileName(), accessLog.source(), fileCounters.imported, fileCounters.skipped, fileCounters.duplicate);
        move(file, total, true);
    }

    private void store(AccessLog accessLog, Counters counters) {
        for (AccessLogEntry entry : accessLog.entries()) {
            if (!repository.documentExists(entry.documentId())) {
                log.warn("Skipped entry for unknown document: source={}, eventId={}, documentId={}",
                        accessLog.source(), entry.id(), entry.documentId());
                counters.skipped++;
            } else if (repository.accessExists(accessLog.source(), entry.id())) {
                counters.duplicate++;
            } else {
                repository.insert(accessLog.source(), entry, clock.instant());
                counters.imported++;
            }
        }
    }

    private void move(Path file, Counters total, boolean success) {
        try {
            Path target = success ? fileStore.archive(file) : fileStore.reject(file);
            log.info("Moved {} to {}", file.getFileName(), target);
            if (success) {
                total.archived++;
            } else {
                total.rejected++;
            }
        } catch (IOException e) {
            log.error("Could not move file: file={}", file.getFileName(), e);
            total.deferred++;
        }
    }

    private static final class Counters {
        int archived;
        int rejected;
        int deferred;
        int imported;
        int skipped;
        int duplicate;

        void add(Counters other) {
            imported += other.imported;
            skipped += other.skipped;
            duplicate += other.duplicate;
        }
    }
}
