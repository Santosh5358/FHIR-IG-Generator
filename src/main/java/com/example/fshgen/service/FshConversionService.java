package com.example.fshgen.service;

import com.example.fshgen.model.IgProject;
import com.example.fshgen.model.ProfileMetadata;
import com.example.fshgen.model.ProjectSession;
import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.r4.model.CanonicalType;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Orchestrates the full conversion of a StructureDefinition XML into a complete FSH
 * Implementation Guide project ({@link IgProject}).
 */
@Service
public class FshConversionService {

    private final StructureDefinitionParser parser;
    private final FshProfileGenerator profileGenerator;
    private final FshExtensionGenerator extensionGenerator;
    private final ValueSetCodeSystemGenerator valueSetGenerator;
    private final ExampleInstanceGenerator exampleGenerator;
    private final SushiConfigGenerator sushiConfigGenerator;
    private final IgPublisherConfigGenerator igPublisherConfigGenerator;
    private final HtmlSiteGenerator htmlSiteGenerator;
    private final FshProfileParser fshProfileParser;
    private final FshExampleFromJsonConverter exampleFromJsonConverter;

    public FshConversionService(StructureDefinitionParser parser,
                                FshProfileGenerator profileGenerator,
                                FshExtensionGenerator extensionGenerator,
                                ValueSetCodeSystemGenerator valueSetGenerator,
                                ExampleInstanceGenerator exampleGenerator,
                                SushiConfigGenerator sushiConfigGenerator,
                                IgPublisherConfigGenerator igPublisherConfigGenerator,
                                HtmlSiteGenerator htmlSiteGenerator,
                                FshProfileParser fshProfileParser,
                                FshExampleFromJsonConverter exampleFromJsonConverter) {
        this.parser = parser;
        this.profileGenerator = profileGenerator;
        this.extensionGenerator = extensionGenerator;
        this.valueSetGenerator = valueSetGenerator;
        this.exampleGenerator = exampleGenerator;
        this.sushiConfigGenerator = sushiConfigGenerator;
        this.igPublisherConfigGenerator = igPublisherConfigGenerator;
        this.htmlSiteGenerator = htmlSiteGenerator;
        this.fshProfileParser = fshProfileParser;
        this.exampleFromJsonConverter = exampleFromJsonConverter;
    }

    public IgProject convert(String structureDefinitionXml) {
        return createSession(structureDefinitionXml).getProject();
    }

    /**
     * Performs the full conversion and returns an editable {@link ProjectSession}, retaining the
     * parsed StructureDefinition and metadata so the HTML site can be re-rendered after FSH edits.
     */
    public ProjectSession createSession(String structureDefinitionXml) {
        StructureDefinition sd = parser.parse(structureDefinitionXml);
        ProfileMetadata meta = parser.toMetadata(sd);
        IgProject project = new IgProject();

        String baseName = StringUtils.hasText(sd.getName())
                ? FshUtils.toName(sd.getName())
                : FshUtils.toName(sd.getIdElement().getIdPart());

        String profileFsh;
        String profileFshPath;
        if (meta.isExtension()) {
            profileFsh = extensionGenerator.generateFromDefinition(sd);
            profileFshPath = "input/fsh/extensions/" + baseName + ".fsh";
        } else {
            profileFsh = profileGenerator.generate(sd).fsh();
            profileFshPath = "input/fsh/profiles/" + baseName + ".fsh";
        }
        project.addFile(profileFshPath, profileFsh);

        generateReferencedExtensions(sd, meta, project);
        generateValueSetsAndCodeSystems(sd, meta, project);

        String exampleFshPath = "input/fsh/examples/Example-" + baseName + ".fsh";
        String exampleFsh = exampleGenerator.generate(sd);
        project.addFile(exampleFshPath, exampleFsh);

        // Browsable, self-contained HTML IG site (rendered preview).
        List<String> valueSetUrls = new ArrayList<>();
        for (ElementDefinition e : sd.getDifferential().getElement()) {
            if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
                valueSetUrls.add(e.getBinding().getValueSet());
            }
        }

        // Configuration & IG Publisher support files.
        String packageId = sushiConfigGenerator.packageId(meta);
        project.addFile("sushi-config.yaml", sushiConfigGenerator.generate(meta));
        project.addFile("ig.ini", igPublisherConfigGenerator.igIni(meta, packageId));
        project.addFile("input/ignoreWarnings.txt", igPublisherConfigGenerator.ignoreWarnings());
        project.addFile("input/pagecontent/index.md", igPublisherConfigGenerator.indexPage(meta));
        project.addFile("_genonce.sh", igPublisherConfigGenerator.genOnceSh());
        project.addFile("_genonce.bat", igPublisherConfigGenerator.genOnceBat());
        project.addFile("_updatePublisher.sh", igPublisherConfigGenerator.updatePublisherSh());

        // Keep the original source for traceability.
        project.addFile("input/source/" + baseName + "-StructureDefinition.xml", structureDefinitionXml);
        project.addFile("README.md", readme(meta));

        ProjectSession session = new ProjectSession(sd, meta, project, valueSetUrls,
                profileFshPath, exampleFshPath);
        renderSite(session);
        return session;
    }

    /**
     * Applies an edit to a single file in the session. When the edited file is the profile or
     * example FSH, the HTML site is re-rendered so the change is reflected on the site too.
     *
     * @return {@code true} if the file existed and was updated, {@code false} otherwise.
     */
    public boolean applyFileEdit(ProjectSession session, String path, String content) {
        if (session.getProject().content(path) == null) {
            return false;
        }
        session.getProject().addFile(path, content);
        if (session.affectsSite(path)) {
            // When the profile/extension FSH itself changed, fold the edits back into the parsed
            // StructureDefinition and metadata so the rendered site (tables, title, bindings, ...)
            // reflects them — not just the embedded FSH source text.
            if (path.equals(session.getProfileFshPath())) {
                fshProfileParser.apply(content, session.getStructureDefinition());
                session.setMetadata(parser.toMetadata(session.getStructureDefinition()));
            }
            renderSite(session);
        }
        return true;
    }

    /**
     * Regenerates the project's example FSH from a supplied FHIR example resource (JSON) and
     * applies it as an edit, so the example file, rendered site and download all reflect it.
     *
     * @return the generated example FSH.
     */
    public String applyExampleJson(ProjectSession session, String json) {
        String fsh = exampleFromJsonConverter.convert(json, session.getStructureDefinition());
        applyFileEdit(session, session.getExampleFshPath(), fsh);
        return fsh;
    }

    /** Returns the rendered site files (relative paths, without the {@code site/} prefix). */
    public Map<String, String> siteFiles(ProjectSession session) {
        Map<String, String> site = new LinkedHashMap<>();
        for (var file : session.getProject().getFiles()) {
            if (file.path().startsWith("site/")) {
                site.put(file.path().substring("site/".length()), file.content());
            }
        }
        return site;
    }

    /** (Re)renders the HTML site from the session's current profile/example FSH into the project. */
    private void renderSite(ProjectSession session) {
        String profileFsh = session.getProject().content(session.getProfileFshPath());
        String exampleFsh = session.getProject().content(session.getExampleFshPath());
        Map<String, String> site = htmlSiteGenerator.generate(session.getStructureDefinition(),
                session.getMetadata(), profileFsh, exampleFsh, session.getValueSetUrls());
        site.forEach((path, content) -> session.getProject().addFile("site/" + path, content));
    }

    private void generateReferencedExtensions(StructureDefinition sd, ProfileMetadata meta, IgProject project) {
        Set<String> extensionUrls = new LinkedHashSet<>();
        for (ElementDefinition e : sd.getDifferential().getElement()) {
            String path = e.getPath();
            if (path == null
                    || !(path.endsWith(".extension") || path.endsWith(".modifierExtension"))
                    || !StringUtils.hasText(e.getSliceName())) {
                continue;
            }
            for (ElementDefinition.TypeRefComponent t : e.getType()) {
                if (!"Extension".equals(t.getCode())) {
                    continue;
                }
                for (CanonicalType profile : t.getProfile()) {
                    if (StringUtils.hasText(profile.getValue())) {
                        extensionUrls.add(profile.getValue());
                    }
                }
            }
        }

        for (String url : extensionUrls) {
            // Only redefine extensions owned by this IG; leave truly external ones referenced.
            if (!FshUtils.sameAuthority(url, meta.url())) {
                continue;
            }
            String id = extensionGenerator.idFromUrl(url);
            String filePath = "input/fsh/extensions/" + FshUtils.toName(id) + ".fsh";
            if (!project.contains(filePath)) {
                project.addFile(filePath, extensionGenerator.generateStub(url, sd.getType()));
            }
        }
    }

    private void generateValueSetsAndCodeSystems(StructureDefinition sd, ProfileMetadata meta, IgProject project) {
        Set<String> valueSetUrls = new LinkedHashSet<>();
        for (ElementDefinition e : sd.getDifferential().getElement()) {
            if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
                valueSetUrls.add(e.getBinding().getValueSet());
            }
        }

        boolean anyOwned = false;
        for (String url : valueSetUrls) {
            if (!FshUtils.sameAuthority(url, meta.url())) {
                continue;
            }
            anyOwned = true;
            String id = valueSetGenerator.idFromUrl(url);
            String filePath = "input/fsh/valuesets/" + FshUtils.toName(id) + ".fsh";
            if (!project.contains(filePath)) {
                project.addFile(filePath, valueSetGenerator.generateValueSet(url));
            }
        }

        if (anyOwned) {
            project.addFile("input/fsh/codesystems/"
                            + ValueSetCodeSystemGenerator.EXAMPLE_CODE_SYSTEM_NAME + ".fsh",
                    valueSetGenerator.generateCodeSystem());
        }
    }

    private String readme(ProfileMetadata meta) {
        return """
                # %s

                Generated FHIR Shorthand (FSH) Implementation Guide.

                ## Build

                1. Install [SUSHI](https://fshschool.org/docs/sushi/installation/): `npm install -g fsh-sushi`
                2. Run `sushi .` to compile the FSH into FHIR JSON under `fsh-generated/`.
                3. Run `./_updatePublisher.sh` then `./_genonce.sh` (or the `.bat` variants on Windows)
                   to produce the full IG site.

                ## Structure

                - `sushi-config.yaml` — SUSHI / IG configuration
                - `ig.ini` — IG Publisher entry point
                - `input/fsh/profiles/` — profiles
                - `input/fsh/extensions/` — extensions
                - `input/fsh/valuesets/` — value sets
                - `input/fsh/codesystems/` — code systems
                - `input/fsh/examples/` — example instances
                - `input/source/` — original StructureDefinition XML
                """.formatted(StringUtils.hasText(meta.title()) ? meta.title() : meta.name());
    }
}
