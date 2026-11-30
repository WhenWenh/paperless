package at.fhtw.swen.batch.service.dto;

import com.fasterxml.jackson.annotation.JsonRootName;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import tools.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import tools.jackson.dataformat.xml.annotation.JacksonXmlProperty;

import java.util.List;

@JsonRootName("accessLog")
public record AccessLog(
        @JacksonXmlProperty(isAttribute = true)
        @NotBlank
        String source,

        @JacksonXmlElementWrapper(useWrapping = false)
        @JacksonXmlProperty(localName = "entry")
        @NotEmpty
        List<@NotNull @Valid AccessLogEntry> entries
) {
}
