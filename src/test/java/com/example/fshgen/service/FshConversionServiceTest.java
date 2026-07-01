package com.example.fshgen.service;

import ca.uhn.fhir.context.FhirContext;
import com.example.fshgen.TestResources;
import com.example.fshgen.model.GeneratedFile;
import com.example.fshgen.model.IgProject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FshConversionServiceTest {

    private FshConversionService service() {
        StructureDefinitionParser parser = new StructureDefinitionParser(FhirContext.forR4());
        return new FshConversionService(
                parser,
                new FshProfileGenerator(),
                new FshExtensionGenerator(),
                new ValueSetCodeSystemGenerator(),
                new ExampleInstanceGenerator(),
                new SushiConfigGenerator(),
                new IgPublisherConfigGenerator(),
                new HtmlSiteGenerator(new SnapshotGenerator(FhirContext.forR4())),
                new FshProfileParser(),
                new FshExampleFromJsonConverter(FhirContext.forR4()));
    }

    @Test
    void producesCompleteProjectStructure() {
        IgProject project = service().convert(TestResources.conditionXml());
        List<String> paths = project.getFiles().stream().map(GeneratedFile::path).toList();

        assertThat(paths).contains(
                "input/fsh/profiles/UKCoreCondition.fsh",
                "input/fsh/extensions/ExtensionUKCoreConditionEpisode.fsh",
                "input/fsh/valuesets/UKCoreConditionCategory.fsh",
                "input/fsh/valuesets/UKCoreConditionCode.fsh",
                "input/fsh/codesystems/GeneratedExampleCodeSystem.fsh",
                "input/fsh/examples/Example-UKCoreCondition.fsh",
                "sushi-config.yaml",
                "ig.ini",
                "input/ignoreWarnings.txt",
                "input/pagecontent/index.md",
                "README.md");
    }

    @Test
    void doesNotRedefineExternalValueSets() {
        IgProject project = service().convert(TestResources.conditionXml());
        List<String> paths = project.getFiles().stream().map(GeneratedFile::path).toList();
        // condition-clinical is hosted on hl7.org, not the IG authority, so no stub is created.
        assertThat(paths).noneMatch(p -> p.contains("condition-clinical"));
    }

    @Test
    void sushiConfigContainsCanonicalAndFhirVersion() {
        IgProject project = service().convert(TestResources.conditionXml());
        String sushi = project.getFiles().stream()
                .filter(f -> f.path().equals("sushi-config.yaml"))
                .map(GeneratedFile::content)
                .findFirst().orElseThrow();
        assertThat(sushi).contains("canonical: https://fhir.hl7.org.uk");
        assertThat(sushi).contains("fhirVersion: 4.0.1");
        assertThat(sushi).contains("id: example.fsh.ukcorecondition");
    }

    @Test
    void exampleInstanceReferencesProfile() {
        IgProject project = service().convert(TestResources.conditionXml());
        String example = project.getFiles().stream()
                .filter(f -> f.path().equals("input/fsh/examples/Example-UKCoreCondition.fsh"))
                .map(GeneratedFile::content)
                .findFirst().orElseThrow();
        assertThat(example).contains("InstanceOf: UKCoreCondition");
        assertThat(example).contains("Usage: #example");
    }
}
