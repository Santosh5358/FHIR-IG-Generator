package com.example.fshgen.controller;

import com.example.fshgen.service.SiteStore;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

import java.nio.charset.StandardCharsets;

/**
 * Serves rendered HTML IG sites held in memory by {@link SiteStore} so a generated site can be
 * opened directly in a browser tab.
 */
@RestController
public class SiteViewController {

    private final SiteStore siteStore;

    public SiteViewController(SiteStore siteStore) {
        this.siteStore = siteStore;
    }

    /** {@code /view/{id}} redirects to the site's home page. */
    @GetMapping("/view/{id}")
    public RedirectView root(@PathVariable String id) {
        return new RedirectView("/view/" + id + "/index.html");
    }

    /** Serves an individual file (HTML/CSS) from a stored site. */
    @GetMapping("/view/{id}/{filename:.+}")
    public ResponseEntity<byte[]> file(@PathVariable String id, @PathVariable String filename) {
        String content = siteStore.file(id, filename);
        if (content == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(mediaType(filename))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    private MediaType mediaType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".css")) {
            return MediaType.valueOf("text/css");
        }
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            return MediaType.TEXT_HTML;
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
