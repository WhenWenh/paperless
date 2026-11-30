package at.fhtw.swen.batch.service;

import at.fhtw.swen.batch.service.dto.AccessLog;

import java.io.IOException;
import java.nio.file.Path;

public interface AccessLogParser {

    AccessLog parse(Path file) throws IOException;
}