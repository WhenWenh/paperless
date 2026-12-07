package at.fhtw.swen.batch.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.dataformat.xml.annotation.JacksonXmlProperty;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AccessLogEntry(
        @JacksonXmlProperty(isAttribute = true)
        @NotBlank
        String id,

        @JacksonXmlProperty(isAttribute = true)
        @NotNull
        OffsetDateTime timestamp,

        @JacksonXmlProperty(isAttribute = true)
        @NotNull
        UUID documentId,

        @JacksonXmlProperty(isAttribute = true)
        @NotNull
        @Pattern(regexp = "VIEW|DOWNLOAD", message = "has to be VIEW or DOWNLOAD")
        String action,

        @JacksonXmlProperty(isAttribute = true)
        @Size(max = 255)
        String accessedBy
) {
}
