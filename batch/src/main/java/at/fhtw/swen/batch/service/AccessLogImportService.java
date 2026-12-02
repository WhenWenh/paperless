package at.fhtw.swen.batch.service;

import at.fhtw.swen.batch.service.dto.ImportSummary;

public interface AccessLogImportService {

    /**
     * Imports every matching file in the input directory and archives or rejects it.
     * A single bad file never stops the remaining files.
     */
    ImportSummary importAll();
}
