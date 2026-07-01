package com.example.fshgen.service;

import com.example.fshgen.model.ProfileMetadata;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Generates the IG Publisher support files that SUSHI does not create itself:
 * {@code ig.ini}, ignore-warnings list, an index page and helper run scripts.
 */
@Service
public class IgPublisherConfigGenerator {

    public String igIni(ProfileMetadata meta, String packageId) {
        return """
                [IG]
                ig = fsh-generated/resources/ImplementationGuide-%s.json
                template = hl7.fhir.template#current
                """.formatted(packageId);
    }

    public String ignoreWarnings() {
        return """
                == Suppressed Messages ==

                # This file lists validation warnings to suppress during IG publication.
                # Add one matching warning string per line.
                """;
    }

    public String indexPage(ProfileMetadata meta) {
        String title = StringUtils.hasText(meta.title()) ? meta.title() : meta.name();
        String description = StringUtils.hasText(meta.description()) ? meta.description() : "";
        return """
                ### %s

                %s

                This Implementation Guide was generated from a FHIR R4 StructureDefinition by
                the **fhir-fsh-generator**. It contains the profile, supporting extensions,
                value sets, code systems and example instances expressed in FHIR Shorthand (FSH).
                """.formatted(title, description);
    }

    public String genOnceSh() {
        return """
                #!/bin/bash
                # Build the IG once using SUSHI + the HL7 IG Publisher.
                set -e
                sushi .
                java -jar input-cache/publisher.jar -ig ig.ini
                """;
    }

    public String genOnceBat() {
        return """
                @echo off
                REM Build the IG once using SUSHI + the HL7 IG Publisher.
                sushi .
                java -jar input-cache\\publisher.jar -ig ig.ini
                """;
    }

    public String updatePublisherSh() {
        return """
                #!/bin/bash
                # Download the latest HL7 FHIR IG Publisher jar into input-cache/.
                set -e
                mkdir -p input-cache
                curl -L https://github.com/HL7/fhir-ig-publisher/releases/latest/download/publisher.jar \\
                  -o input-cache/publisher.jar
                """;
    }
}
