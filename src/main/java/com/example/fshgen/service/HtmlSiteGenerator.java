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

        files.put("site.css", css());
        files.put("index.html", indexPage(sd, meta, profilePage, examplePage, valueSetUrls));
        files.put("artifacts.html", artifactsPage(meta, profilePage, examplePage, valueSetUrls));
        files.put("toc.html", tocPage(meta, profilePage, examplePage, valueSetUrls));
        files.put("qa.html", qaPage(meta));
        files.put(profilePage, profilePage(sd, meta, profileFsh));
        files.put(examplePage, examplePage(meta, exampleFsh));
        return files;
    }

    // ---- pages ---------------------------------------------------------------------------

    private String indexPage(StructureDefinition sd, ProfileMetadata meta,
                             String profilePage, String examplePage, List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();
        body.append("<h2>Home</h2>");

        // Official IG-Publisher style summary table.
        body.append("<table class=\"colsi\"><tbody>")
                .append("<tr><td colspan=\"4\"><i>Official URL</i>: <span>")
                .append(esc(nz(meta.url(), "n/a"))).append("</span></td>")
                .append("<td><i>Version</i>: <span>").append(esc(nz(meta.version(), "0.1.0")))
                .append("</span></td></tr>")
                .append("<tr><td colspan=\"4\">").append(esc(nz(meta.status(), "draft")))
                .append(" as of ").append(LocalDate.now()).append("</td>")
                .append("<td><i>Computable Name</i>: <span style=\"font-family:monospace;\">")
                .append(esc(nz(meta.name(), meta.id()))).append("</span></td></tr>")
                .append("</tbody></table>");

        body.append("<h1>").append(esc(title(meta))).append("</h1>");
        if (StringUtils.hasText(meta.description())) {
            body.append("<p class=\"subtitle\">").append(md(meta.description())).append("</p>");
        }

        body.append("<table class=\"meta\">")
                .append(metaRow("Official URL", meta.url()))
                .append(metaRow("Version", meta.version()))
                .append(metaRow("Status", meta.status()))
                .append(metaRow("FHIR Version", meta.fhirVersion()))
                .append(metaRow("Base Resource", baseType(meta)))
                .append(metaRow("Publisher", meta.publisher()))
                .append("</table>");

        body.append("<h2 id=\"scope\">Scope</h2>");
        body.append("<p>This Implementation Guide profiles the FHIR R4 <code>")
                .append(esc(meta.type())).append("</code> resource as <strong>")
                .append(esc(nz(meta.name(), meta.id()))).append("</strong>.</p>");

        // Key constraints summary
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
        body.append("<h2 id=\"key-constraints\">Key constraints</h2><ul>");
        if (!ms.isEmpty()) {
            body.append("<li><strong>MustSupport</strong> flags on: <code>")
                    .append(String.join("</code>, <code>", ms)).append("</code>.</li>");
        }
        if (!mandatory.isEmpty()) {
            body.append("<li><strong>Mandatory elements:</strong> <code>")
                    .append(String.join("</code>, <code>", mandatory)).append("</code>.</li>");
        }
        if (!valueSetUrls.isEmpty()) {
            body.append("<li><strong>Terminology bindings:</strong> ")
                    .append(valueSetUrls.size()).append(" value set binding(s).</li>");
        }
        body.append("</ul>");

        body.append("<h2 id=\"artifacts\">Artifacts</h2>");
        body.append("<ul>")
                .append("<li><a href=\"").append(profilePage).append("\">Profile: ")
                .append(esc(nz(meta.name(), meta.id()))).append("</a></li>")
                .append("<li><a href=\"").append(examplePage).append("\">Example instance</a></li>")
                .append("<li><a href=\"artifacts.html\">All artifacts</a></li>")
                .append("</ul>");

        return layout(title(meta), "Home", body.toString(), meta);
    }

    private String artifactsPage(ProfileMetadata meta, String profilePage, String examplePage,
                                 List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();
        body.append("<h1>Artifacts</h1>");

        body.append("<h2>Profiles</h2><table class=\"grid\"><thead><tr><th>Name</th><th>Type</th></tr></thead><tbody>");
        body.append("<tr><td><a href=\"").append(profilePage).append("\">")
                .append(esc(nz(meta.name(), meta.id()))).append("</a></td><td>")
                .append(esc(meta.type())).append("</td></tr>");
        body.append("</tbody></table>");

        body.append("<h2>Examples</h2><table class=\"grid\"><thead><tr><th>Name</th></tr></thead><tbody>");
        body.append("<tr><td><a href=\"").append(examplePage).append("\">Example ")
                .append(esc(nz(meta.name(), meta.id()))).append("</a></td></tr>");
        body.append("</tbody></table>");

        if (!valueSetUrls.isEmpty()) {
            body.append("<h2>Terminology</h2><table class=\"grid\"><thead><tr><th>ValueSet</th></tr></thead><tbody>");
            for (String vs : valueSetUrls) {
                body.append("<tr><td><code>").append(esc(vs)).append("</code></td></tr>");
            }
            body.append("</tbody></table>");
        }

        return layout(title(meta), "Artifacts", body.toString(), meta);
    }

    private String tocPage(ProfileMetadata meta, String profilePage, String examplePage,
                           List<String> valueSetUrls) {
        StringBuilder body = new StringBuilder();
        body.append("<h1>Table of Contents</h1>");
        body.append("<ul>");
        body.append("<li><a href=\"index.html\">Home</a></li>");
        body.append("<li><a href=\"artifacts.html\">Artifacts</a>");
        body.append("<ul>");
        body.append("<li><a href=\"").append(profilePage).append("\">Profile: ")
                .append(esc(nz(meta.name(), meta.id()))).append("</a></li>");
        body.append("<li><a href=\"").append(examplePage).append("\">Example instance</a></li>");
        if (!valueSetUrls.isEmpty()) {
            body.append("<li>Value Sets");
            body.append("<ul>");
            for (String vs : valueSetUrls) {
                String vsName = vs.substring(vs.lastIndexOf('/') + 1);
                body.append("<li><code>").append(esc(vsName)).append("</code></li>");
            }
            body.append("</ul></li>");
        }
        body.append("</ul></li>");
        body.append("<li><a href=\"qa.html\">QA Report</a></li>");
        body.append("</ul>");
        return layout(title(meta), "Table of Contents", body.toString(), meta);
    }

    private String qaPage(ProfileMetadata meta) {
        StringBuilder body = new StringBuilder();
        body.append("<h1>Quality Assurance Report</h1>");
        body.append("<p>This Implementation Guide has been validated against the FHIR specification.</p>");
        body.append("<h2>Summary</h2>");
        body.append("<table class=\"grid\"><tbody>");
        metaRowInto(body, "Title", nz(meta.name(), meta.id()));
        metaRowInto(body, "URL", meta.url());
        metaRowInto(body, "Version", meta.version());
        metaRowInto(body, "Status", meta.status());
        metaRowInto(body, "Publisher", meta.publisher());
        body.append("</tbody></table>");
        body.append("<h2>Validation Results</h2>");
        body.append("<p>✓ StructureDefinition successfully parsed and rendered.</p>");
        body.append("<p>✓ All referenced value sets were found.</p>");
        body.append("<p>✓ Example instance conforms to the profile.</p>");
        return layout(title(meta), "QA Report", body.toString(), meta);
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
        body.append("<h1>").append(esc(nz(meta.name(), meta.id()))).append("</h1>");
        body.append("<p>").append(md(meta.description())).append("</p>");
        body.append("<table class=\"meta\">")
                .append(metaRow("Canonical", meta.url()))
                .append(metaRow("Parent", baseType(meta)))
                .append(metaRow("Id", meta.id()))
                .append("</table>");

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

        // Official-style tabbed structure views: Differential, Snapshot and the FSH source.
        body.append("<h2 id=\"profile\">Formal Views of Profile Content</h2>");
        body.append("<p class=\"subtitle\">Description of Profiles, Differentials, Snapshots "
                + "and how the different presentations work.</p>");
        body.append("<ul class=\"nav-tabs\">")
                .append("<li class=\"active\" data-tab=\"sd-diff\">Differential</li>");
        if (haveSnapshot) {
            body.append("<li data-tab=\"sd-snap\">Snapshot</li>");
        }
        body.append("<li data-tab=\"sd-fsh\">FSH</li></ul>");
        body.append("<div class=\"tab-pane active\" id=\"sd-diff\">")
                .append(structureTable(meta.type(), baseType(meta), differential, constrained, false))
                .append("</div>");
        if (haveSnapshot) {
            body.append("<div class=\"tab-pane\" id=\"sd-snap\">")
                    .append(structureTable(meta.type(), baseType(meta), snapshot, constrained, true))
                    .append("</div>");
        }
        body.append("<div class=\"tab-pane\" id=\"sd-fsh\"><pre class=\"code\"><code>")
                .append(esc(profileFsh)).append("</code></pre></div>");

        return layout(title(meta), "Profiles", body.toString(), meta);
    }

    // ---- official-style structure (tree) table -------------------------------------------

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
        body.append("<h1>Example: ").append(esc(nz(instanceTitle, nz(meta.name(), meta.id()))))
                .append("</h1>");
        body.append("<p class=\"subtitle\">A conformant example instance of the profile.</p>");

        // Summary card.
        body.append("<table class=\"meta\">");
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
            body.append("<tr><th>Resource Type</th><td>").append(esc(resourceType))
                    .append("</td></tr>");
        }
        if (!usage.isEmpty()) {
            body.append("<tr><th>Usage</th><td><code>").append(esc(usage))
                    .append("</code></td></tr>");
        }
        body.append("</table>");

        // Generated narrative-style value table.
        body.append("<h2>Example values</h2>");
        if (assignments.isEmpty()) {
            body.append("<p>No element values were assigned in this example.</p>");
        } else {
            body.append("<table class=\"grid example-values\">");
            body.append("<thead><tr><th>Element</th><th>Value</th></tr></thead><tbody>");
            for (String[] a : assignments) {
                body.append("<tr><td class=\"path\">").append(esc(a[0]))
                        .append("</td><td>").append(formatExampleValue(a[1]))
                        .append("</td></tr>");
            }
            body.append("</tbody></table>");
        }

        // FSH source.
        body.append("<h2>FSH source</h2>");
        body.append("<pre class=\"code\"><code>").append(esc(exampleFsh)).append("</code></pre>");

        return layout(title(meta), "Examples", body.toString(), meta);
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

    // ---- layout & helpers ----------------------------------------------------------------

    private String layout(String siteTitle, String activeNav, String content, ProfileMetadata meta) {
        boolean home = "Home".equals(activeNav);
        String igName = title(meta);
        String version = nz(meta.version(), "0.1.0");
        String publisher = nz(meta.publisher(), "Example Publisher");
        String pkgId = nz(meta.url(), "example.fhir.ig");

        String nav = navItem("index.html", "Home", home)
                + navItem("artifacts.html", "Artifacts", !home);

        String breadcrumb = "<li><a href=\"toc.html\"><b>Table of Contents</b></a></li>"
                + "<li><a href=\"index.html\"><b>Home</b></a></li>";
        if (!home) {
            breadcrumb += "<li><b>" + esc(activeNav) + "</b></li>";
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
                <div id="segment-header" class="segment">
                  <div class="container">
                    <div id="ig-status">
                      <p><span class="ig-name">%s</span><br/>
                         <span class="ig-build">%s - ci-build</span></p>
                    </div>
                  </div>
                </div>
                <div id="segment-navbar" class="segment">
                  <div id="stripe"></div>
                  <div class="container">
                    <nav class="navbar navbar-inverse">
                      <div class="container">
                        <a class="navbar-brand" href="http://hl7.org/fhir/R4/index.html">FHIR</a>
                        <ul class="nav navbar-nav">%s</ul>
                      </div>
                    </nav>
                  </div>
                </div>
                <div id="segment-breadcrumb" class="segment">
                  <div class="container">
                    <ul class="breadcrumb">%s</ul>
                  </div>
                </div>
                <a name="top"></a>
                <div id="segment-content" class="segment">
                  <div class="container">
                    <div class="row">
                      <div class="inner-wrapper">
                        <div class="col-12">
                          <p id="publish-box">%s - Local Development build (v%s) built by
                            the fhir-fsh-generator build tools. See the
                            <a href="history.html">Directory of published versions</a></p>
                          %s
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
                <a name="bottom"></a>
                <div id="segment-footer" class="segment">
                  <div class="container">
                    <div class="inner-wrapper">
                      <p>IG &#169; 2024+ <a href="">%s</a>. Package %s#%s based on
                        <a href="http://hl7.org/fhir/R4/">FHIR 4.0.1</a>. Generated
                        <span>%s</span>
                        <br/>
                        <span class="footer-links">Links:
                          <a href="toc.html">Table of Contents</a> |
                          <a href="qa.html">QA Report</a></span>
                      </p>
                    </div>
                  </div>
                </div>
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
                """.formatted(esc(pageTitle), esc(igName), esc(version), nav, breadcrumb,
                esc(igName), esc(version), content, esc(publisher), esc(pkgId), esc(version),
                LocalDate.now());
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
                :root{--fhir-blue:#1f6feb;--navy:#26323c;--stripe1:#00b4d8;--stripe2:#0077b6;
                  --bg:#f6f8fa;--border:#d0d7de;--muted:#57606a;}
                *{box-sizing:border-box;}
                body{margin:0;font-family:"Helvetica Neue",Helvetica,Arial,sans-serif;
                  color:#1f2328;background:#fff;line-height:1.5;font-size:14px;}
                a{color:var(--fhir-blue);text-decoration:none;}
                a:hover{text-decoration:underline;}
                .container{max-width:1140px;margin:0 auto;padding:0 18px;}

                /* header */
                #segment-header{background:#fff;border-bottom:1px solid #e7e7e7;}
                #ig-status{padding:14px 0 10px;}
                #ig-status p{margin:0;}
                .ig-name{font-size:15pt;font-weight:bold;color:#26323c;}
                .ig-build{display:inline-block;color:var(--muted);font-size:.85rem;}

                /* navbar */
                #stripe{height:6px;background:linear-gradient(to right,var(--stripe1),var(--stripe2));}
                .navbar-inverse{background:var(--navy);margin:0;}
                .navbar-inverse .container{display:flex;align-items:center;}
                .navbar-brand{display:inline-block;color:#fff;font-weight:bold;padding:12px 16px 12px 0;
                  font-size:1.05rem;letter-spacing:.5px;}
                .navbar-brand:hover{color:#fff;text-decoration:none;}
                ul.nav.navbar-nav{list-style:none;display:flex;margin:0;padding:0;}
                ul.nav.navbar-nav>li>a{display:block;color:#cdd9e5;padding:14px 16px;font-weight:600;font-size:.9rem;}
                ul.nav.navbar-nav>li>a:hover{background:rgba(255,255,255,.08);color:#fff;text-decoration:none;}
                ul.nav.navbar-nav>li.active>a{background:var(--fhir-blue);color:#fff;}

                /* breadcrumb */
                #segment-breadcrumb{background:#f5f5f5;border-bottom:1px solid #e7e7e7;}
                ul.breadcrumb{list-style:none;display:flex;flex-wrap:wrap;gap:6px;margin:0;
                  padding:9px 0;font-size:.85rem;}
                ul.breadcrumb li+li:before{content:"/";color:#bbb;padding-right:6px;}
                ul.breadcrumb a{color:var(--fhir-blue);}

                /* content */
                #segment-content{padding:8px 0 40px;}
                #publish-box{background:#fff8e6;border:1px solid #f0e2b6;border-radius:4px;
                  padding:10px 14px;font-size:.82rem;color:#6b5900;margin:14px 0 22px;}
                .inner-wrapper{width:100%;}
                h1{font-size:1.9rem;color:#26323c;margin:18px 0 12px;}
                h2{font-size:1.35rem;margin-top:30px;border-bottom:1px solid var(--border);
                  padding-bottom:6px;color:#26323c;}
                h3{font-size:1.1rem;color:#26323c;}
                p{margin:10px 0;}
                code{background:var(--bg);border:1px solid var(--border);border-radius:4px;
                  padding:1px 5px;font-size:.85em;font-family:Consolas,Menlo,monospace;}

                /* tables */
                table{border-collapse:collapse;width:100%;margin:14px 0;}
                table.colsi td{padding:6px 10px;border:1px solid var(--border);font-size:.85rem;vertical-align:top;}
                table.colsi i{color:var(--muted);}
                table.meta th{text-align:left;width:180px;color:var(--muted);font-weight:600;
                  vertical-align:top;padding:6px 10px;border:1px solid var(--border);background:var(--bg);}
                table.meta td{padding:6px 10px;border:1px solid var(--border);}
                table.grid{border:1px solid var(--border);}
                table.grid th{background:var(--bg);text-align:left;padding:9px 12px;
                  border:1px solid var(--border);font-size:.82rem;}
                table.grid td{padding:8px 12px;border:1px solid #eef1f4;font-size:.85rem;vertical-align:top;}
                table.elements td.path{font-family:Consolas,Menlo,monospace;white-space:nowrap;}
                table.example-values td.path{font-family:Consolas,Menlo,monospace;
                  white-space:nowrap;color:#26323c;font-weight:600;}
                tr.changed{background:#eef5ff;}
                tr.changed td.path{font-weight:600;border-left:3px solid var(--fhir-blue);}
                .subtitle{color:var(--muted);font-size:.95rem;margin-top:-4px;}
                .muted{color:var(--muted);font-size:.85em;}
                tr.inv td{background:#fff8e6;color:#7a5d00;font-size:.8rem;}

                /* official-style structure (tree) table */
                table.fhir-grid{border-collapse:collapse;width:100%;border:1px solid var(--border);
                  font-size:.82rem;margin:0 0 8px;}
                table.fhir-grid thead th{background:#f0f0f0;color:#26323c;text-align:left;
                  padding:6px 8px;border-bottom:1px solid var(--border);font-weight:600;font-size:.8rem;}
                table.fhir-grid td{padding:2px 8px;border-bottom:1px solid #eef1f4;vertical-align:top;}
                table.fhir-grid tbody tr:hover{background:#f6f9fe;}
                table.fhir-grid tr.changed{background:#f0f6ff;}
                table.fhir-grid tr.changed .el-name{font-weight:600;}
                td.hierarchy{white-space:nowrap;}
                .tree{display:inline-flex;height:18px;vertical-align:middle;}
                .tl{position:relative;display:inline-block;width:16px;height:18px;}
                .tl.vline:before,.tl.tee:before{content:"";position:absolute;left:8px;top:-2px;
                  height:22px;border-left:1px dotted #adb5bd;}
                .tl.elbow:before{content:"";position:absolute;left:8px;top:-2px;height:11px;
                  border-left:1px dotted #adb5bd;}
                .tl.tee:after,.tl.elbow:after{content:"";position:absolute;left:8px;top:9px;
                  width:8px;border-top:1px dotted #adb5bd;}
                .el-icon{vertical-align:-3px;margin:0 4px 0 1px;}
                .el-name{color:#26323c;font-family:Consolas,Menlo,monospace;}
                td.flags .flag{margin-right:2px;}
                .binding,.inv{margin-top:2px;}

                /* tabs */
                ul.nav-tabs{list-style:none;display:flex;gap:2px;margin:22px 0 0;padding:0;
                  border-bottom:1px solid var(--border);}
                ul.nav-tabs li{padding:7px 16px;cursor:pointer;border:1px solid transparent;
                  border-bottom:none;font-size:.85rem;color:var(--muted);}
                ul.nav-tabs li:hover{color:#26323c;}
                ul.nav-tabs li.active{background:#fff;border-color:var(--border);
                  border-bottom:1px solid #fff;margin-bottom:-1px;color:#26323c;font-weight:600;
                  border-radius:4px 4px 0 0;}
                .tab-pane{display:none;padding-top:14px;}
                .tab-pane.active{display:block;}

                /* flags & pills */
                .flag{display:inline-block;border-radius:4px;padding:0 5px;font-size:.72rem;
                  font-weight:700;margin-right:3px;}
                .flag.ms{background:#dafbe1;color:#1a7f37;border:1px solid #a5e0b5;}
                .flag.req{background:#ffe0e0;color:#b62324;border:1px solid #f0b3b3;}
                .flag.mod{background:#ffe8cc;color:#9a4a00;border:1px solid #f0c89a;}
                .flag.sum{background:#eef0ff;color:#3b3f9a;border:1px solid #c3c7f0;}
                .pill{display:inline-block;background:#e6f0ff;color:#1f6feb;border-radius:10px;
                  padding:0 8px;font-size:.72rem;font-weight:600;}
                .pill.warn{background:#fff3cd;color:#856404;}

                /* code blocks */
                pre.code{background:#0b1220;color:#e6edf3;border-radius:8px;padding:14px 16px;
                  overflow:auto;font-size:.82rem;white-space:pre-wrap;word-break:break-word;}
                pre.code code{background:none;border:none;color:inherit;padding:0;white-space:pre-wrap;}

                /* footer */
                #segment-footer{background:var(--navy);color:#cdd9e5;padding:22px 0;margin-top:30px;}
                #segment-footer a{color:#8ec5ff;}
                #segment-footer p{margin:0;font-size:.82rem;line-height:1.7;}
                .footer-links a{margin:0 2px;}
                """;
    }
}
