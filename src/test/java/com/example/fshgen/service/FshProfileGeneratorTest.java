package com.example.fshgen.service;

import ca.uhn.fhir.context.FhirContext;
import com.example.fshgen.TestResources;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FshProfileGeneratorTest {

    private final StructureDefinitionParser parser =
            new StructureDefinitionParser(FhirContext.forR4());
    private final FshProfileGenerator generator = new FshProfileGenerator();

    private String fsh() {
        StructureDefinition sd = parser.parse(TestResources.conditionXml());
        return generator.generate(sd).fsh();
    }

    @Test
    void emitsProfileHeader() {
        String fsh = fsh();
        assertThat(fsh).contains("Profile: UKCoreCondition");
        assertThat(fsh).contains("Parent: Condition");
        assertThat(fsh).contains("Id: UKCore-Condition");
        assertThat(fsh).contains("Title: \"UK Core Condition\"");
    }

    @Test
    void emitsExtensionContainsBlock() {
        String fsh = fsh();
        assertThat(fsh).contains("* extension contains");
        assertThat(fsh).contains(
                "https://fhir.hl7.org.uk/StructureDefinition/Extension-UKCore-ConditionEpisode named conditionEpisode");
    }

    @Test
    void preservesCardinalityAndMustSupport() {
        String fsh = fsh();
        assertThat(fsh).contains("* identifier MS");
        assertThat(fsh).contains("* identifier.system 1..");
        assertThat(fsh).contains("* code 1..");
    }

    @Test
    void preservesBindingsWithStrength() {
        String fsh = fsh();
        assertThat(fsh).contains(
                "* clinicalStatus from http://hl7.org/fhir/ValueSet/condition-clinical (required)");
        assertThat(fsh).contains(
                "* category from https://fhir.hl7.org.uk/ValueSet/UKCore-ConditionCategory (extensible)");
        assertThat(fsh).contains(
                "* code from https://fhir.hl7.org.uk/ValueSet/UKCore-ConditionCode (preferred)");
    }

    @Test
    void preservesReferenceTargetNarrowing() {
        assertThat(fsh()).contains("* subject only Reference(UKCore-Patient)");
    }

    @Test
    void preservesFixedValue() {
        assertThat(fsh()).contains("* identifier.use = #official");
    }

    @Test
    void preservesSlicingDiscriminator() {
        String fsh = fsh();
        assertThat(fsh).contains("* identifier ^slicing.discriminator[0].type = #value");
        assertThat(fsh).contains("* identifier ^slicing.discriminator[0].path = \"system\"");
        assertThat(fsh).contains("* identifier ^slicing.rules = #open");
    }

    @Test
    void preservesInvariants() {
        String fsh = fsh();
        assertThat(fsh).contains("* clinicalStatus obeys con-3");
        assertThat(fsh).contains("Invariant: con-3");
        assertThat(fsh).contains("Severity: #warning");
        assertThat(fsh).contains("Expression: \"clinicalStatus.exists()");
    }
}
