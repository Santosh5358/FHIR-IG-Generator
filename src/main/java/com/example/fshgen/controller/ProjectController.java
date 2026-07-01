package com.example.fshgen.controller;

import com.example.fshgen.model.GeneratedFile;
import com.example.fshgen.model.IgProject;
import com.example.fshgen.model.ProjectSession;
import com.example.fshgen.service.FshConversionService;
import com.example.fshgen.service.IgProjectAssembler;
import com.example.fshgen.service.ProjectStore;
import com.example.fshgen.service.SiteStore;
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

    public ProjectController(FshConversionService conversionService, IgProjectAssembler assembler,
                             ProjectStore projectStore, SiteStore siteStore) {
        this.conversionService = conversionService;
        this.assembler = assembler;
        this.projectStore = projectStore;
        this.siteStore = siteStore;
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

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        String message = StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "Invalid request";
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}
