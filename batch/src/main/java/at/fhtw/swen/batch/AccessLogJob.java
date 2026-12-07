package at.fhtw.swen.batch;

import at.fhtw.swen.batch.service.AccessLogImportService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Only triggers the import; all logic lives in {@link AccessLogImportService}.
 */
@Component
public class AccessLogJob {

    private final AccessLogImportService importService;

    public AccessLogJob(AccessLogImportService importService) {
        this.importService = importService;
    }

    @Scheduled(cron = "${batch.cron}", zone = "${batch.zone}")
    public void run() {
        importService.importAll();
    }
}
