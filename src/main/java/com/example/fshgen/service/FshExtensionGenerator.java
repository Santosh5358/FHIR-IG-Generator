package com.example.fshgen.service;

import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.r4.model.CanonicalType;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Generates FSH {@code Extension} definitions.
 *
 * <ul>
 *   <li>{@link #generateFromDefinition(StructureDefinition)} – when the supplied
 *       StructureDefinition is itself an Extension.</li>
 *   <li>{@link #generateStub(String, String)} – a self-contained placeholder for an
 *       extension that a profile references by canonical URL but does not define inline.</li>
 * </ul>
 */
@Service
public class FshExtensionGenerator {

    public String generateFromDefinition(StructureDefinition sd) {
        String name = StringUtils.hasText(sd.getName()) ? FshUtils.toName(sd.getName())
                : FshUtils.toName(sd.getIdElement().getIdPart());

        StringBuilder sb = new StringBuilder();
        sb.append("Extension: ").append(name).append('\n');
        sb.append("Id: ").append(sd.getIdElement().getIdPart()).append('\n');
        if (StringUtils.hasText(sd.getTitle())) {
            sb.append("Title: ").append(FshUtils.quoted(sd.getTitle())).append('\n');
        }
        if (StringUtils.hasText(sd.getDescription())) {
            sb.append("Description: ").append(FshUtils.quotedMultiline(sd.getDescription())).append('\n');
        }
        sb.append('\n');

        for (ElementDefinition e : sd.getDifferential().getElement()) {
            String path = e.getPath();
            if (path == null || "Extension".equals(path)) {
                continue;
            }
            String rel = path.startsWith("Extension.") ? path.substring("Extension.".length()) : path;

            if (e.hasMin() || e.hasMax()) {
                String min = e.hasMin() ? String.valueOf(e.getMin()) : "";
                String max = e.hasMax() ? e.getMax() : "";
                sb.append("* ").append(rel).append(' ').append(min).append("..").append(max).append('\n');
            }
            if (!e.getType().isEmpty() && rel.endsWith("value[x]")) {
                StringBuilder only = new StringBuilder();
                List<ElementDefinition.TypeRefComponent> types = e.getType();
                for (int i = 0; i < types.size(); i++) {
                    if (i > 0) {
                        only.append(" or ");
                    }
                    only.append(types.get(i).getCode());
                }
                sb.append("* ").append(rel).append(" only ").append(only).append('\n');
            }
            if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
                String strength = e.getBinding().getStrength() != null
                        ? e.getBinding().getStrength().toCode() : "required";
                sb.append("* ").append(rel).append(" from ").append(e.getBinding().getValueSet())
                        .append(" (").append(strength).append(")\n");
            }
        }
        return sb.toString();
    }

    /**
     * Produces a minimal, self-contained Extension placeholder for a referenced canonical URL.
     * This keeps the generated IG internally resolvable when the source profile only references
     * an extension by URL.
     */
    public String generateStub(String url, String contextType) {
        String id = FshUtils.lastUrlSegment(url);
        String name = FshUtils.toName(id);
        StringBuilder sb = new StringBuilder();
        sb.append("Extension: ").append(name).append('\n');
        sb.append("Id: ").append(id).append('\n');
        sb.append("Title: ").append(FshUtils.quoted(titleFromId(id))).append('\n');
        sb.append("Description: ").append(FshUtils.quoted(
                "Auto-generated placeholder for extension referenced at " + url
                        + ". Replace the value[x] constraint with the real definition.")).append('\n');
        if (StringUtils.hasText(contextType)) {
            sb.append("Context: ").append(contextType).append('\n');
        }
        sb.append('\n');
        sb.append("* value[x] only string\n");
        return sb.toString();
    }

    public String idFromUrl(String url) {
        return FshUtils.lastUrlSegment(url);
    }

    private String titleFromId(String id) {
        String cleaned = id.replace("Extension-", "").replace('-', ' ');
        return cleaned.isBlank() ? id : cleaned;
    }

    /** Convenience accessor used by callers iterating canonical types. */
    public String value(CanonicalType type) {
        return type != null ? type.getValue() : null;
    }
}
