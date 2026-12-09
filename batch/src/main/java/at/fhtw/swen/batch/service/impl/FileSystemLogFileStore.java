package at.fhtw.swen.batch.service.impl;

import org.springframework.beans.factory.annotation.Autowired;
import at.fhtw.swen.batch.config.BatchProperties;
import at.fhtw.swen.batch.service.LogFileStore;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.time.ZoneOffset;

@Component
public class FileSystemLogFileStore implements LogFileStore {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private final BatchProperties properties;
    private final Clock clock;

    @Autowired
    public FileSystemLogFileStore(BatchProperties properties) {
        this(properties, Clock.systemUTC());
    }

    FileSystemLogFileStore(BatchProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @PostConstruct
    void createDirectories() throws IOException {
        Files.createDirectories(properties.inputDir());
        Files.createDirectories(properties.archiveDir());
        Files.createDirectories(properties.errorDir());
    }

    @Override
    public List<Path> findInputFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        try (var entries = Files.newDirectoryStream(properties.inputDir(), properties.filenamePattern())) {
            for (Path entry : entries) {
                if (Files.isRegularFile(entry)) {
                    files.add(entry);
                }
            }
        }
        files.sort(Path::compareTo);
        return files;
    }

    @Override
    public Path archive(Path file) throws IOException {
        return moveInto(properties.archiveDir(), file);
    }

    @Override
    public Path reject(Path file) throws IOException {
        return moveInto(properties.errorDir(), file);
    }

    /**
     * Moves the file without ever overwriting an existing one. The target name is reserved
     * with CREATE_NEW first; on a clash a timestamp and then a counter are appended.
     */
    private Path moveInto(Path directory, Path file) throws IOException {
        Path target = reserve(directory, file.getFileName().toString());
        try {
            Files.move(file, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(target);
            throw e;
        }
        return target;
    }

    private Path reserve(Path directory, String name) throws IOException {
        String stamp = STAMP.format(clock.instant());
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";

        String candidate = name;
        for (int counter = 1; ; counter++) {
            Path target = directory.resolve(candidate);
            try {
                return Files.createFile(target);
            } catch (FileAlreadyExistsException e) {
                candidate = counter == 1
                        ? base + "-" + stamp + extension
                        : base + "-" + stamp + "-" + counter + extension;
            }
        }
    }
}
