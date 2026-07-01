package com.example.fshgen.service;

import ca.uhn.fhir.context.FhirContext;
import com.example.fshgen.TestResources;
import com.example.fshgen.model.ProfileMetadata;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StructureDefinitionParserTest {

    private final StructureDefinitionParser parser =
            new StructureDefinitionParser(FhirContext.forR4());

    @Test
    void parsesConditionStructureDefinition() {
        StructureDefinition sd = parser.parse(TestResources.conditionXml());
        assertThat(sd.getName()).isEqualTo("UKCoreCondition");
        assertThat(sd.getType()).isEqualTo("Condition");
        assertThat(sd.getDifferential().getElement()).isNotEmpty();
    }

    @Test
    void extractsMetadata() {
        StructureDefinition sd = parser.parse(TestResources.conditionXml());
        ProfileMetadata meta = parser.toMetadata(sd);
        assertThat(meta.id()).isEqualTo("UKCore-Condition");
        assertThat(meta.url()).isEqualTo("https://fhir.hl7.org.uk/StructureDefinition/UKCore-Condition");
        assertThat(meta.fhirVersion()).isEqualTo("4.0.1");
        assertThat(meta.type()).isEqualTo("Condition");
        assertThat(meta.isExtension()).isFalse();
    }

    @Test
    void rejectsBlankXml() {
        assertThatThrownBy(() -> parser.parse("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidXml() {
        assertThatThrownBy(() -> parser.parse("<not><valid></fhir>"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
