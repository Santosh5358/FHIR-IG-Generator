package com.example.fshgen.model;

import org.hl7.fhir.r4.model.StructureDefinition;

import java.util.List;

/**
 * Holds the mutable, editable state of a single generated Implementation Guide project so that
 * a user can edit individual FSH files and have the change reflected across the preview, the
 * downloadable ZIP and the rendered HTML site.
 *
 * <p>The parsed {@link StructureDefinition} and {@link ProfileMetadata} are retained so the HTML
 * site can be re-rendered whenever the profile or example FSH is edited.</p>
 */
public class ProjectSession {

    private final StructureDefinition structureDefinition;
    private ProfileMetadata metadata;
    private final IgProject project;
    private final List<String> valueSetUrls;
    private final String profileFshPath;
    private final String exampleFshPath;

    public ProjectSession(StructureDefinition structureDefinition, ProfileMetadata metadata,
                          IgProject project, List<String> valueSetUrls,
                          String profileFshPath, String exampleFshPath) {
        this.structureDefinition = structureDefinition;
        this.metadata = metadata;
        this.project = project;
        this.valueSetUrls = valueSetUrls;
        this.profileFshPath = profileFshPath;
        this.exampleFshPath = exampleFshPath;
    }

    public StructureDefinition getStructureDefinition() {
        return structureDefinition;
    }

    public ProfileMetadata getMetadata() {
        return metadata;
    }

    public void setMetadata(ProfileMetadata metadata) {
        this.metadata = metadata;
    }

    public IgProject getProject() {
        return project;
    }

    public List<String> getValueSetUrls() {
        return valueSetUrls;
    }

    public String getProfileFshPath() {
        return profileFshPath;
    }

    public String getExampleFshPath() {
        return exampleFshPath;
    }

    /** True when editing {@code path} should trigger a re-render of the HTML site. */
    public boolean affectsSite(String path) {
        return path.equals(profileFshPath) || path.equals(exampleFshPath);
    }
}
