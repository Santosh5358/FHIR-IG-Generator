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
                if (!siteStore.exists(id)) {
                        return new RedirectView("/");
                }
        return new RedirectView("/view/" + id + "/index.html");
    }

    /** Serves an individual file (HTML/CSS) from a stored site. */
    @GetMapping("/view/{id}/{filename:.+}")
    public ResponseEntity<byte[]> file(@PathVariable String id, @PathVariable String filename) {
        String content = siteStore.file(id, filename);
        if (content == null) {
                        String lower = filename.toLowerCase();
                        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
                                return ResponseEntity.status(410)
                                                .contentType(MediaType.TEXT_HTML)
                                                .body(expiredPage(id).getBytes(StandardCharsets.UTF_8));
                        }
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(mediaType(filename))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

        private String expiredPage(String id) {
                return """
                                <!DOCTYPE html>
                                <html lang="en">
                                <head>
                                <meta charset="utf-8"/>
                                <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                                <title>IG View Expired</title>
                                <style>
                                body{margin:0;background:#ececec;color:#222;font-family:Arial,Helvetica,sans-serif;line-height:1.45;}
                                .wrap{max-width:760px;margin:48px auto;padding:0 16px;}
                                .card{background:#fff;border:1px solid #b8b8b8;padding:18px 20px;}
                                h1{margin:0 0 10px;font-size:28px;font-weight:500;color:#1f4a8f;}
                                p{margin:8px 0;font-size:14px;}
                                .note{margin-top:14px;padding:10px 12px;border:1px solid #d9c177;background:#f3b347;color:#302200;}
                                a{color:#2b5fa8;text-decoration:none;font-weight:700;}
                                a:hover{text-decoration:underline;}
                                code{background:#f2f2f2;border:1px solid #d1d1d1;padding:1px 4px;font-family:Consolas,Menlo,monospace;font-size:13px;}
                                </style>
                                </head>
                                <body>
                                    <div class="wrap">
                                        <div class="card">
                                            <h1>IG View Session Expired</h1>
                                            <p>This generated Implementation Guide view is no longer available.</p>
                                            <p>Session id: <code>%s</code></p>
                                            <div class="note">
                                                <strong>What to do next:</strong>
                                                <p>Return to the generator, create the IG again, and open <strong>View IG Site</strong> from the new session.</p>
                                            </div>
                                            <p><a href="/">Back to generator</a></p>
                                        </div>
                                    </div>
                                </body>
                                </html>
                                """.formatted(id);
        }

    private MediaType mediaType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".css")) {
            return MediaType.valueOf("text/css");
        }
        if (lower.endsWith(".svg")) {
            return MediaType.valueOf("image/svg+xml");
        }
        if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            return MediaType.TEXT_HTML;
        }
        if (lower.endsWith(".json")) {
            return MediaType.APPLICATION_JSON;
        }
        if (lower.endsWith(".xml")) {
            return MediaType.APPLICATION_XML;
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
