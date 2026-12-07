package at.fhtw.swen.batch;

import at.fhtw.swen.batch.service.AccessLogImportService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AccessLogJobTest {

    @Test
    void run_shouldDelegateToImportService() {
        AccessLogImportService service = mock(AccessLogImportService.class);

        new AccessLogJob(service).run();

        verify(service).importAll();
    }
}
