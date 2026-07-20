package com.example.fshgen.controller;

import com.example.fshgen.model.GeneratedFile;
import com.example.fshgen.model.IgProject;
import com.example.fshgen.model.ProfileMetadata;
import com.example.fshgen.model.ProjectSession;
import com.example.fshgen.model.CombinedSession;
import com.example.fshgen.service.FshConversionService;
import com.example.fshgen.service.HtmlSiteGenerator;
import com.example.fshgen.service.IgProjectAssembler;
import com.example.fshgen.service.ProjectStore;
import com.example.fshgen.service.SiteStore;
import com.example.fshgen.service.CombinedStore;
import com.example.fshgen.util.FshUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API for an editable project session: create a project from a StructureDefinition, edit and
 * save individual FSH files, and have the change reflected in the preview, the rendered HTML site
 * and the downloadable ZIP.
 */
@RestController
@RequestMapping("/api/project")
public class ProjectController {

    private final FshConversionService conversionService;
    private final IgProjectAssembler assembler;
    private final ProjectStore projectStore;
    private final SiteStore siteStore;
    private final CombinedStore combinedStore;

    public ProjectController(FshConversionService conversionService, IgProjectAssembler assembler,
                             ProjectStore projectStore, SiteStore siteStore,
                             CombinedStore combinedStore) {
        this.conversionService = conversionService;
        this.assembler = assembler;
        this.projectStore = projectStore;
        this.siteStore = siteStore;
        this.combinedStore = combinedStore;
    }

    /** Creates an editable project session from the posted StructureDefinition XML. */
    @PostMapping(
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> create(@RequestBody String xml) {
        ProjectSession session = conversionService.createSession(xml);
        String id = projectStore.store(session);
        siteStore.put(id, conversionService.siteFiles(session));
        return projectResponse(id, session);
    }

    /** Returns the current files of a project session. */
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> get(@PathVariable String id) {
        return projectResponse(id, requireSession(id));
    }

    /**
     * Lists every profile definition built in this running session (newest first) so the
     * workspace's FSH List page can show previously generated profiles and link to their
     * rendered detail pages.
     */
    @GetMapping(path = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> profiles = new java.util.ArrayList<>();
        for (Map.Entry<String, ProjectSession> entry : projectStore.snapshot()) {
            String id = entry.getKey();
            ProfileMetadata meta = entry.getValue().getMetadata();
            String displayName = StringUtils.hasText(meta.name()) ? meta.name() : meta.id();
            String slug = FshUtils.toName(displayName);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", id);
            row.put("name", displayName);
            row.put("title", meta.title());
            row.put("type", meta.type());
            row.put("version", meta.version());
            row.put("status", meta.status());
            row.put("url", meta.url());
            row.put("extension", meta.isExtension());
            row.put("siteUrl", "/view/" + id + "/index.html");
            row.put("detailUrl", "/view/" + id + "/profile-" + slug + ".html");
            profiles.add(row);
        }
        java.util.Collections.reverse(profiles);
        return profiles;
    }

    /**
     * Builds a single combined Implementation Guide from several StructureDefinition XML documents
     * (posted as a JSON array of XML strings). The guide is stored as an editable session so each
     * profile's FSH can be edited individually; the response includes the per-profile FSH files.
     */
    @PostMapping(path = "/combined",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> combined(@RequestBody List<String> structureDefinitionXmls) {
        if (structureDefinitionXmls == null || structureDefinitionXmls.isEmpty()) {
            throw new IllegalArgumentException("Provide at least one StructureDefinition.");
        }
        CombinedSession combined = conversionService.createCombinedSession(structureDefinitionXmls);
        HtmlSiteGenerator.MultiSite site = conversionService.renderCombinedSite(combined);
        String id = siteStore.store(site.files());
        combinedStore.put(id, combined);
        return combinedResponse(id, combined, site);
    }

    /**
     * Saves an edited FSH file that belongs to one profile of a combined guide, then re-renders the
     * whole combined site so the change is reflected in the shared preview.
     */
    @PutMapping(path = "/combined/{id}/file",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> saveCombinedFile(@PathVariable String id,
                                                @RequestBody CombinedFileEdit edit) {
        CombinedSession combined = combinedStore.get(id);
        if (combined == null) {
            throw new IllegalArgumentException("Combined guide not found or expired: " + id);
        }
        if (edit == null || edit.profileIndex() == null || !StringUtils.hasText(edit.path())) {
            throw new IllegalArgumentException("A profileIndex and file path are required");
        }
        List<ProjectSession> members = combined.getMembers();
        int idx = edit.profileIndex();
        if (idx < 0 || idx >= members.size()) {
            throw new IllegalArgumentException("Invalid profileIndex: " + idx);
        }
        boolean updated = conversionService.applyFileEdit(members.get(idx), edit.path(),
                edit.content() == null ? "" : edit.content());
        if (!updated) {
            throw new IllegalArgumentException("Unknown file: " + edit.path());
        }
        HtmlSiteGenerator.MultiSite site = conversionService.renderCombinedSite(combined);
        siteStore.put(id, site.files());
        Map<String, Object> response = combinedResponse(id, combined, site);
        response.put("savedPath", edit.path());
        response.put("siteUpdated", true);
        return response;
    }

    private Map<String, Object> combinedResponse(String id, CombinedSession combined,
                                                 HtmlSiteGenerator.MultiSite site) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", id);
        response.put("siteUrl", "/view/" + id + "/index.html");
        response.put("count", combined.getMembers().size());
        response.put("profiles", site.profiles());
        response.put("files", combinedFiles(combined));
        return response;
    }

    /** Editable FSH files of a combined guide, grouped under a per-profile display folder. */
    private List<Map<String, Object>> combinedFiles(CombinedSession combined) {
        List<Map<String, Object>> files = new java.util.ArrayList<>();
        List<ProjectSession> members = combined.getMembers();
        for (int i = 0; i < members.size(); i++) {
            ProjectSession m = members.get(i);
            ProfileMetadata meta = m.getMetadata();
            String name = StringUtils.hasText(meta.name()) ? meta.name() : meta.id();
            String folder = (i + 1) + ". " + name;
            addCombinedFile(files, i, folder, m, m.getProfileFshPath());
            addCombinedFile(files, i, folder, m, m.getExampleFshPath());
        }
        return files;
    }

    private void addCombinedFile(List<Map<String, Object>> files, int profileIndex, String folder,
                                 ProjectSession member, String realPath) {
        String leaf = realPath.substring(realPath.lastIndexOf('/') + 1);
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("path", folder + "/" + leaf);
        file.put("realPath", realPath);
        file.put("profileIndex", profileIndex);
        file.put("content", member.getProject().content(realPath));
        files.add(file);
    }

    /**
     * Saves an edited file. When the edited file is the profile or example FSH the site is
     * re-rendered so the change is reflected everywhere (preview, site and download).
     */
    @PutMapping(path = "/{id}/file",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> saveFile(@PathVariable String id, @RequestBody FileEdit edit) {
        ProjectSession session = requireSession(id);
        if (edit == null || !StringUtils.hasText(edit.path())) {
            throw new IllegalArgumentException("A file path is required");
        }
        boolean updated = conversionService.applyFileEdit(session, edit.path(),
                edit.content() == null ? "" : edit.content());
        if (!updated) {
            throw new IllegalArgumentException("Unknown file: " + edit.path());
        }
        siteStore.put(id, conversionService.siteFiles(session));
        Map<String, Object> response = projectResponse(id, session);
        response.put("savedPath", edit.path());
        response.put("siteUpdated", session.affectsSite(edit.path()));
        return response;
    }

    /**
     * Regenerates the project's example FSH from a posted FHIR example resource (JSON). The example
     * file, rendered site and download are all updated to reflect it.
     */
    @PutMapping(path = "/{id}/example-json",
            consumes = {MediaType.APPLICATION_JSON_VALUE, MediaType.TEXT_PLAIN_VALUE},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> saveExampleJson(@PathVariable String id, @RequestBody String json) {
        ProjectSession session = requireSession(id);
        String fsh = conversionService.applyExampleJson(session, json);
        siteStore.put(id, conversionService.siteFiles(session));
        Map<String, Object> response = projectResponse(id, session);
        response.put("savedPath", session.getExampleFshPath());
        response.put("exampleFsh", fsh);
        response.put("siteUpdated", true);
        return response;
    }

    /** Returns the (possibly edited) project session as a downloadable ZIP. */
    @GetMapping(path = "/{id}/download", produces = "application/zip")
    public ResponseEntity<byte[]> download(@PathVariable String id) {
        ProjectSession session = requireSession(id);
        byte[] zip = assembler.zip(session.getProject());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fsh-ig-project.zip\"")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }

    private ProjectSession requireSession(String id) {
        ProjectSession session = projectStore.get(id);
        if (session == null) {
            throw new IllegalArgumentException("Project session not found or expired: " + id);
        }
        return session;
    }

    private Map<String, Object> projectResponse(String id, ProjectSession session) {
        IgProject project = session.getProject();
        List<GeneratedFile> files = project.getFiles().stream()
                .filter(f -> !f.path().startsWith("site/"))
                .toList();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", id);
        response.put("siteUrl", "/view/" + id + "/index.html");
        response.put("editablePaths", List.of(session.getProfileFshPath(), session.getExampleFshPath()));
        response.put("files", files);
        return response;
    }

    /** Body for a single file edit. */
    public record FileEdit(String path, String content) {
    }

    /** Body for editing one profile's FSH file inside a combined guide. */
    public record CombinedFileEdit(Integer profileIndex, String path, String content) {
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        String message = StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "Invalid request";
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}
