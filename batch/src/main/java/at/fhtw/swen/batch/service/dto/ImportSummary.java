package at.fhtw.swen.batch.service.dto;

/**
 * Result of one import run.
 *
 * @param filesSeen         files in the input directory matching the pattern
 * @param filesArchived     files imported cleanly and moved to the archive
 * @param filesRejected     unreadable or invalid files moved to the error directory
 * @param filesDeferred     files left in place because the database failed; retried next run
 * @param entriesImported   entries inserted into document_access
 * @param entriesSkipped    entries skipped because the document does not exist
 * @param entriesDuplicate  entries skipped because they were imported before
 */
public record ImportSummary(
        int filesSeen,
        int filesArchived,
        int filesRejected,
        int filesDeferred,
        int entriesImported,
        int entriesSkipped,
        int entriesDuplicate
) {
}
