package com.example.fshgen.service;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.parser.DataFormatException;
import com.example.fshgen.model.ProfileMetadata;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Parses FHIR R4 {@code StructureDefinition} XML documents into the HAPI FHIR model.
 */
@Service
public class StructureDefinitionParser {

    private final FhirContext fhirContext;

    public StructureDefinitionParser(FhirContext fhirContext) {
        this.fhirContext = fhirContext;
    }

    /**
     * Parses the supplied XML into a {@link StructureDefinition}.
     *
     * @param xml the StructureDefinition XML
     * @return the parsed resource
     * @throws IllegalArgumentException if the XML is blank or is not a valid StructureDefinition
     */
    public StructureDefinition parse(String xml) {
        if (!StringUtils.hasText(xml)) {
            throw new IllegalArgumentException("StructureDefinition XML must not be empty");
        }
        try {
            return fhirContext.newXmlParser().parseResource(StructureDefinition.class, xml);
        } catch (DataFormatException ex) {
            throw new IllegalArgumentException("Provided XML is not a valid FHIR R4 StructureDefinition: "
                    + ex.getMessage(), ex);
        }
    }

    /**
     * Extracts a framework-agnostic metadata view from a parsed StructureDefinition.
     */
    public ProfileMetadata toMetadata(StructureDefinition sd) {
        boolean isExtension = "Extension".equals(sd.getType());
        return new ProfileMetadata(
                sd.getIdElement().getIdPart(),
                sd.getUrl(),
                sd.getName(),
                sd.getTitle(),
                sd.getDescription(),
                sd.getVersion(),
                sd.getStatus() != null ? sd.getStatus().toCode() : null,
                sd.getPublisher(),
                sd.getFhirVersion() != null ? sd.getFhirVersion().toCode() : "4.0.1",
                sd.getKind() != null ? sd.getKind().toCode() : null,
                sd.getType(),
                sd.getBaseDefinition(),
                isExtension);
    }
}
