package at.fhtw.swen.batch.service.impl;

import at.fhtw.swen.batch.service.AccessLogParser;
import at.fhtw.swen.batch.service.dto.AccessLog;
import at.fhtw.swen.batch.service.dto.AccessLogEntry;
import at.fhtw.swen.batch.service.exception.InvalidAccessLogException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.xml.XmlMapper;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class XmlAccessLogParser implements AccessLogParser {

    private final Validator validator;
    private final XmlMapper mapper;

    public XmlAccessLogParser(Validator validator) {
        this.validator = validator;
        this.mapper = XmlMapper.builder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    @Override
    public AccessLog parse(Path file) throws IOException {
        AccessLog accessLog = readXml(file);

        if (accessLog == null) {
            throw new InvalidAccessLogException("The access log is empty");
        }

        var violations = validator.validate(accessLog);

        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));

            throw new InvalidAccessLogException(details);
        }

        Set<String> eventIds = new HashSet<>();

        for (AccessLogEntry entry : accessLog.entries()) {
            if (!eventIds.add(entry.id())) {
                throw new InvalidAccessLogException(
                        "Duplicate event ID in the file: " + entry.id());
            }
        }

        return accessLog;
    }

    private AccessLog readXml(Path file) throws IOException {
        var factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        try (var input = Files.newInputStream(file)) {
            var reader = factory.createXMLStreamReader(input);

            try {
                reader.nextTag();

                if (!new QName("accessLog").equals(reader.getName())) {
                    throw new InvalidAccessLogException(
                            "The root element must be <accessLog>");
                }

                AccessLog accessLog = mapper.readValue(reader, AccessLog.class);

                while (reader.hasNext()) {
                    reader.next();
                }

                return accessLog;
            } finally {
                reader.close();
            }
        } catch (XMLStreamException | JacksonException e) {
            throw new InvalidAccessLogException(
                    "Could not read the XML file: " + e.getMessage(), e);
        }
    }
}
