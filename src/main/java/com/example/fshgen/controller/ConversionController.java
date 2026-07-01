package com.example.fshgen.controller;

import com.example.fshgen.model.GeneratedFile;
import com.example.fshgen.model.IgProject;
import com.example.fshgen.service.FshConversionService;
import com.example.fshgen.service.IgProjectAssembler;
import com.example.fshgen.service.SiteStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API for converting a FHIR R4 StructureDefinition XML into an FSH Implementation Guide.
 */
@RestController
@RequestMapping("/api/convert")
public class ConversionController {

    private final FshConversionService conversionService;
    private final IgProjectAssembler assembler;
    private final SiteStore siteStore;

    public ConversionController(FshConversionService conversionService, IgProjectAssembler assembler,
                                SiteStore siteStore) {
        this.conversionService = conversionService;
        this.assembler = assembler;
        this.siteStore = siteStore;
    }

    /**
     * Converts the posted StructureDefinition XML and returns the generated IG project as a ZIP.
     */
    @PostMapping(
            path = "/download",
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE},
            produces = "application/zip")
    public ResponseEntity<byte[]> downloadFromBody(@RequestBody String xml) {
        IgProject project = conversionService.convert(xml);
        return zipResponse(project);
    }

    /**
     * Converts an uploaded StructureDefinition XML file and returns the generated IG project as a ZIP.
     */
    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = "application/zip")
    public ResponseEntity<byte[]> downloadFromUpload(@org.springframework.web.bind.annotation.RequestParam("file")
                                                     MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file must not be empty");
        }
        String xml = new String(file.getBytes(), StandardCharsets.UTF_8);
        return zipResponse(conversionService.convert(xml));
    }

    /**
     * Converts the posted XML and returns the generated files as JSON (path -> content) for preview.
     */
    @PostMapping(
            path = "/preview",
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public List<GeneratedFile> preview(@RequestBody String xml) {
        return conversionService.convert(xml).getFiles();
    }

    /**
     * Converts the posted XML, renders the HTML IG site, stores it in memory and returns the id
     * plus the URL of the site's home page so the UI can open it in a new tab.
     */
    @PostMapping(
            path = "/site",
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> site(@RequestBody String xml) {
        IgProject project = conversionService.convert(xml);
        Map<String, String> siteFiles = new LinkedHashMap<>();
        for (GeneratedFile f : project.getFiles()) {
            if (f.path().startsWith("site/")) {
                siteFiles.put(f.path().substring("site/".length()), f.content());
            }
        }
        if (siteFiles.isEmpty()) {
            throw new IllegalArgumentException("No rendered site was produced for this profile");
        }
        String id = siteStore.store(siteFiles);
        return Map.of("id", id, "url", "/view/" + id + "/index.html");
    }

    /**
     * Returns the bundled sample StructureDefinition XML so the UI can offer a one-click demo.
     */
    @GetMapping(path = "/sample", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sample() throws IOException {
        try (InputStream in = new ClassPathResource(
                "samples/StructureDefinition-UKCore-Condition.xml").getInputStream()) {
            String xml = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).body(xml);
        }
    }

    private ResponseEntity<byte[]> zipResponse(IgProject project) {
        byte[] zip = assembler.zip(project);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fsh-ig-project.zip\"")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        String message = StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "Invalid request";
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}
