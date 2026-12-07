package at.fhtw.swen.batch.service.impl;

import at.fhtw.swen.batch.persistence.repository.AccessLogRepository;
import at.fhtw.swen.batch.service.AccessLogParser;
import at.fhtw.swen.batch.service.LogFileStore;
import at.fhtw.swen.batch.service.dto.AccessLog;
import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import at.fhtw.swen.batch.service.dto.ImportSummary;
import at.fhtw.swen.batch.service.exception.InvalidAccessLogException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.support.TransactionOperations;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class AccessLogImportServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-02T01:00:00Z");

    @Mock private AccessLogParser parser;
    @Mock private AccessLogRepository repository;
    @Mock private LogFileStore fileStore;

    private AccessLogImportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AccessLogImportServiceImpl(parser, repository, fileStore,
                TransactionOperations.withoutTransaction(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void importAll_shouldPersistEntriesAndArchiveFile() throws IOException {
        Path file = Path.of("access-1.xml");
        UUID doc = UUID.randomUUID();
        AccessLogEntry e1 = entry("evt-1", doc);
        AccessLogEntry e2 = entry("evt-2", doc);
        when(fileStore.findInputFiles()).thenReturn(List.of(file));
        when(parser.parse(file)).thenReturn(new AccessLog("portal", List.of(e1, e2)));
        when(repository.documentExists(doc)).thenReturn(true);

        ImportSummary summary = service.importAll();

        verify(repository).insert("portal", e1, NOW);
        verify(repository).insert("portal", e2, NOW);
        verify(fileStore).archive(file);
        assertThat(summary).isEqualTo(new ImportSummary(1, 1, 0, 0, 2, 0, 0));
    }

    @Test
    void importAll_shouldSkipAndCountEntriesForUnknownDocuments() throws IOException {
        Path file = Path.of("access-1.xml");
        UUID known = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        AccessLogEntry good = entry("evt-1", known);
        AccessLogEntry orphan = entry("evt-2", unknown);
        when(fileStore.findInputFiles()).thenReturn(List.of(file));
        when(parser.parse(file)).thenReturn(new AccessLog("portal", List.of(good, orphan)));
        when(repository.documentExists(known)).thenReturn(true);
        when(repository.documentExists(unknown)).thenReturn(false);

        ImportSummary summary = service.importAll();

        verify(repository).insert("portal", good, NOW);
        verify(repository, never()).insert("portal", orphan, NOW);
        verify(fileStore).archive(file);
        assertThat(summary).isEqualTo(new ImportSummary(1, 1, 0, 0, 1, 1, 0));
    }

    @Test
    void importAll_shouldSkipAlreadyImportedEntries() throws IOException {
        Path file = Path.of("access-1.xml");
        UUID doc = UUID.randomUUID();
        AccessLogEntry seen = entry("evt-1", doc);
        when(fileStore.findInputFiles()).thenReturn(List.of(file));
        when(parser.parse(file)).thenReturn(new AccessLog("portal", List.of(seen)));
        when(repository.documentExists(doc)).thenReturn(true);
        when(repository.accessExists("portal", "evt-1")).thenReturn(true);

        ImportSummary summary = service.importAll();

        verify(repository, never()).insert(any(), any(), any());
        assertThat(summary).isEqualTo(new ImportSummary(1, 1, 0, 0, 0, 0, 1));
    }

    @Test
    void importAll_shouldRejectInvalidFileAndContinueWithTheOthers() throws IOException {
        Path bad = Path.of("access-1.xml");
        Path good = Path.of("access-2.xml");
        UUID doc = UUID.randomUUID();
        when(fileStore.findInputFiles()).thenReturn(List.of(bad, good));
        when(parser.parse(bad)).thenThrow(new InvalidAccessLogException("broken"));
        when(parser.parse(good)).thenReturn(new AccessLog("portal", List.of(entry("evt-1", doc))));
        when(repository.documentExists(doc)).thenReturn(true);

        ImportSummary summary = service.importAll();

        verify(fileStore).reject(bad);
        verify(fileStore).archive(good);
        verify(fileStore, never()).archive(bad);
        assertThat(summary).isEqualTo(new ImportSummary(2, 1, 1, 0, 1, 0, 0));
    }

    @Test
    void importAll_shouldRejectUnreadableFile() throws IOException {
        Path file = Path.of("access-1.xml");
        when(fileStore.findInputFiles()).thenReturn(List.of(file));
        when(parser.parse(file)).thenThrow(new IOException("disk"));

        ImportSummary summary = service.importAll();

        verify(fileStore).reject(file);
        assertThat(summary.filesRejected()).isEqualTo(1);
    }

    @Test
    void importAll_shouldLeaveFileInPlaceWhenDatabaseFails() throws IOException {
        Path first = Path.of("access-1.xml");
        Path second = Path.of("access-2.xml");
        UUID doc = UUID.randomUUID();
        when(fileStore.findInputFiles()).thenReturn(List.of(first, second));
        when(parser.parse(first)).thenReturn(new AccessLog("portal", List.of(entry("evt-1", doc))));
        when(parser.parse(second)).thenReturn(new AccessLog("portal", List.of(entry("evt-2", doc))));
        when(repository.documentExists(doc))
                .thenThrow(new DataAccessResourceFailureException("db down"))
                .thenReturn(true);

        ImportSummary summary = service.importAll();

        verify(fileStore, never()).archive(first);
        verify(fileStore, never()).reject(first);
        verify(fileStore).archive(second);
        assertThat(summary).isEqualTo(new ImportSummary(2, 1, 0, 1, 1, 0, 0));
    }

    @Test
    void importAll_shouldCountFileAsDeferredWhenMoveFails() throws IOException {
        Path file = Path.of("access-1.xml");
        UUID doc = UUID.randomUUID();
        when(fileStore.findInputFiles()).thenReturn(List.of(file));
        when(parser.parse(file)).thenReturn(new AccessLog("portal", List.of(entry("evt-1", doc))));
        when(repository.documentExists(doc)).thenReturn(true);
        doThrow(new IOException("read-only")).when(fileStore).archive(file);

        ImportSummary summary = service.importAll();

        assertThat(summary.filesArchived()).isZero();
        assertThat(summary.filesDeferred()).isEqualTo(1);
    }

    @Test
    void importAll_shouldReturnEmptySummaryWhenNoFilesFound() throws IOException {
        when(fileStore.findInputFiles()).thenReturn(List.of());

        assertThat(service.importAll()).isEqualTo(new ImportSummary(0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void importAll_shouldSurviveUnreadableInputDirectory() throws IOException {
        when(fileStore.findInputFiles()).thenThrow(new IOException("gone"));

        assertThat(service.importAll()).isEqualTo(new ImportSummary(0, 0, 0, 0, 0, 0, 0));
    }

    private static AccessLogEntry entry(String id, UUID documentId) {
        return new AccessLogEntry(id, OffsetDateTime.parse("2026-12-01T14:32:10Z"),
                documentId, "VIEW", null);
    }
}
