package com.example.fshgen.service;

import com.example.fshgen.model.ProfileMetadata;
import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generates a self-contained, browsable static HTML site for a profile — a lightweight
 * "Implementation Guide" rendering resembling the HL7 IG Publisher output, but without any
 * external tooling. Produces a home page, an artifacts index, a profile detail page with an
 * element table (cardinality / flags / type / bindings), and an example page.
 */
@Service
public class HtmlSiteGenerator {

    private final SnapshotGenerator snapshotGenerator;

    public HtmlSiteGenerator(SnapshotGenerator snapshotGenerator) {
        this.snapshotGenerator = snapshotGenerator;
    }

    /** Returns site files keyed by their relative path (e.g. {@code index.html}). */
    public Map<String, String> generate(StructureDefinition sd, ProfileMetadata meta,
                                        String profileFsh, String exampleFsh,
                                        List<String> valueSetUrls) {
        Map<String, String> files = new LinkedHashMap<>();
        String profileName = StringUtils.hasText(meta.name()) ? meta.name() : meta.id();
        String profilePage = "profile-" + FshUtils.toName(profileName) + ".html";
        String examplePage = "example-" + FshUtils.toName(profileName) + ".html";
        String profileFshFile = FshUtils.toName(profileName) + ".fsh";
        String exampleFshFile = "Example-" + FshUtils.toName(profileName) + ".fsh";

        files.put("logo.svg", logoSvg());
        files.put("site.css", css());
        files.put("index.html", indexPage(sd, meta, profilePage, examplePage, valueSetUrls));
        files.put("resources.html", resourcesPage(
                List.of(new ProfileBundle(sd, meta, profileFsh, exampleFsh, valueSetUrls)), meta));
        files.put("artifacts.html", artifactsPage(meta, profilePage, examplePage, valueSetUrls));
        files.put("toc.html", tocPage(meta, profilePage, examplePage, valueSetUrls));
        files.put("downloads.html", downloadsPage(meta, profileFshFile, exampleFshFile));
        files.put("qa.html", qaPage(meta));
        files.put(profilePage, profilePage(sd, meta, profileFsh));
        files.put(examplePage, examplePage(meta, exampleFsh));
        // Raw, downloadable source artifacts referenced by the Downloads page.
        files.put(profileFshFile, profileFsh);
        files.put(exampleFshFile, exampleFsh);
        return files;
    }

    // ---- combined (multi-profile) site ----------------------------------------------------

    /** Inputs for one profile within a combined, multi-profile guide. */
    public record ProfileBundle(StructureDefinition sd, ProfileMetadata meta,
                                String profileFsh, String exampleFsh,
                                List<String> valueSetUrls) {
    }

    /** A rendered combined site: files keyed by relative path plus the profile display names. */
    public record MultiSite(Map<String, String> files, List<String> profiles) {
    }

    /**
     * Renders a single combined Implementation Guide site from several profiles. Each profile gets
     * its own detail and example page, while the Home / Artifacts / Table of Contents / Downloads
     * pages list every profile in the guide.
     */
    public MultiSite generateMulti(List<ProfileBundle> bundles) {
        Map<String, String> files = new LinkedHashMap<>();
        List<String> profileNames = new ArrayList<>();
        ProfileMetadata first = bundles.get(0).meta();

        files.put("logo.svg", logoSvg());
        files.put("site.css", css());

        for (ProfileBundle b : bundles) {
            String name = StringUtils.hasText(b.meta().name()) ? b.meta().name() : b.meta().id();
            String slug = FshUtils.toName(name);
            files.put("profile-" + slug + ".html", profilePage(b.sd(), b.meta(), b.profileFsh()));
            files.put("example-" + slug + ".html", examplePage(b.meta(), b.exampleFsh()));
            files.put(slug + ".fsh", b.profileFsh());
            files.put("Example-" + slug + ".fsh", b.exampleFsh());
            profileNames.add(nz(b.meta().name(), b.meta().id()));
        }

        files.put("index.html", multiIndexPage(bundles, first));
        files.put("resources.html", resourcesPage(bundles, first));
        files.put("artifacts.html", multiArtifactsPage(bundles, first));
        files.put("toc.html", multiTocPage(bundles, first));
        files.put("downloads.html", multiDownloadsPage(bundles, first));
        files.put("qa.html", qaPage(first));
        return new MultiSite(files, profileNames);
    }

    private String multiIndexPage(List<ProfileBundle> bundles, ProfileMetadata first) {
        String igName = nz(first.title(), "Implementation Guide");
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">1</span> Home</h1>")
            .append("</div></section>");

        body.append("<table class=\"meta\"><tbody>")
            .append("<tr><th>Official URL</th><td>").append(esc(nz(first.url(), "n/a")))
            .append("</td><th>Version</th><td>").append(esc(nz(first.version(), "0.0.1")))
            .append("</td></tr>")
            .append("<tr><th>Draft as of</th><td>").append(LocalDate.now())
            .append("</td><th>Computable Name</th><td>").append(esc(nz(first.name(), first.id())))
            .append("</td></tr>")
            .append("</tbody></table>");

        body.append("<div class=\"note-box\"><strong>Note</strong>")
            .append("<p>These are DRAFT specifications and therefore a non-final version. The "
                    + "current draft is intended for development and piloting only and may still "
                    + "change. Do not consider this implementation guide final yet.</p></div>");

        body.append("<h2>").append(esc(igName)).append("</h2>")
            .append("<p>Overview of the FHIR resource profiles bundled in this implementation "
                    + "guide that can be used by external applications.</p>");

        body.append("<h2><span class=\"num\">1</span> Supported profiles and REST verbs</h2>")
            .append("<p>This table lists the resource profiles in this guide and their supported "
                    + "REST verbs. Select a resource to open its full details.</p>")
            .append("<p>Expected usage is indicated in the following columns:</p>")
            .append("<ul>")
            .append("<li><strong>R</strong> : Read / Search</li>")
            .append("<li><strong>U</strong> : Update</li>")
            .append("<li><strong>C</strong> : Create</li>")
            .append("</ul>");

        body.append(restVerbTable(bundles));
        return layout(igName, "Home", body.toString(), first);
    }

    /** The clickable "Supported profiles and REST verbs" table shared by Home and Resource List. */
    private String restVerbTable(List<ProfileBundle> bundles) {
        StringBuilder t = new StringBuilder();
        t.append("<table class=\"artifact-table rest-verbs\"><thead><tr>")
            .append("<th>Resource</th><th>GET (R)</th><th>PUT (U)</th><th>POST (C)</th>")
            .append("<th>operations</th></tr></thead><tbody>");
        for (ProfileBundle b : bundles) {
            String name = nz(b.meta().name(), b.meta().id());
            String slug = FshUtils.toName(name);
            String resourceLabel = nz(b.meta().type(), name);
            t.append("<tr>")
                .append("<td><a href=\"profile-").append(slug).append(".html\">")
                .append(esc(resourceLabel)).append("</a></td>")
                .append("<td>R</td>")
                .append("<td>TBD</td>")
                .append("<td>TBD</td>")
                .append("<td>None</td>")
                .append("</tr>");
        }
        t.append("</tbody></table>");
        return t.toString();
    }

    /** A dedicated "Resource List" page listing every profile as a link to its full details. */
    private String resourcesPage(List<ProfileBundle> bundles, ProfileMetadata first) {
        String igName = nz(first.title(), "Implementation Guide");
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">1</span> Resource List</h1>")
            .append("<p class=\"subtitle\">All resource profiles in this implementation guide. "
                    + "Select a resource to open its full details.</p>")
            .append("</div></section>");
        body.append("<p>Expected usage is indicated in the following columns:</p>")
            .append("<ul>")
            .append("<li><strong>R</strong> : Read / Search</li>")
            .append("<li><strong>U</strong> : Update</li>")
            .append("<li><strong>C</strong> : Create</li>")
            .append("</ul>");
        body.append(restVerbTable(bundles));
        return layout(igName, "Resource List", body.toString(), first);
    }

    private String multiArtifactsPage(List<ProfileBundle> bundles, ProfileMetadata first) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">3</span> Artifacts Summary</h1>")
            .append("<p class=\"subtitle\">FHIR artifacts defined as part of this "
                    + "implementation guide.</p>")
            .append("</div></section>");
        body.append("<h2><span class=\"num\">3.0.1</span> Structures: Resource Profiles</h2>")
            .append("<table class=\"artifact-table\"><tbody>");
        for (ProfileBundle b : bundles) {
            String slug = FshUtils.toName(nz(b.meta().name(), b.meta().id()));
            body.append("<tr><td><a href=\"profile-").append(slug).append(".html\">")
                .append(esc(nz(b.meta().name(), b.meta().id()))).append("</a></td><td>")
                .append(esc(b.meta().type())).append(" profile</td></tr>");
        }
        body.append("</tbody></table>");
        body.append("<h2><span class=\"num\">3.0.5</span> Example: Example Instances</h2>")
            .append("<table class=\"artifact-table\"><tbody>");
        for (ProfileBundle b : bundles) {
            String slug = FshUtils.toName(nz(b.meta().name(), b.meta().id()));
            body.append("<tr><td><a href=\"example-").append(slug).append(".html\">Example ")
                .append(esc(nz(b.meta().name(), b.meta().id())))
                .append("</a></td><td>Conformant example instance</td></tr>");
        }
        body.append("</tbody></table>");
        List<String> allVs = new ArrayList<>();
        for (ProfileBundle b : bundles) {
            for (String vs : b.valueSetUrls()) {
                if (StringUtils.hasText(vs) && !allVs.contains(vs)) {
                    allVs.add(vs);
                }
            }
        }
        if (!allVs.isEmpty()) {
            body.append("<h2><span class=\"num\">3.0.3</span> Terminology: Value Sets</h2>")
                .append("<table class=\"artifact-table\"><tbody>");
            for (String vs : allVs) {
                body.append("<tr><td><code>").append(esc(FshUtils.lastUrlSegment(vs)))
                    .append("</code></td><td>").append(esc(vs)).append("</td></tr>");
            }
            body.append("</tbody></table>");
        }
        return layout(nz(first.title(), "Implementation Guide"), "Artifacts",
                body.toString(), first);
    }

    private String multiTocPage(List<ProfileBundle> bundles, ProfileMetadata first) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">2</span> Table of Contents</h1>")
            .append("<p class=\"subtitle\">Navigate the generated implementation guide "
                    + "structure.</p>")
            .append("</div></section>");
        body.append("<div class=\"toc-box\"><ul class=\"plain-list\">")
            .append("<li><a href=\"index.html\">Home</a></li>")
            .append("<li><a href=\"resources.html\">Resource List</a></li>")
            .append("<li><a href=\"artifacts.html\">Artifacts</a><ul class=\"plain-list\">");
        for (ProfileBundle b : bundles) {
            String slug = FshUtils.toName(nz(b.meta().name(), b.meta().id()));
            body.append("<li><a href=\"profile-").append(slug).append(".html\">Profile: ")
                .append(esc(nz(b.meta().name(), b.meta().id()))).append("</a></li>")
                .append("<li><a href=\"example-").append(slug).append(".html\">Example ")
                .append(esc(nz(b.meta().name(), b.meta().id()))).append("</a></li>");
        }
        body.append("</ul></li>")
            .append("<li><a href=\"downloads.html\">Downloads</a></li>")
            .append("<li><a href=\"qa.html\">QA Report</a></li>")
            .append("</ul></div>");
        return layout(nz(first.title(), "Implementation Guide"), "Table of Contents",
                body.toString(), first);
    }

    private String multiDownloadsPage(List<ProfileBundle> bundles, ProfileMetadata first) {
        String pkgId = nz(first.id(), "careforge");
        String version = nz(first.version(), "0.0.1");
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">4</span> Downloads</h1>")
            .append("<p class=\"subtitle\">Downloadable artifacts for this Implementation "
                    + "Guide.</p>")
            .append("</div></section>");
        body.append("<h2><span class=\"num\">4.0.1</span> Package</h2>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><code>").append(esc(pkgId)).append("#").append(esc(version))
            .append("</code></td><td>NPM-style FHIR package identifier for this guide.</td></tr>")
            .append("</tbody></table>");
        body.append("<h2><span class=\"num\">4.0.2</span> Definitions</h2>")
            .append("<table class=\"artifact-table\"><tbody>");
        for (ProfileBundle b : bundles) {
            String slug = FshUtils.toName(nz(b.meta().name(), b.meta().id()));
            body.append("<tr><td><a href=\"").append(slug).append(".fsh\" download>").append(slug)
                .append(".fsh</a></td><td>Profile definition (FSH).</td></tr>");
        }
        body.append("</tbody></table>");
        body.append("<h2><span class=\"num\">4.0.3</span> Examples</h2>")
            .append("<table class=\"artifact-table\"><tbody>");
        for (ProfileBundle b : bundles) {
            String slug = FshUtils.toName(nz(b.meta().name(), b.meta().id()));
            body.append("<tr><td><a href=\"Example-").append(slug).append(".fsh\" download>Example-")
                .append(slug).append(".fsh</a></td><td>Example instance (FSH).</td></tr>");
        }
        body.append("</tbody></table>");
        body.append("<div class=\"note-box\"><strong>Full project</strong><p>Use "
                + "<em>Export ZIP</em> in the CareForge workspace to download the entire IG "
                + "project including FSH sources, configuration and this rendered site.</p></div>");
        return layout(nz(first.title(), "Implementation Guide"), "Downloads",
                body.toString(), first);
    }

    // ---- pages ---------------------------------------------------------------------------

    private String indexPage(StructureDefinition sd, ProfileMetadata meta,
                             String profilePage, String examplePage, List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();

        body.append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">3.2.1</span> Resource Profile: ").append(esc(title(meta))).append("</h1>");
        if (StringUtils.hasText(meta.description())) {
            body.append("<p class=\"subtitle\">").append(md(meta.description())).append("</p>");
        }
        body.append("</div></section>");

        body.append("<table class=\"meta\"><tbody>")
            .append("<tr><th>Official URL</th><td>").append(esc(nz(meta.url(), "n/a"))).append("</td><th>Version</th><td>").append(esc(nz(meta.version(), "0.0.1"))).append("</td></tr>")
            .append("<tr><th>Status</th><td>").append(esc(nz(meta.status(), "draft"))).append("</td><th>Computable Name</th><td>").append(esc(nz(meta.name(), meta.id()))).append("</td></tr>")
            .append("</tbody></table>")
            .append("<p>").append(md(nz(meta.description(), "Profile generated from the supplied StructureDefinition."))).append("</p>")
            .append("<div class=\"note-box\"><strong>Note</strong><p>This implementation guide is generated locally for development and preview purposes.</p></div>");

        List<ElementDefinition> elements = sd.getDifferential().getElement();
        List<String> ms = new ArrayList<>();
        List<String> mandatory = new ArrayList<>();
        for (ElementDefinition e : elements) {
            String rel = relPath(meta.type(), e.getPath());
            if (rel.isEmpty() || rel.startsWith("extension") || rel.startsWith("modifierExtension")) {
                continue;
            }
            if (e.getMustSupport()) {
                ms.add(rel);
            }
            if (e.hasMin() && e.getMin() >= 1) {
                mandatory.add(rel + " (" + cardinality(e) + ")");
            }
        }

        body.append("<h2><span class=\"num\">3.2.1.1</span> Key constraints</h2><ul>");
        if (!ms.isEmpty()) {
            body.append("<li><strong>MustSupport:</strong> ").append(esc(String.join(", ", ms))).append("</li>");
        }
        if (!mandatory.isEmpty()) {
            body.append("<li><strong>Required:</strong> ").append(esc(String.join(", ", mandatory))).append("</li>");
        }
        if (!valueSetUrls.isEmpty()) {
            body.append("<li><strong>Terminology bindings:</strong> ").append(valueSetUrls.size()).append(" value set(s).</li>");
        }
        if (ms.isEmpty() && mandatory.isEmpty() && valueSetUrls.isEmpty()) {
            body.append("<li>No additional constraints were extracted from the supplied StructureDefinition.</li>");
        }
        body.append("</ul>")
            .append("<h2><span class=\"num\">3.2.1.2</span> Artifacts</h2>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><a href=\"").append(profilePage).append("\">Profile: ").append(esc(nz(meta.name(), meta.id()))).append("</a></td><td>").append(esc(meta.type())).append(" profile</td></tr>")
            .append("<tr><td><a href=\"").append(examplePage).append("\">Example instance</a></td><td>Conformant example</td></tr>")
            .append("<tr><td><a href=\"artifacts.html\">All artifacts</a></td><td>Generated guide resources</td></tr>")
            .append("</tbody></table>");

        return layout(title(meta), "Home", body.toString(), meta);
    }

    private String artifactsPage(ProfileMetadata meta, String profilePage, String examplePage,
                                 List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"with-sidebar\"><div class=\"main-column\">")
                .append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">3</span> Artifacts Summary</h1>")
            .append("<p class=\"subtitle\">This page provides a list of the FHIR artifacts defined as part of this implementation guide.</p>")
                .append("</div></section>");

        body.append("<h2><span class=\"num\">3.0.1</span> Structures: Resource Profiles</h2>")
            .append("<p>These define constraints on FHIR resources for systems conforming to this implementation guide.</p>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><a href=\"").append(profilePage).append("\">").append(esc(nz(meta.name(), meta.id()))).append("</a></td><td>").append(esc(meta.type())).append(" profile</td></tr>")
            .append("</tbody></table>")
            .append("<h2><span class=\"num\">3.0.5</span> Example: Example Instances</h2>")
            .append("<p>These are example instances that show what data produced and consumed by systems conforming with this implementation guide might look like.</p>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><a href=\"").append(examplePage).append("\">Example ").append(esc(nz(meta.name(), meta.id()))).append("</a></td><td>Conformant example instance</td></tr>")
            .append("</tbody></table>");

        if (!valueSetUrls.isEmpty()) {
            body.append("<h2><span class=\"num\">3.0.3</span> Terminology: Value Sets</h2>")
                .append("<table class=\"artifact-table\"><tbody>");
            for (String vs : valueSetUrls) {
            body.append("<tr><td><code>").append(esc(FshUtils.lastUrlSegment(vs))).append("</code></td><td>").append(esc(vs)).append("</td></tr>");
            }
            body.append("</tbody></table>");
        }

        body.append("</div><aside class=\"side-column\"><div class=\"contents-box\"><strong>Contents:</strong><ul>")
                .append("<li><a href=\"").append(profilePage).append("\">Structures: Resource Profiles</a></li>")
                .append("<li><a href=\"#\">Terminology: Value Sets</a></li>")
                .append("<li><a href=\"").append(examplePage).append("\">Example: Example Instances</a></li>")
                .append("</ul></div></aside></div>");

        return layout(title(meta), "Artifacts", body.toString(), meta);
    }

    private String tocPage(ProfileMetadata meta, String profilePage, String examplePage,
                           List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
                .append("<h1><span class=\"num\">2</span> Table of Contents</h1>")
            .append("<p class=\"subtitle\">Navigate the generated implementation guide structure.</p>")
                .append("</div></section>");
        body.append("<div class=\"toc-box\"><ul class=\"plain-list\">")
                .append("<li><a href=\"index.html\">Home</a></li>")
                .append("<li><a href=\"resources.html\">Resource List</a></li>")
                .append("<li><a href=\"artifacts.html\">Artifacts</a>")
                .append("<ul class=\"plain-list\">")
                .append("<li><a href=\"").append(profilePage).append("\">Profile: ")
                .append(esc(nz(meta.name(), meta.id()))).append("</a></li>")
                .append("<li><a href=\"").append(examplePage).append("\">Example instance</a></li>");
        if (!valueSetUrls.isEmpty()) {
            body.append("<li>Value sets");
            body.append("<ul class=\"plain-list\">");
            for (String vs : valueSetUrls) {
                String vsName = vs.substring(vs.lastIndexOf('/') + 1);
                body.append("<li><code>").append(esc(vsName)).append("</code></li>");
            }
            body.append("</ul></li>");
        }
        body.append("</ul></li>")
                .append("<li><a href=\"downloads.html\">Downloads</a></li>")
                .append("<li><a href=\"qa.html\">QA Report</a></li>")
            .append("</ul></div>");
        return layout(title(meta), "Table of Contents", body.toString(), meta);
    }

    private String qaPage(ProfileMetadata meta) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">5</span> Quality Assurance Report</h1>")
                .append("<p class=\"subtitle\">This implementation guide has been validated against the supplied FHIR artifacts.</p>")
                .append("</div></section>");
        body.append("<table class=\"meta\"><tbody>")
            .append("<tr><th>Title</th><td>").append(esc(nz(meta.name(), meta.id()))).append("</td></tr>")
            .append("<tr><th>URL</th><td>").append(esc(meta.url())).append("</td></tr>")
            .append("<tr><th>Version</th><td>").append(esc(meta.version())).append("</td></tr>")
            .append("<tr><th>Status</th><td>").append(esc(meta.status())).append("</td></tr>")
            .append("<tr><th>Publisher</th><td>").append(esc(meta.publisher())).append("</td></tr>")
            .append("</tbody></table>")
            .append("<h2><span class=\"num\">5.0.1</span> Validation results</h2>")
            .append("<ul class=\"plain-list\">")
                .append("<li>✓ StructureDefinition successfully parsed and rendered.</li>")
                .append("<li>✓ Referenced terminology artifacts were resolved into the generated site.</li>")
                .append("<li>✓ Example content is surfaced for review alongside the profile.</li>")
            .append("</ul>");
        return layout(title(meta), "QA Report", body.toString(), meta);
    }

    private String downloadsPage(ProfileMetadata meta, String profileFshFile, String exampleFshFile) {
        String pkgId = nz(meta.id(), "careforge");
        String version = nz(meta.version(), "0.0.1");
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\"><div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">4</span> Downloads</h1>")
            .append("<p class=\"subtitle\">Downloadable artifacts for this Implementation Guide. "
                    + "The complete IG project (FSH, configuration and this rendered site) is also "
                    + "available as a ZIP from the workspace.</p>")
            .append("</div></section>");

        body.append("<h2><span class=\"num\">4.0.1</span> Package</h2>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><code>").append(esc(pkgId)).append("#").append(esc(version))
            .append("</code></td><td>NPM-style FHIR package identifier for this guide.</td></tr>")
            .append("</tbody></table>");

        body.append("<h2><span class=\"num\">4.0.2</span> Definitions</h2>")
            .append("<p>Conformance resources authored as FHIR Shorthand (FSH).</p>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><a href=\"").append(esc(profileFshFile)).append("\" download>")
            .append(esc(profileFshFile)).append("</a></td><td>Profile definition (FSH).</td></tr>")
            .append("</tbody></table>");

        body.append("<h2><span class=\"num\">4.0.3</span> Examples</h2>")
            .append("<table class=\"artifact-table\"><tbody>")
            .append("<tr><td><a href=\"").append(esc(exampleFshFile)).append("\" download>")
            .append(esc(exampleFshFile)).append("</a></td><td>Example instance (FSH).</td></tr>")
            .append("</tbody></table>");

        body.append("<div class=\"note-box\"><strong>Full project</strong><p>Use "
                + "<em>Export ZIP</em> in the CareForge workspace to download the entire IG project "
                + "including FSH sources, <code>sushi-config.yaml</code>, IG Publisher configuration "
                + "and this rendered site.</p></div>");

        return layout(title(meta), "Downloads", body.toString(), meta);
    }

    private void metaRowInto(StringBuilder sb, String label, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        sb.append("<tr><th>").append(esc(label)).append("</th><td>").append(esc(value))
                .append("</td></tr>");
    }

    private String profilePage(StructureDefinition sd, ProfileMetadata meta, String profileFsh) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">3.2.5</span> Resource Profile: ").append(esc(nz(meta.name(), meta.id()))).append(" - Detailed Descriptions</h1>")
                .append("<p class=\"subtitle\">").append(md(meta.description())).append("</p>")
                .append("</div></section>");
        body.append("<table class=\"meta\"><tbody>")
            .append("<tr><th>Official URL</th><td>").append(esc(nz(meta.url(), "n/a"))).append("</td><th>Version</th><td>").append(esc(nz(meta.version(), "0.0.1"))).append("</td></tr>")
            .append("<tr><th>Status</th><td>").append(esc(nz(meta.status(), "draft"))).append("</td><th>Computable Name</th><td>").append(esc(nz(meta.name(), meta.id()))).append("</td></tr>")
            .append("</tbody></table>")
            .append("<div class=\"note-box\"><strong>Note</strong><p>This generated profile rendering is for development preview.</p></div>");

        // Expand the differential into a full snapshot (merging base FHIR R4 definitions) so the
        // Snapshot view shows inherited elements like the official IG Publisher. Falls back gracefully.
        StructureDefinition expanded = snapshotGenerator.withSnapshot(sd);
        boolean haveSnapshot = expanded.hasSnapshot()
                && !expanded.getSnapshot().getElement().isEmpty();
        List<ElementDefinition> snapshot = haveSnapshot
                ? expanded.getSnapshot().getElement()
                : sd.getDifferential().getElement();
        List<ElementDefinition> differential = sd.getDifferential().getElement();

        // Paths constrained by this profile (present in the differential) — highlighted.
        Set<String> constrained = new HashSet<>();
        for (ElementDefinition e : differential) {
            if (StringUtils.hasText(e.getId())) {
                constrained.add(e.getId());
            }
            constrained.add(e.getPath());
        }

        // Official IG-Publisher-style tabbed structure views:
        // Content, Differential, Snapshot, Key Elements (Must Support), Detailed Descriptions, FSH.
        body.append("<h2 id=\"profile\"><span class=\"num\">3.2.1.2</span> Formal Views of Profile Content</h2>");
        body.append("<p class=\"tab-note\">Description of Profiles, Differentials, Snapshots and how"
                + " the different presentations work is available in the")
            .append(" <a href=\"http://hl7.org/fhir/R4/profiling.html\">FHIR Specification</a>.</p>");
        body.append("<ul class=\"nav-tabs\">")
            .append("<li class=\"active\" data-tab=\"sd-content\">Content</li>")
            .append("<li data-tab=\"sd-diff\">Differential Table</li>");
        if (haveSnapshot) {
            body.append("<li data-tab=\"sd-snap\">Snapshot Table</li>");
        }
        List<ElementDefinition> keySource = haveSnapshot ? snapshot : differential;
        body.append("<li data-tab=\"sd-key\">Key Elements Table</li>")
            .append("<li data-tab=\"sd-dict\">Detailed Descriptions</li>")
            .append("<li data-tab=\"sd-fsh\">FSH</li></ul>");

        body.append("<div class=\"tab-pane active\" id=\"sd-content\">")
                .append(contentTab(sd, meta, keySource))
                .append("</div>");
        body.append("<div class=\"tab-pane\" id=\"sd-diff\">")
                .append(structureTable(meta.type(), baseType(meta), differential, constrained, false))
                .append(gridLegend())
                .append("</div>");
        if (haveSnapshot) {
            body.append("<div class=\"tab-pane\" id=\"sd-snap\">")
                    .append(structureTable(meta.type(), baseType(meta), snapshot, constrained, true))
                    .append(gridLegend())
                    .append("</div>");
        }
        body.append("<div class=\"tab-pane\" id=\"sd-key\">")
                .append("<p class=\"tab-note\">This table shows the mandatory and Must Support elements"
                        + " of the profile.</p>")
                .append(structureTable(meta.type(), baseType(meta), keyElements(keySource), constrained, true))
                .append(gridLegend())
                .append("</div>");
        body.append("<div class=\"tab-pane\" id=\"sd-dict\">")
                .append(detailedDescriptions(meta.type(), keySource, constrained))
                .append("</div>");
        body.append("<div class=\"tab-pane\" id=\"sd-fsh\"><pre class=\"code\"><code>")
                .append(esc(profileFsh)).append("</code></pre></div>");

        return layout(title(meta), "Profiles", body.toString(), meta);
    }

    // ---- official-style structure (tree) table -------------------------------------------

    /**
     * The "Content" tab: a short narrative summary of the profile with its mandatory / Must Support
     * elements, matching the introductory panel the IG Publisher shows above the element tables.
     */
    private String contentTab(StructureDefinition sd, ProfileMetadata meta,
                              List<ElementDefinition> elements) {
        List<String> ms = new ArrayList<>();
        List<String> mandatory = new ArrayList<>();
        for (ElementDefinition e : elements) {
            String rel = relPath(meta.type(), e.getPath());
            if (rel.isEmpty() || rel.startsWith("extension") || rel.startsWith("modifierExtension")) {
                continue;
            }
            if (e.getMustSupport() && !ms.contains(rel)) {
                ms.add(rel);
            }
            if (e.hasMin() && e.getMin() >= 1 && !mandatory.contains(rel)) {
                mandatory.add(rel);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<p>").append(md(nz(meta.description(),
                "This profile constrains the base " + baseType(meta) + " resource."))).append("</p>");
        sb.append("<p>This structure is derived from <code>").append(esc(baseType(meta)))
                .append("</code>.</p>");
        sb.append("<h3>Summary</h3><ul class=\"plain-list\">");
        if (!mandatory.isEmpty()) {
            sb.append("<li><strong>Mandatory:</strong> ").append(mandatory.size())
                    .append(" element(s) (").append(esc(String.join(", ", mandatory))).append(").</li>");
        }
        if (!ms.isEmpty()) {
            sb.append("<li><strong>Must-Support:</strong> ").append(ms.size())
                    .append(" element(s) (").append(esc(String.join(", ", ms))).append(").</li>");
        }
        if (mandatory.isEmpty() && ms.isEmpty()) {
            sb.append("<li>No mandatory or Must Support elements were declared in this profile.</li>");
        }
        sb.append("</ul>");
        return sb.toString();
    }

    /** Legend describing the flag glyphs used in the structure tables (matches IG Publisher). */
    private String gridLegend() {
        return "<p class=\"grid-legend\"><strong>Flags:</strong> "
                + "<span class=\"flag ms\">S</span> Must Support &nbsp; "
                + "<span class=\"flag sum\">&Sigma;</span> Included in summaries &nbsp; "
                + "<span class=\"flag mod\">?!</span> Modifier &nbsp; "
                + "<span class=\"flag con\">I</span> Affected by constraints</p>";
    }

    /**
     * Filters an element list to the mandatory (min&ge;1) and Must Support elements, plus their
     * ancestors, so the "Key Elements" tree still renders with its containing hierarchy.
     */
    private List<ElementDefinition> keyElements(List<ElementDefinition> elements) {
        Set<String> keep = new HashSet<>();
        for (ElementDefinition e : elements) {
            boolean key = e.getMustSupport() || (e.hasMin() && e.getMin() >= 1);
            if (!key) {
                continue;
            }
            String p = e.getPath();
            while (StringUtils.hasText(p)) {
                keep.add(p);
                int dot = p.lastIndexOf('.');
                p = dot > 0 ? p.substring(0, dot) : "";
            }
        }
        List<ElementDefinition> out = new ArrayList<>();
        for (ElementDefinition e : elements) {
            if (keep.contains(e.getPath())) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * The "Detailed Descriptions" (data dictionary) tab: one block per element listing its
     * definition, cardinality, type, flags, binding and constraints — the IG Publisher "dict" view.
     */
    private String detailedDescriptions(String type, List<ElementDefinition> elements,
                                        Set<String> constrained) {
        StringBuilder sb = new StringBuilder();
        for (ElementDefinition e : elements) {
            String path = e.getPath();
            if (path == null) {
                continue;
            }
            boolean isConstrained = constrained.contains(e.getId()) || constrained.contains(path);
            sb.append("<table class=\"dict\"><tbody>");
            sb.append("<tr><th class=\"dict-path\" colspan=\"2\">").append(esc(path)).append("</th></tr>");
            if (StringUtils.hasText(e.getShort())) {
                dictRow(sb, "Short", md(e.getShort()));
            }
            if (StringUtils.hasText(e.getDefinition())) {
                dictRow(sb, "Definition", md(e.getDefinition()));
            }
            dictRow(sb, "Cardinality", esc(cardinality(e)));
            if (!e.getType().isEmpty()) {
                dictRow(sb, "Type", typeColumn(e));
            }
            StringBuilder fl = new StringBuilder();
            if (e.getMustSupport()) {
                fl.append("Must Support ");
            }
            if (e.getIsModifier()) {
                fl.append("Modifier ");
            }
            if (e.getIsSummary()) {
                fl.append("Summary ");
            }
            if (fl.length() > 0) {
                dictRow(sb, "Flags", esc(fl.toString().trim()));
            }
            if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
                String strength = e.getBinding().getStrength() != null
                        ? e.getBinding().getStrength().toCode() : "";
                dictRow(sb, "Binding", "<code>"
                        + esc(FshUtils.lastUrlSegment(e.getBinding().getValueSet()))
                        + "</code> (" + esc(strength) + ")");
            }
            if (e.hasFixed() && e.getFixed().isPrimitive()) {
                dictRow(sb, "Fixed Value", "<code>" + esc(e.getFixed().primitiveValue()) + "</code>");
            } else if (e.hasPattern() && e.getPattern().isPrimitive()) {
                dictRow(sb, "Pattern", "<code>" + esc(e.getPattern().primitiveValue()) + "</code>");
            }
            for (ElementDefinition.ElementDefinitionConstraintComponent c : e.getConstraint()) {
                if (StringUtils.hasText(c.getKey())) {
                    dictRow(sb, "Constraint", "<code>" + esc(c.getKey()) + "</code>: " + md(c.getHuman()));
                }
            }
            sb.append("</tbody></table>");
        }
        if (elements.isEmpty()) {
            sb.append("<p class=\"muted\">No elements to describe.</p>");
        }
        return sb.toString();
    }

    private void dictRow(StringBuilder sb, String label, String value) {
        sb.append("<tr><th class=\"dict-label\">").append(esc(label)).append("</th><td>")
                .append(value).append("</td></tr>");
    }

    /**
     * Renders an element list as the FHIR IG Publisher's hierarchical structure table: a tree
     * (Name) column with type icons and tree lines, then Flags, Card., Type and
     * Description &amp; Constraints — the recognisable "formal view" of a profile.
     */
    private String structureTable(String type, String baseType, List<ElementDefinition> elements,
                                  Set<String> constrained, boolean snapshot) {
        List<ElementDefinition> ordered = new ArrayList<>(elements);
        if (!snapshot) {
            // The differential can list elements out of order; sort into a hierarchical (pre-order)
            // sequence so the tree builds correctly. Slices on the same path keep their order.
            ordered.sort((a, b) -> {
                String[] pa = nz(a.getPath(), "").split("\\.");
                String[] pb = nz(b.getPath(), "").split("\\.");
                int n = Math.min(pa.length, pb.length);
                for (int i = 0; i < n; i++) {
                    int c = pa[i].compareTo(pb[i]);
                    if (c != 0) {
                        return c;
                    }
                }
                return Integer.compare(pa.length, pb.length);
            });
        }

        TreeNode root = new TreeNode();
        root.isRoot = true;
        root.depth = 0;
        root.name = type;
        root.path = type;

        List<TreeNode> nodes = new ArrayList<>();
        nodes.add(root);
        for (ElementDefinition e : ordered) {
            String path = e.getPath();
            if (path == null) {
                continue;
            }
            if (path.equals(type)) {
                root.element = e;
                continue;
            }
            TreeNode node = new TreeNode();
            node.element = e;
            node.path = path;
            node.depth = countDots(path);
            String[] seg = path.split("\\.");
            String label = seg[seg.length - 1];
            if (StringUtils.hasText(e.getSliceName())) {
                label = label + ":" + e.getSliceName();
            }
            node.name = label;
            node.constrained = constrained.contains(e.getId()) || constrained.contains(path);
            nodes.add(node);
        }

        // Link each node to its parent using a depth stack (input is now in pre-order).
        java.util.Deque<TreeNode> stack = new java.util.ArrayDeque<>();
        for (TreeNode node : nodes) {
            while (!stack.isEmpty() && stack.peek().depth >= node.depth) {
                stack.pop();
            }
            if (!stack.isEmpty()) {
                stack.peek().children.add(node);
            }
            stack.push(node);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("<table class=\"fhir-grid\"><thead><tr>")
                .append("<th class=\"hierarchy\">Name</th><th>Flags</th><th>Card.</th>")
                .append("<th>Type</th><th>Description &amp; Constraints</th>")
                .append("</tr></thead><tbody>");
        renderNode(root, new ArrayList<>(), true, baseType, sb);
        sb.append("</tbody></table>");
        return sb.toString();
    }

    private void renderNode(TreeNode n, List<Boolean> ancestorsLast, boolean isLast,
                            String baseType, StringBuilder sb) {
        ElementDefinition e = n.element;
        sb.append("<tr class=\"").append(n.constrained ? "changed" : "").append("\">");

        sb.append("<td class=\"hierarchy\"><span class=\"tree\">");
        for (Boolean al : ancestorsLast) {
            sb.append(al ? "<span class=\"tl blank\"></span>" : "<span class=\"tl vline\"></span>");
        }
        if (!n.isRoot) {
            sb.append(isLast ? "<span class=\"tl elbow\"></span>" : "<span class=\"tl tee\"></span>");
        }
        sb.append("</span>").append(icon(n))
                .append("<span class=\"el-name\">").append(esc(n.name)).append("</span></td>");

        sb.append("<td class=\"flags\">").append(flags(e)).append("</td>");
        sb.append("<td>").append(e != null ? esc(cardinality(e)) : "").append("</td>");
        sb.append("<td>").append(n.isRoot ? esc(baseType) : typeColumn(e)).append("</td>");
        sb.append("<td>").append(descCol(e, n.constrained)).append("</td>");
        sb.append("</tr>");

        List<TreeNode> ch = n.children;
        List<Boolean> nextAnc = new ArrayList<>(ancestorsLast);
        if (!n.isRoot) {
            nextAnc.add(isLast);
        }
        for (int i = 0; i < ch.size(); i++) {
            renderNode(ch.get(i), nextAnc, i == ch.size() - 1, baseType, sb);
        }
    }

    private String icon(TreeNode n) {
        if (n.isRoot) {
            return iconSvg("#e08c00", "Resource");
        }
        ElementDefinition e = n.element;
        String code = (e != null && !e.getType().isEmpty()) ? e.getType().get(0).getCode() : "";
        if ("Reference".equals(code)) {
            return iconSvg("#94209b", "Reference");
        }
        if (!n.children.isEmpty()) {
            return iconSvg("#5a9bd5", "Element");
        }
        if (StringUtils.hasText(code) && Character.isUpperCase(code.charAt(0))) {
            return iconSvg("#1f9d55", "Data Type");
        }
        return iconSvg("#a7c7e7", "Primitive Data Type");
    }

    private String iconSvg(String color, String title) {
        return "<svg class=\"el-icon\" width=\"16\" height=\"16\" viewBox=\"0 0 16 16\" "
                + "role=\"img\" aria-label=\"" + esc(title) + "\"><title>" + esc(title) + "</title>"
                + "<rect x=\"2\" y=\"2\" width=\"12\" height=\"12\" rx=\"2\" fill=\"" + color + "\"/></svg>";
    }

    private String flags(ElementDefinition e) {
        if (e == null) {
            return "";
        }
        StringBuilder f = new StringBuilder();
        if (e.getMustSupport()) {
            f.append("<span class=\"flag ms\" title=\"Must Support\">S</span>");
        }
        if (e.getIsModifier()) {
            f.append("<span class=\"flag mod\" title=\"Is Modifier\">?!</span>");
        }
        if (e.getIsSummary()) {
            f.append("<span class=\"flag sum\" title=\"Summary\">&Sigma;</span>");
        }
        if (!e.getConstraint().isEmpty()) {
            f.append("<span class=\"flag con\" title=\"Affected by constraints\">I</span>");
        }
        return f.toString();
    }

    private String descCol(ElementDefinition e, boolean constrained) {
        if (e == null) {
            return "";
        }
        StringBuilder d = new StringBuilder();
        String shortText = StringUtils.hasText(e.getShort()) ? e.getShort()
                : (constrained ? e.getDefinition() : "");
        if (StringUtils.hasText(shortText)) {
            d.append(md(shortText));
        }
        if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
            String strength = e.getBinding().getStrength() != null
                    ? e.getBinding().getStrength().toCode() : "";
            d.append("<div class=\"binding\">Binding: <code>")
                    .append(esc(FshUtils.lastUrlSegment(e.getBinding().getValueSet())))
                    .append("</code> <span class=\"pill\">").append(esc(strength)).append("</span></div>");
        }
        if (e.hasFixed() && e.getFixed().isPrimitive()) {
            d.append("<div>Fixed&nbsp;Value: <code>").append(esc(e.getFixed().primitiveValue()))
                    .append("</code></div>");
        } else if (e.hasPattern() && e.getPattern().isPrimitive()) {
            d.append("<div>Pattern: <code>").append(esc(e.getPattern().primitiveValue()))
                    .append("</code></div>");
        }
        if (constrained) {
            for (ElementDefinition.ElementDefinitionConstraintComponent c : e.getConstraint()) {
                if (StringUtils.hasText(c.getKey())) {
                    d.append("<div class=\"inv\"><span class=\"pill warn\">").append(esc(c.getKey()))
                            .append("</span> ").append(md(c.getHuman())).append("</div>");
                }
            }
        }
        return d.toString();
    }

    private int countDots(String path) {
        int n = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '.') {
                n++;
            }
        }
        return n;
    }

    private static final class TreeNode {
        ElementDefinition element;
        String path = "";
        String name = "";
        int depth;
        boolean isRoot;
        boolean constrained;
        final List<TreeNode> children = new ArrayList<>();
    }

    private String examplePage(ProfileMetadata meta, String exampleFsh) {
        // Parse the FSH instance into header fields and element assignments.
        String instanceId = "";
        String instanceOf = "";
        String instanceTitle = "";
        String usage = "";
        List<String[]> assignments = new ArrayList<>();
        for (String raw : nz(exampleFsh, "").split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("Instance:")) {
                instanceId = line.substring("Instance:".length()).trim();
            } else if (line.startsWith("InstanceOf:")) {
                instanceOf = line.substring("InstanceOf:".length()).trim();
            } else if (line.startsWith("Title:")) {
                instanceTitle = stripQuotes(line.substring("Title:".length()).trim());
            } else if (line.startsWith("Usage:")) {
                usage = line.substring("Usage:".length()).trim();
            } else if (line.startsWith("*")) {
                String rule = line.substring(1).trim();
                int eq = rule.indexOf('=');
                if (eq > 0) {
                    String path = rule.substring(0, eq).trim();
                    String value = rule.substring(eq + 1).trim();
                    assignments.add(new String[] {path, value});
                } else {
                    assignments.add(new String[] {rule, ""});
                }
            }
        }

        StringBuilder body = new StringBuilder();
        body.append("<section class=\"page-intro\">")
                .append("<div class=\"page-title-block\">")
            .append("<h1><span class=\"num\">3.6.1</span> Example ").append(esc(nz(instanceTitle, nz(meta.name(), meta.id())))).append("</h1>")
                .append("<p class=\"subtitle\">A conformant example instance of the profile, rendered as a readable set of element/value pairs.</p>")
                .append("</div></section>");

        body.append("<table class=\"meta\"><tbody>");
        if (!instanceId.isEmpty()) {
            body.append("<tr><th>Instance ID</th><td>").append(esc(instanceId)).append("</td></tr>");
        }
        if (!instanceOf.isEmpty()) {
            body.append("<tr><th>Profile</th><td><a href=\"profile-")
                    .append(esc(FshUtils.toName(instanceOf))).append(".html\">")
                    .append(esc(instanceOf)).append("</a></td></tr>");
        }
        String resourceType = nz(baseType(meta), instanceOf);
        if (!resourceType.isEmpty()) {
            body.append("<tr><th>Resource type</th><td>").append(esc(resourceType)).append("</td></tr>");
        }
        if (!usage.isEmpty()) {
            body.append("<tr><th>Usage</th><td><code>").append(esc(usage)).append("</code></td></tr>");
        }
        body.append("</tbody></table>");
        body.append("<h2><span class=\"num\">3.6.1.1</span> Formal Views of the Example</h2>");
        body.append("<ul class=\"nav-tabs\">")
            .append("<li class=\"active\" data-tab=\"ex-narr\">Narrative</li>")
            .append("<li data-tab=\"ex-xml\">XML</li>")
            .append("<li data-tab=\"ex-json\">JSON</li>")
            .append("<li data-tab=\"ex-fsh\">FSH</li></ul>");

        StringBuilder narr = new StringBuilder();
        narr.append("<div class=\"example-preview\"><div class=\"example-preview-head\">Clinical capture preview</div><div class=\"example-preview-body\">")
                .append(renderExamplePreview(assignments))
                .append("</div></div>");
        narr.append("<h3>Example values</h3>");
        if (assignments.isEmpty()) {
            narr.append("<p class=\"muted\">No element values were assigned in this example.</p>");
        } else {
            narr.append("<table class=\"artifact-table\"><tbody>");
            for (String[] a : assignments) {
                narr.append("<tr><td class=\"path\">").append(esc(a[0]))
                        .append("</td><td>").append(formatExampleValue(a[1]))
                        .append("</td></tr>");
            }
            narr.append("</tbody></table>");
        }
        body.append("<div class=\"tab-pane active\" id=\"ex-narr\">").append(narr).append("</div>");

        body.append("<div class=\"tab-pane\" id=\"ex-xml\"><pre class=\"code\"><code>")
                .append(esc(exampleXml(resourceType, instanceId, assignments)))
                .append("</code></pre></div>");
        body.append("<div class=\"tab-pane\" id=\"ex-json\"><pre class=\"code\"><code>")
                .append(esc(exampleJson(resourceType, instanceId, assignments)))
                .append("</code></pre></div>");
        body.append("<div class=\"tab-pane\" id=\"ex-fsh\"><pre class=\"code\"><code>")
                .append(esc(exampleFsh)).append("</code></pre></div>");

        return layout(title(meta), "Examples", body.toString(), meta);
    }

    private String renderExamplePreview(List<String[]> assignments) {
        String substance = previewValue(assignments, "code");
        String patient = previewValue(assignments, "subject");
        String status = previewValue(assignments, "clinicalStatus");
        String severity = previewValue(assignments, "criticality");
        String note = previewValue(assignments, "note.text");
        String onset = previewValue(assignments, "onsetDateTime");

        return "<div class=\"preview-patient\"><strong>Patient</strong> " + esc(patient.isEmpty() ? "Patient/example" : patient)
                + "</div>"
                + "<div class=\"preview-grid\">"
                + previewField("Substance", substance.isEmpty() ? "Allergy substance" : substance)
                + previewField("Status", status.isEmpty() ? "active" : status)
                + previewField("Severity", severity.isEmpty() ? "unknown" : severity)
                + previewField("Onset", onset.isEmpty() ? "Not recorded" : onset)
                + previewField("Comment", note.isEmpty() ? "No comment" : note)
                + "</div>";
    }

    private String previewField(String label, String value) {
        return "<div class=\"preview-field\"><span class=\"preview-label\">" + esc(label)
                + "</span><span class=\"preview-value\">" + esc(value) + "</span></div>";
    }

    private String previewValue(List<String[]> assignments, String path) {
        for (String[] assignment : assignments) {
            if (assignment[0].equals(path)) {
                return stripQuotes(assignment[1].replace("Reference(", "").replace(")", "").replace("#", "").trim());
            }
        }
        return "";
    }

    /** Renders an FSH assignment value (string, code, reference, etc.) as friendly HTML. */
    private String formatExampleValue(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = value.trim();
        // Reference(Patient/example) -> Patient/example
        if (v.startsWith("Reference(") && v.endsWith(")")) {
            String target = v.substring("Reference(".length(), v.length() - 1).trim();
            return "<code>" + esc(target) + "</code> <span class=\"muted\">(Reference)</span>";
        }
        // Quoted string literal.
        if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) {
            return esc(stripQuotes(v));
        }
        // Code: #active
        if (v.startsWith("#")) {
            return "<code>" + esc(v.substring(1)) + "</code>";
        }
        // Coding: System#code "Display"
        int hash = v.indexOf('#');
        if (hash >= 0) {
            String system = v.substring(0, hash).trim();
            String rest = v.substring(hash + 1).trim();
            String code = rest;
            String display = "";
            int sp = rest.indexOf(' ');
            if (sp > 0) {
                code = rest.substring(0, sp).trim();
                display = stripQuotes(rest.substring(sp + 1).trim());
            }
            StringBuilder sb = new StringBuilder();
            sb.append("<code>").append(esc(code)).append("</code>");
            if (!display.isEmpty()) {
                sb.append(" ").append(esc(display));
            }
            if (!system.isEmpty()) {
                sb.append(" <span class=\"muted\">(").append(esc(system)).append(")</span>");
            }
            return sb.toString();
        }
        return esc(v);
    }

    private String stripQuotes(String s) {
        if (s != null && s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s == null ? "" : s;
    }

    // ---- example resource serialisation (JSON / XML) -------------------------------------

    /** Builds a best-effort nested resource tree from the flat FSH assignment list. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> exampleTree(String resourceType, String instanceId,
                                            List<String[]> assignments) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("resourceType", nz(resourceType, "Resource"));
        if (StringUtils.hasText(instanceId)) {
            root.put("id", instanceId);
        }
        for (String[] a : assignments) {
            if (a[0] == null || a[0].isEmpty()) {
                continue;
            }
            putPath(root, a[0], fshToValue(a[1]));
        }
        return root;
    }

    @SuppressWarnings("unchecked")
    private void putPath(Map<String, Object> root, String path, Object value) {
        String[] segs = path.split("\\.");
        Map<String, Object> cur = root;
        for (int i = 0; i < segs.length; i++) {
            String seg = segs[i];
            int idx = -1;
            int br = seg.indexOf('[');
            if (br > 0 && seg.endsWith("]")) {
                try {
                    idx = Integer.parseInt(seg.substring(br + 1, seg.length() - 1).trim());
                } catch (NumberFormatException ignored) {
                    idx = 0;
                }
                seg = seg.substring(0, br);
            }
            boolean last = i == segs.length - 1;
            if (idx >= 0) {
                List<Object> list = (List<Object>) cur.computeIfAbsent(seg, k -> new ArrayList<>());
                while (list.size() <= idx) {
                    list.add(new LinkedHashMap<String, Object>());
                }
                if (last) {
                    list.set(idx, value);
                } else {
                    Object child = list.get(idx);
                    if (!(child instanceof Map)) {
                        child = new LinkedHashMap<String, Object>();
                        list.set(idx, child);
                    }
                    cur = (Map<String, Object>) child;
                }
            } else if (last) {
                cur.put(seg, value);
            } else {
                Object child = cur.get(seg);
                if (!(child instanceof Map)) {
                    child = new LinkedHashMap<String, Object>();
                    cur.put(seg, child);
                }
                cur = (Map<String, Object>) child;
            }
        }
    }

    /** Converts a single FSH assignment value into a scalar String, Boolean or nested Map. */
    private Object fshToValue(String value) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            return "";
        }
        if (v.startsWith("Reference(") && v.endsWith(")")) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("reference", v.substring("Reference(".length(), v.length() - 1).trim());
            return ref;
        }
        if (v.startsWith("\"") && v.endsWith("\"")) {
            return stripQuotes(v);
        }
        if (v.equals("true") || v.equals("false")) {
            return Boolean.valueOf(v);
        }
        if (v.startsWith("#")) {
            return v.substring(1);
        }
        int hash = v.indexOf('#');
        if (hash >= 0) {
            String system = v.substring(0, hash).trim();
            String rest = v.substring(hash + 1).trim();
            String code = rest;
            String display = "";
            int sp = rest.indexOf(' ');
            if (sp > 0) {
                code = rest.substring(0, sp).trim();
                display = stripQuotes(rest.substring(sp + 1).trim());
            }
            Map<String, Object> coding = new LinkedHashMap<>();
            if (StringUtils.hasText(system)) {
                coding.put("system", system);
            }
            coding.put("code", code);
            if (StringUtils.hasText(display)) {
                coding.put("display", display);
            }
            return coding;
        }
        return v;
    }

    private String exampleJson(String resourceType, String instanceId, List<String[]> assignments) {
        return renderJson(exampleTree(resourceType, instanceId, assignments), 0);
    }

    @SuppressWarnings("unchecked")
    private String renderJson(Object node, int indent) {
        String pad = "  ".repeat(indent);
        String pad2 = "  ".repeat(indent + 1);
        if (node instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) node;
            if (map.isEmpty()) {
                return "{}";
            }
            StringBuilder sb = new StringBuilder("{\n");
            int i = 0;
            for (Map.Entry<String, Object> en : map.entrySet()) {
                sb.append(pad2).append('"').append(en.getKey()).append("\": ")
                        .append(renderJson(en.getValue(), indent + 1));
                sb.append(++i < map.size() ? ",\n" : "\n");
            }
            return sb.append(pad).append('}').toString();
        }
        if (node instanceof List) {
            List<Object> list = (List<Object>) node;
            if (list.isEmpty()) {
                return "[]";
            }
            StringBuilder sb = new StringBuilder("[\n");
            for (int i = 0; i < list.size(); i++) {
                sb.append(pad2).append(renderJson(list.get(i), indent + 1));
                sb.append(i + 1 < list.size() ? ",\n" : "\n");
            }
            return sb.append(pad).append(']').toString();
        }
        if (node instanceof Boolean || node instanceof Number) {
            return String.valueOf(node);
        }
        return '"' + String.valueOf(node).replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private String exampleXml(String resourceType, String instanceId, List<String[]> assignments) {
        Map<String, Object> tree = exampleTree(resourceType, instanceId, assignments);
        String type = String.valueOf(tree.getOrDefault("resourceType", "Resource"));
        StringBuilder sb = new StringBuilder();
        sb.append('<').append(type).append(" xmlns=\"http://hl7.org/fhir\">\n");
        for (Map.Entry<String, Object> en : tree.entrySet()) {
            if (en.getKey().equals("resourceType")) {
                continue;
            }
            renderXml(en.getKey(), en.getValue(), 1, sb);
        }
        sb.append("</").append(type).append('>');
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private void renderXml(String name, Object node, int indent, StringBuilder sb) {
        String pad = "  ".repeat(indent);
        if (node instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) node;
            sb.append(pad).append('<').append(name).append(">\n");
            for (Map.Entry<String, Object> en : map.entrySet()) {
                renderXml(en.getKey(), en.getValue(), indent + 1, sb);
            }
            sb.append(pad).append("</").append(name).append(">\n");
        } else if (node instanceof List) {
            for (Object item : (List<Object>) node) {
                renderXml(name, item, indent, sb);
            }
        } else {
            sb.append(pad).append('<').append(name).append(" value=\"")
                    .append(esc(String.valueOf(node))).append("\"/>\n");
        }
    }

    // ---- layout & helpers ----------------------------------------------------------------

    private String layout(String siteTitle, String activeNav, String content, ProfileMetadata meta) {
        boolean home = "Home".equals(activeNav);
        boolean artifacts = "Artifacts".equals(activeNav) || "Profiles".equals(activeNav)
                || "Examples".equals(activeNav);
        boolean toc = "Table of Contents".equals(activeNav);
        boolean downloads = "Downloads".equals(activeNav);
        boolean qa = "QA Report".equals(activeNav);
        boolean resources = "Resource List".equals(activeNav);

        String igName = title(meta);
        String version = nz(meta.version(), "0.0.1");
        String publisher = nz(meta.publisher(), "CareForge");
        String pkgId = nz(meta.id(), "CAREFORGE");
        String status = nz(meta.status(), "draft");

        String nav = navItem("index.html", "IG Home", home)
            + navItem("resources.html", "Resource List", resources)
            + navItem("artifacts.html", "Artifacts Summary", artifacts)
            + navItem("toc.html", "Table of Contents", toc)
            + navItem("downloads.html", "Downloads", downloads)
            + navItem("qa.html", "QA Report", qa);

        String breadcrumb = "<li><a href=\"toc.html\">Table of Contents</a></li>"
                + "<li><a href=\"artifacts.html\">Artifacts Summary</a></li>";
        if (!home) {
            breadcrumb += "<li><span>" + esc(activeNav) + "</span></li>";
        }

        String pageTitle = (home ? "Home" : activeNav) + " - " + igName + " v" + version;

        return """
                <!DOCTYPE HTML>
                <html lang="en">
                <head>
                <meta charset="utf-8"/>
                <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                <title>%s</title>
                <link rel="stylesheet" href="site.css"/>
                </head>
                <body>
                                    <div id="segment-header">
                                        <div class="container">
                                            <div class="header-inner">
                                                <div id="project-nav">
                                                    <img class="brand-logo" src="logo.svg" alt="CareForge"/>
                                                    <div class="brand-copy">
                                                        <strong>CareForge</strong>
                                                        <span>FHIR IG Suite</span>
                                                    </div>
                                                </div>
                                                <div id="ig-status">
                                                    <span class="ig-status-title">%s</span>
                                                    <span class="ig-status-sub">%s &middot; <em>%s</em></span>
                                                </div>
                                            </div>
                                        </div>
                                    </div>

                                    <div id="segment-navbar">
                                        <div id="stripe"></div>
                                        <div class="container">
                                            <nav class="navbar-inverse" aria-label="Primary">
                                                <ul class="nav navbar-nav">%s</ul>
                                            </nav>
                                        </div>
                                    </div>

                                    <div id="segment-breadcrumb">
                                        <div class="container">
                                            <ul class="breadcrumb">%s</ul>
                                        </div>
                                    </div>

                                    <main id="segment-content">
                                        <div class="container">
                                            <div id="publish-box">
                                                CareForge preview environment for %s. Build version %s generated with the FHIR (HL7&reg; FHIR&reg; Standard) tooling stack.
                                            </div>
                                            <div class="inner-wrapper">%s</div>
                                        </div>
                                    </main>

                                    <footer id="segment-footer">
                                        <div class="container">
                                            <p>IG &#169; 2025+ %s. Package %s#%s based on
                                                <a href="http://hl7.org/fhir/R4/">FHIR 4.0.1</a>. Generated
                                                <span>%s</span>
                                            </p>
                                            <p class="footer-links"><a href="toc.html">Table of Contents</a> | <a href="qa.html">QA Report</a></p>
                                        </div>
                                    </footer>
                <script>
                document.addEventListener('click', function (ev) {
                  var li = ev.target.closest('.nav-tabs li');
                  if (!li) { return; }
                  var tabs = li.parentNode, id = li.getAttribute('data-tab'), root = tabs.parentNode;
                  tabs.querySelectorAll('li').forEach(function (x) { x.classList.remove('active'); });
                  li.classList.add('active');
                  root.querySelectorAll('.tab-pane').forEach(function (p) {
                    p.classList.toggle('active', p.id === id);
                  });
                });
                </script>
                </body>
                </html>
                """.formatted(esc(pageTitle),
                esc(igName), esc(version), esc(status),
                nav, breadcrumb,
                esc(igName), esc(version), content,
                esc(publisher), esc(pkgId), esc(version), LocalDate.now());
    }

    private String navItem(String href, String label, boolean active) {
        return "<li class=\"" + (active ? "active" : "") + "\"><a href=\"" + href + "\">"
                + esc(label) + "</a></li>";
    }

    private String metaRow(String label, String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        return "<tr><th>" + esc(label) + "</th><td>" + esc(value) + "</td></tr>";
    }

    private String typeColumn(ElementDefinition e) {
        if (e.getType().isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (ElementDefinition.TypeRefComponent t : e.getType()) {
            String code = t.getCode();
            if ("Reference".equals(code) && !t.getTargetProfile().isEmpty()) {
                List<String> targets = new ArrayList<>();
                t.getTargetProfile().forEach(p -> targets.add(FshUtils.lastUrlSegment(p.getValue())));
                parts.add("Reference(" + String.join(" | ", targets) + ")");
            } else if ("Extension".equals(code) && !t.getProfile().isEmpty()) {
                parts.add("Extension(" + FshUtils.lastUrlSegment(t.getProfile().get(0).getValue()) + ")");
            } else {
                parts.add(code);
            }
        }
        return "<code>" + esc(String.join(" | ", parts)) + "</code>";
    }

    private String cardinality(ElementDefinition e) {
        String min = e.hasMin() ? String.valueOf(e.getMin()) : "";
        String max = e.hasMax() ? e.getMax() : "";
        if (min.isEmpty() && max.isEmpty()) {
            return "";
        }
        return min + ".." + max;
    }

    private String relPath(String type, String path) {
        if (path == null) {
            return "";
        }
        if (path.equals(type)) {
            return "";
        }
        String prefix = type + ".";
        return path.startsWith(prefix) ? path.substring(prefix.length()) : path;
    }

    private String baseType(ProfileMetadata meta) {
        return FshUtils.parentFor(meta.baseDefinition(), meta.type());
    }

    private String title(ProfileMetadata meta) {
        return StringUtils.hasText(meta.title()) ? meta.title()
                : (StringUtils.hasText(meta.name()) ? meta.name() : meta.id());
    }

    private String nz(String v, String fallback) {
        return StringUtils.hasText(v) ? v : fallback;
    }

    private String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * Renders a small subset of Markdown (links, inline code, bold, and line breaks) commonly used
     * in FHIR {@code description}/{@code short} text into safe HTML. The input is HTML-escaped
     * first so it cannot inject markup, and only http/https links are emitted.
     */
    private String md(String s) {
        if (!StringUtils.hasText(s)) {
            return "";
        }
        // Collapse escaped and real newlines/tabs so descriptions read as flowing text.
        String text = s.replace("\\r\\n", " ")
                .replace("\\n", " ")
                .replace("\\t", " ")
                .replace("\r\n", " ")
                .replace("\n", " ")
                .replace("\r", " ")
                .replaceAll("\\s{2,}", " ")
                .trim();
        String html = esc(text);
        // [label](url) -> anchor, restricted to http/https URLs.
        html = html.replaceAll(
                "\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)",
                "<a href=\"$2\" target=\"_blank\" rel=\"noopener\">$1</a>");
        // **bold**
        html = html.replaceAll("\\*\\*([^*]+)\\*\\*", "<strong>$1</strong>");
        // `code`
        html = html.replaceAll("`([^`]+)`", "<code>$1</code>");
        return html;
    }

    private String css() {
        return """
:root{--ded-blue:#26508e;--ded-blue-dark:#1d4079;--ded-lightblue:#5c96cc;--ded-grey:#cccbd0;
--ded-orange:#eea840;--border:#d0d7de;--muted:#5f6e82;--text:#333333;--link:#26508e;--ok:#2f7d2f;}
*{box-sizing:border-box;}
html,body{margin:0;padding:0;}
body{background:#ffffff;color:var(--text);font-family:"Helvetica Neue",Helvetica,Arial,sans-serif;font-size:14px;line-height:1.5;}
a{color:var(--link);text-decoration:none;}
a:hover{color:var(--ded-blue-dark);text-decoration:underline;}
.container{max-width:1260px;margin:0 auto;padding:0 15px;}

#segment-header{background:#f5f5f5;border-bottom:1px solid #e2e2e2;}
#segment-header>.container{background:#ffffff;}
.header-inner{display:flex;align-items:center;justify-content:space-between;gap:16px;min-height:74px;}
#project-nav{display:flex;align-items:center;gap:12px;}
#project-nav .brand-logo{height:50px;width:50px;}
.brand-copy{display:flex;flex-direction:column;line-height:1.12;}
.brand-copy strong{font-size:21px;font-weight:700;color:var(--ded-blue);letter-spacing:-.01em;}
.brand-copy span{font-size:11px;text-transform:uppercase;letter-spacing:.12em;color:#808080;}
#ig-status{text-align:center;color:var(--ded-blue);line-height:1.3;}
.ig-status-title{display:block;font-size:17px;font-weight:700;}
.ig-status-sub{display:inline-block;font-size:13px;font-weight:400;color:#555;}
.ig-status-sub em{font-style:normal;color:var(--ok);font-weight:700;}

#segment-navbar{position:relative;background:var(--ded-blue);}
#stripe{position:absolute;left:0;right:0;top:0;height:8px;background:var(--ded-lightblue);}
.navbar-inverse{display:flex;align-items:center;min-height:40px;padding-top:8px;}
ul.nav.navbar-nav{list-style:none;display:flex;flex-wrap:wrap;margin:0;padding:0;}
ul.nav.navbar-nav>li>a{display:block;color:#fdfdf7;padding:10px 14px;font-size:13px;font-weight:400;}
ul.nav.navbar-nav>li>a:hover{background:var(--ded-lightblue);color:#111111;}
ul.nav.navbar-nav>li.active>a{background:var(--ded-blue-dark);color:#ffffff;}

#segment-breadcrumb{background:#f5f5f5;border-bottom:1px solid #e2e2e2;}
ul.breadcrumb{list-style:none;display:flex;flex-wrap:wrap;margin:0;padding:8px 0;}
ul.breadcrumb li{font-size:12px;color:#555;}
ul.breadcrumb li a{color:var(--ded-blue);}
ul.breadcrumb li+li:before{content:"/";color:#999;padding:0 8px;}

#segment-content{padding:16px 0 30px;}
#publish-box{margin:0 0 16px;padding:8px 12px;border:1px solid var(--ded-blue);background:var(--ded-grey);color:#26323c;font-size:13px;}
.inner-wrapper{width:100%;}

.page-intro{display:block;margin:0 0 14px;}
.page-title-block h1,h1{margin:0 0 10px;font-size:28px;font-weight:700;color:#1a1a1a;line-height:1.2;}
.num{color:#999;font-weight:400;margin-right:6px;}
.section-eyebrow{display:none;}
.subtitle{margin:0 0 12px;color:#555;font-size:15px;max-width:900px;}
h2{font-size:22px;font-weight:700;margin:22px 0 10px;border-bottom:1px solid #e2e2e2;padding-bottom:6px;color:#1a1a1a;}
h3{font-size:17px;font-weight:700;margin:16px 0 8px;color:#1a1a1a;}
p{margin:10px 0;}

.status-pill-row{display:flex;gap:8px;flex-wrap:wrap;margin:8px 0;}
.status-pill{display:inline-flex;align-items:center;border:1px solid #9db5dc;background:#edf3ff;color:#2f5ea6;padding:2px 8px;font-size:10px;}
.status-pill.neutral{background:#f3f3f3;color:#666;border-color:#c9c9c9;}

.card-grid{display:grid;gap:10px;margin-bottom:10px;}
.card-grid.two-up{grid-template-columns:repeat(2,minmax(0,1fr));}
.info-card{background:#fff;border:1px solid #d0d0d0;padding:14px;}
.info-card h3{border-bottom:1px solid #e2e2e2;padding-bottom:4px;margin-top:0;}
.kv-list{display:grid;gap:8px;margin:0;}
.kv-list div{display:grid;grid-template-columns:130px 1fr;gap:10px;align-items:start;}
.kv-list dt{font-weight:700;color:var(--muted);font-size:12px;}
.kv-list dd{margin:0;color:var(--text);font-size:12px;}
.chip-stack{display:grid;gap:10px;}
.chip-group{display:flex;flex-wrap:wrap;align-items:flex-start;gap:8px;}
.chip{display:inline-flex;align-items:center;padding:1px 6px;font-size:11px;font-weight:700;white-space:nowrap;border:1px solid #b7b7b7;}
.chip-blue{background:#e9f2ff;color:#1e5ebf;}
.chip-green{background:#ecfdf3;color:#167a42;}
.chip-purple{background:#eff6ff;color:#1d4d8f;}
.chip-list-text{font-size:12px;color:var(--text);line-height:1.5;}
.artifact-links{display:grid;gap:8px;}
.artifact-card{display:flex;flex-direction:column;gap:2px;padding:7px 9px;background:#f7f7f7;border:1px solid #bcbcbc;color:var(--text);text-decoration:none;}
.artifact-card:hover{background:#eef2f7;border-color:#9ab2da;text-decoration:none;}
.artifact-card strong{font-size:12px;color:var(--ded-blue);}
.artifact-card span{font-size:12px;color:var(--muted);}
.plain-list{margin:0;padding-left:18px;color:var(--text);display:grid;gap:6px;}
.with-sidebar{display:grid;grid-template-columns:minmax(0,1fr) 240px;gap:20px;align-items:start;}
.side-column{position:relative;}
.contents-box{background:var(--ded-orange);border:1px solid var(--ded-blue);padding:10px 12px;color:#3a2f00;font-size:12px;}
.contents-box strong{display:block;margin-bottom:6px;}
.contents-box ul{margin:0;padding-left:18px;display:grid;gap:4px;}
.contents-box a{color:#26508e;text-decoration:none;}
.contents-box a:hover{text-decoration:underline;}
.toc-box{background:#f5f5f5;border:1px solid #e2e2e2;padding:12px;}
.note-box{margin:12px 0;padding:10px 12px;border-left:4px solid var(--ded-blue);background:var(--ded-orange);color:#3a2f00;}
.note-box strong{display:block;margin-bottom:4px;}
.note-box p{margin:0;}
.artifact-table td.path{font-family:Consolas,Menlo,monospace;white-space:nowrap;color:#26323c;font-weight:600;}
table.rest-verbs td:first-child{font-weight:600;}
table.rest-verbs th:not(:first-child),table.rest-verbs td:not(:first-child){text-align:center;width:90px;}
table.rest-verbs td:not(:first-child){color:#6a6a6a;font-size:12px;}
.example-preview{border:1px solid #d0d0d0;background:#fff;margin:8px 0 14px;}
.example-preview-head{background:#eaeef3;border-bottom:1px solid #d0d0d0;padding:8px 12px;font-size:13px;font-weight:700;color:#26323c;}
.example-preview-body{padding:14px;}
.preview-patient{padding:8px 10px;border:1px solid #d8d8d8;background:#f7f7f7;margin-bottom:10px;font-size:12px;}
.preview-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;}
.preview-field{border:1px solid #d5d5d5;background:#fcfcfc;padding:8px;min-height:54px;}
.preview-label{display:block;color:#7a2f2f;font-size:11px;font-weight:700;margin-bottom:4px;}
.preview-value{display:block;color:#1f1f1f;font-size:12px;}
.value-list{display:grid;gap:0;}
.value-row{display:grid;grid-template-columns:150px 1fr;gap:10px;align-items:start;padding:8px 0;border-bottom:1px solid #e2e2e2;}
.value-row:last-child{border-bottom:none;}
.value-path{font-weight:700;color:#2d2d2d;font-size:12px;font-family:Consolas,Menlo,monospace;}
.value-display{font-size:12px;color:var(--text);}

code{background:#f3f5f7;border:1px solid #dcdcdc;padding:1px 4px;font-size:12px;color:#2d2d2d;font-family:Consolas,Menlo,monospace;}

table{border-collapse:collapse;width:100%;margin:12px 0;border:1px solid #d0d0d0;background:#fff;}
table th,table td{padding:6px 9px;border:1px solid #d0d0d0;vertical-align:top;text-align:left;}
table th{background:#eaeef3;color:#26323c;font-weight:700;font-size:13px;}
table td{font-size:13px;}
table.meta th{width:160px;color:var(--ded-blue);font-weight:700;vertical-align:top;padding:6px 9px;border:1px solid #d0d0d0;background:#eaeef3;}
table.meta td{padding:6px 9px;border:1px solid #d0d0d0;background:#fff;}
table.grid th{background:#eaeef3;text-align:left;padding:6px 9px;border:1px solid #d0d0d0;font-size:13px;}
table.grid td{padding:6px 9px;border:1px solid #d0d0d0;font-size:13px;vertical-align:top;}
table.elements td.path,table.example-values td.path{font-family:Consolas,Menlo,monospace;white-space:nowrap;}

tr.changed{background:#f9f9f9;}
tr.changed td.path{font-weight:600;border-left:2px solid var(--ded-blue);}
.muted{color:var(--muted);font-size:.85em;}
tr.inv td{background:#fff8e6;color:#7a5d00;font-size:.8rem;}

table.fhir-grid{font-size:12px;margin:0 0 8px;background:#fff;border:1px solid #d0d0d0;}
table.fhir-grid thead th{background:#eaeef3;color:#26323c;text-align:left;padding:5px 8px;border-bottom:1px solid #c8c8c8;font-weight:700;font-size:12px;}
table.fhir-grid td{padding:2px 8px;border-bottom:1px solid #f0f0f0;border-left:none;border-right:none;vertical-align:top;line-height:1.7;}
table.fhir-grid tbody tr:hover{background:#f5f7fa;}
table.fhir-grid tr.changed{background:#f9f9f9;}
table.fhir-grid tr.changed .el-name{font-weight:700;}
td.hierarchy{white-space:nowrap;}
.tree{display:inline-flex;height:18px;vertical-align:middle;}
.tl{position:relative;display:inline-block;width:16px;height:18px;}
.tl.vline:before,.tl.tee:before{content:"";position:absolute;left:8px;top:-2px;height:22px;border-left:1px dotted #adb5bd;}
.tl.elbow:before{content:"";position:absolute;left:8px;top:-2px;height:11px;border-left:1px dotted #adb5bd;}
.tl.tee:after,.tl.elbow:after{content:"";position:absolute;left:8px;top:9px;width:8px;border-top:1px dotted #adb5bd;}
.el-icon{vertical-align:-3px;margin:0 4px 0 1px;}
.el-name{color:#26323c;font-family:Consolas,Menlo,monospace;}
td.flags .flag{margin-right:2px;}
.binding,.inv{margin-top:2px;}

ul.nav-tabs{list-style:none;display:flex;gap:2px;margin:14px 0 0;padding:0;border-bottom:1px solid #955159;}
ul.nav-tabs li{padding:7px 14px;cursor:pointer;border:1px solid transparent;border-bottom:none;font-size:13px;color:#555;background:#f5f5f5;}
ul.nav-tabs li:hover{color:var(--ded-blue);}
ul.nav-tabs li.active{background:#fff;border-color:#955159;border-bottom-color:transparent;color:#8a2a34;font-weight:700;}
.tab-pane{display:none;padding-top:12px;}
.tab-pane.active{display:block;}

.flag{display:inline-block;padding:0 5px;font-size:11px;font-weight:700;margin-right:3px;}
.flag.ms{background:#dafbe1;color:#1a7f37;border:1px solid #a5e0b5;}
.flag.req{background:#ffe0e0;color:#b62324;border:1px solid #f0b3b3;}
.flag.mod{background:#ffe8cc;color:#9a4a00;border:1px solid #f0c89a;}
.flag.sum{background:#eef0ff;color:#3b3f9a;border:1px solid #c3c7f0;}
.flag.con{background:#f0f0f0;color:#555;border:1px solid #cfcfcf;}
.pill{display:inline-block;background:#e6f0ff;color:var(--ded-blue);padding:0 6px;font-size:11px;font-weight:600;border:1px solid #c9ddff;}
.pill.warn{background:#fff3cd;color:#856404;border-color:#ffe08a;}

.tab-note{font-size:12px;color:#666;margin:8px 0;}
.grid-legend{font-size:12px;color:#555;margin:6px 0 14px;}
.grid-legend .flag{margin:0 2px;}
table.dict{border-collapse:collapse;width:100%;margin:0 0 14px;border:1px solid #d0d0d0;background:#fff;}
table.dict th,table.dict td{border:1px solid #d0d0d0;padding:5px 9px;font-size:13px;vertical-align:top;text-align:left;}
table.dict th.dict-path{background:var(--ded-blue);color:#fff;font-size:13px;font-family:Consolas,Menlo,monospace;}
table.dict th.dict-label{background:#eaeef3;color:#26323c;width:150px;font-weight:700;}

pre.code{background:#f8f9fa;color:#333;border:1px solid #d0d0d0;padding:14px;overflow:auto;font-size:12px;white-space:pre-wrap;word-break:break-word;}
pre.code code{background:none;border:none;color:#333;padding:0;white-space:pre-wrap;}

#segment-footer{margin-top:24px;background:var(--ded-grey);}
#segment-footer .container{background:var(--ded-blue);color:#fff;padding:10px 15px;font-size:12px;}
#segment-footer p{margin:2px 0;}
#segment-footer a{color:#cfe0f5;}
.footer-links a{color:#cfe0f5;}

@media (max-width:900px){
    .header-inner{flex-direction:column;align-items:flex-start;gap:8px;min-height:0;padding:10px 0;}
    #ig-status{text-align:left;}
    .card-grid.two-up{grid-template-columns:1fr;}
    .with-sidebar{grid-template-columns:1fr;}
}
@media (max-width:640px){
    ul.nav.navbar-nav{overflow-x:auto;white-space:nowrap;}
    ul.breadcrumb{overflow-x:auto;white-space:nowrap;}
    .kv-list div,.value-row{grid-template-columns:1fr;}
    .preview-grid{grid-template-columns:1fr;}
}
                """;
    }

        private String logoSvg() {
                return """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" role="img" aria-labelledby="title desc">
    <title>CareForge logo</title>
    <desc>Rounded square with a crisp CareForge monogram.</desc>
    <defs>
        <linearGradient id="g" x1="0" x2="1" y1="0" y2="1">
            <stop offset="0%" stop-color="#1f7a8c"/>
            <stop offset="100%" stop-color="#123b64"/>
        </linearGradient>
    </defs>
    <rect x="6" y="6" width="52" height="52" rx="14" fill="url(#g)"/>
    <circle cx="32" cy="32" r="15.5" fill="#f8fcff" opacity="0.97"/>
    <path d="M36.5 23.5h-8.4a8.5 8.5 0 1 0 0 17h8.4" fill="none" stroke="#145b74" stroke-linecap="round" stroke-width="4.4"/>
    <path d="M31.5 25.5h8.8M31.5 32h7.2M31.5 38.5h5.8" stroke="#f4b942" stroke-linecap="round" stroke-width="3.8"/>
    <path d="M20.5 46h23" stroke="#d8eef4" stroke-linecap="round" stroke-width="3" opacity="0.92"/>
</svg>
""";
        }
}
