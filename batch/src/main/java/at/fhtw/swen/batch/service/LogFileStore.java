package at.fhtw.swen.batch.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * File-system side of the import: finding input files and moving them away afterwards.
 */
public interface LogFileStore {

    /** Matching regular files of the input directory, sorted by name. */
    List<Path> findInputFiles() throws IOException;

    /** Moves a successfully imported file to the archive directory. */
    Path archive(Path file) throws IOException;

    /** Moves a file that could not be processed to the error directory. */
    Path reject(Path file) throws IOException;
}
