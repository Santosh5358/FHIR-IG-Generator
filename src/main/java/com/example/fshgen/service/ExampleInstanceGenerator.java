package com.example.fshgen.service;

import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.r4.model.CanonicalType;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates a best-effort FSH {@code Instance} (example) for a profile.
 *
 * <p>Because the differential only describes constraints (not the full base resource), the example
 * is a starting point: it sets fixed values and populates mandatory / must-support elements whose
 * type can be inferred from the differential with type-appropriate placeholders.</p>
 */
@Service
public class ExampleInstanceGenerator {

    public String generate(StructureDefinition sd) {
        String type = sd.getType();
        String profileName = StringUtils.hasText(sd.getName())
                ? FshUtils.toName(sd.getName())
                : FshUtils.toName(sd.getIdElement().getIdPart());
        String instanceId = "example-" + sd.getIdElement().getIdPart();

        // De-duplicate assignments by FSH path.
        Map<String, String> assignments = new LinkedHashMap<>();

        for (ElementDefinition e : sd.getDifferential().getElement()) {
            String path = e.getPath();
            if (path == null || path.equals(type)) {
                continue;
            }
            String rel = path.substring(type.length() + 1);
            if (rel.startsWith("extension") || rel.startsWith("modifierExtension")) {
                continue;
            }

            // Always honour fixed/pattern values.
            if (e.hasFixed() && e.getFixed().isPrimitive()) {
                assignments.put(rel, formatPrimitive(e.getFixed()));
                continue;
            }

            boolean required = e.hasMin() && e.getMin() >= 1;
            boolean mustSupport = e.getMustSupport();
            if (!required && !mustSupport) {
                continue;
            }

            // Only emit for top-level elements or the common identifier sub-fields to keep it valid.
            boolean topLevel = !rel.contains(".");
            boolean knownNested = rel.equals("identifier.system") || rel.equals("identifier.value");
            if (!topLevel && !knownNested) {
                continue;
            }

            String value = placeholderFor(rel, e);
            if (value != null) {
                assignments.put(normalisePath(rel, e), value);
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Instance: ").append(instanceId).append('\n');
        sb.append("InstanceOf: ").append(profileName).append('\n');
        sb.append("Title: ").append(FshUtils.quoted("Example "
                + (StringUtils.hasText(sd.getTitle()) ? sd.getTitle() : profileName))).append('\n');
        sb.append("Usage: #example\n");
        if (assignments.isEmpty()) {
            sb.append("// Populate this example with the elements required by ").append(profileName).append('\n');
        }
        for (Map.Entry<String, String> entry : assignments.entrySet()) {
            sb.append("* ").append(entry.getKey()).append(" = ").append(entry.getValue()).append('\n');
        }
        return sb.toString();
    }

    private String normalisePath(String rel, ElementDefinition e) {
        if (rel.endsWith("[x]")) {
            String typeCode = firstTypeCode(e);
            if (typeCode != null) {
                String base = rel.substring(0, rel.length() - 3);
                return base + Character.toUpperCase(typeCode.charAt(0)) + typeCode.substring(1);
            }
        }
        return rel;
    }

    private String placeholderFor(String rel, ElementDefinition e) {
        String typeCode = firstTypeCode(e);
        boolean bound = e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet());

        if (typeCode == null) {
            // Infer from the element name for well-known FHIR fields.
            if (rel.equals("status")) {
                return "#active";
            }
            if (rel.equals("subject") || rel.equals("patient")) {
                return "Reference(Patient/example)";
            }
            if (rel.equals("identifier.system")) {
                return FshUtils.quoted("https://example.org/fhir/identifiers");
            }
            if (rel.equals("identifier.value")) {
                return FshUtils.quoted("EXAMPLE-12345");
            }
            if (bound) {
                return ValueSetCodeSystemGenerator.EXAMPLE_CODE_SYSTEM_NAME + "#"
                        + ValueSetCodeSystemGenerator.EXAMPLE_CODE + " \"Example code\"";
            }
            return null;
        }

        return switch (typeCode) {
            case "code" -> bound ? "#example-code" : "#example";
            case "string", "markdown", "id" -> FshUtils.quoted("Example " + rel);
            case "boolean" -> "true";
            case "integer", "positiveInt", "unsignedInt" -> "1";
            case "decimal" -> "1.0";
            case "uri", "url", "canonical" -> FshUtils.quoted("https://example.org/fhir");
            case "date" -> FshUtils.quoted("2024-01-01");
            case "dateTime", "instant" -> FshUtils.quoted("2024-01-01T00:00:00+00:00");
            case "CodeableConcept" -> ValueSetCodeSystemGenerator.EXAMPLE_CODE_SYSTEM_NAME + "#"
                    + ValueSetCodeSystemGenerator.EXAMPLE_CODE + " \"Example code\"";
            case "Reference" -> "Reference(" + referenceTarget(e) + ")";
            default -> null;
        };
    }

    private String referenceTarget(ElementDefinition e) {
        for (ElementDefinition.TypeRefComponent t : e.getType()) {
            if ("Reference".equals(t.getCode()) && !t.getTargetProfile().isEmpty()) {
                CanonicalType target = t.getTargetProfile().get(0);
                return FshUtils.lastUrlSegment(target.getValue()) + "/example";
            }
        }
        return "Resource/example";
    }

    private String firstTypeCode(ElementDefinition e) {
        return e.getType().isEmpty() ? null : e.getType().get(0).getCode();
    }

    private String formatPrimitive(org.hl7.fhir.r4.model.Type value) {
        if (value instanceof org.hl7.fhir.r4.model.CodeType code) {
            return "#" + code.getValue();
        }
        if (value instanceof org.hl7.fhir.r4.model.BooleanType b) {
            return b.getValueAsString();
        }
        return FshUtils.quoted(value.primitiveValue());
    }
}
