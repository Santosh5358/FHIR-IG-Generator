package com.example.fshgen.service;

import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.r4.model.CanonicalType;
import org.hl7.fhir.r4.model.CodeType;
import org.hl7.fhir.r4.model.DecimalType;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.IntegerType;
import org.hl7.fhir.r4.model.PrimitiveType;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.hl7.fhir.r4.model.Type;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates a FSH {@code Profile} definition (plus any {@code Invariant} definitions it
 * references) from a constraint {@code StructureDefinition}.
 *
 * <p>Preserved from the differential: cardinalities, must-support flags, value-set bindings,
 * type/reference narrowing, fixed/pattern values, extension slicing and invariants.</p>
 */
@Service
public class FshProfileGenerator {

    /** FSH text for a profile together with the invariant keys it references. */
    public record ProfileResult(String fsh, List<InvariantDef> invariants) {
    }

    public record InvariantDef(String key, String human, String severity, String expression, String xpath) {
    }

    public ProfileResult generate(StructureDefinition sd) {
        String type = sd.getType();
        String name = StringUtils.hasText(sd.getName()) ? FshUtils.toName(sd.getName())
                : FshUtils.toName(sd.getIdElement().getIdPart());

        StringBuilder sb = new StringBuilder();
        sb.append("Profile: ").append(name).append('\n');
        sb.append("Parent: ").append(FshUtils.parentFor(sd.getBaseDefinition(), type)).append('\n');
        sb.append("Id: ").append(sd.getIdElement().getIdPart()).append('\n');
        if (StringUtils.hasText(sd.getTitle())) {
            sb.append("Title: ").append(FshUtils.quoted(sd.getTitle())).append('\n');
        }
        if (StringUtils.hasText(sd.getDescription())) {
            sb.append("Description: ").append(FshUtils.quotedMultiline(sd.getDescription())).append('\n');
        }
        sb.append('\n');

        List<ElementDefinition> elements = sd.getDifferential().getElement();
        Map<String, InvariantDef> invariants = new LinkedHashMap<>();

        // 1. Emit extension/modifierExtension slice "contains" blocks first.
        emitExtensionContains(sb, type, elements, "extension");
        emitExtensionContains(sb, type, elements, "modifierExtension");

        // 2. Emit per-element constraint rules for everything else.
        for (ElementDefinition e : elements) {
            String path = e.getPath();
            if (path == null || path.equals(type)) {
                continue; // skip the root element
            }
            if (isExtensionSlice(e)) {
                emitExtensionSliceCaretRules(sb, type, e);
                continue;
            }
            emitElementRules(sb, type, e, invariants);
        }

        // 3. Emit invariant definitions referenced by this profile.
        for (InvariantDef inv : invariants.values()) {
            sb.append('\n');
            sb.append("Invariant: ").append(inv.key()).append('\n');
            sb.append("Description: ").append(FshUtils.quotedMultiline(inv.human())).append('\n');
            sb.append("Severity: #").append(inv.severity()).append('\n');
            if (StringUtils.hasText(inv.expression())) {
                sb.append("Expression: ").append(FshUtils.quoted(inv.expression())).append('\n');
            }
            if (StringUtils.hasText(inv.xpath())) {
                sb.append("XPath: ").append(FshUtils.quoted(inv.xpath())).append('\n');
            }
        }

        return new ProfileResult(sb.toString(), new ArrayList<>(invariants.values()));
    }

    private void emitExtensionContains(StringBuilder sb, String type, List<ElementDefinition> elements,
                                       String extensionElement) {
        List<ElementDefinition> slices = new ArrayList<>();
        for (ElementDefinition e : elements) {
            if (isExtensionSlice(e) && e.getPath().endsWith("." + extensionElement)) {
                slices.add(e);
            }
        }
        if (slices.isEmpty()) {
            return;
        }
        String basePath = relativePath(type, slices.get(0).getPath());
        sb.append("* ").append(basePath).append(" contains\n");
        for (int i = 0; i < slices.size(); i++) {
            ElementDefinition e = slices.get(i);
            String profileUrl = extensionProfileUrl(e);
            sb.append("    ");
            if (StringUtils.hasText(profileUrl)) {
                sb.append(profileUrl).append(" named ");
            }
            sb.append(e.getSliceName()).append(' ').append(cardinality(e, "0..*"));
            sb.append(i < slices.size() - 1 ? " and\n" : "\n");
        }
        sb.append('\n');
    }

    private void emitExtensionSliceCaretRules(StringBuilder sb, String type, ElementDefinition e) {
        String basePath = relativePath(type, e.getPath());
        String ref = basePath + "[" + e.getSliceName() + "]";
        if (StringUtils.hasText(e.getShort())) {
            sb.append("* ").append(ref).append(" ^short = ").append(FshUtils.quoted(e.getShort())).append('\n');
        }
        if (e.getMustSupport()) {
            sb.append("* ").append(ref).append(" MS\n");
        }
    }

    private void emitElementRules(StringBuilder sb, String type, ElementDefinition e,
                                  Map<String, InvariantDef> invariants) {
        String path = relativePath(type, e.getPath());

        // Cardinality
        if (e.hasMin() || e.hasMax()) {
            sb.append("* ").append(path).append(' ').append(cardinality(e, null)).append('\n');
        }

        // Must support
        if (e.getMustSupport()) {
            sb.append("* ").append(path).append(" MS\n");
        }

        // Type / reference narrowing
        String onlyRule = onlyExpression(e);
        if (onlyRule != null) {
            sb.append("* ").append(path).append(" only ").append(onlyRule).append('\n');
        }

        // Binding
        if (e.hasBinding() && StringUtils.hasText(e.getBinding().getValueSet())) {
            String strength = e.getBinding().getStrength() != null
                    ? e.getBinding().getStrength().toCode() : "required";
            sb.append("* ").append(path).append(" from ")
                    .append(e.getBinding().getValueSet())
                    .append(" (").append(strength).append(")\n");
        }

        // Fixed / pattern value
        if (e.hasFixed() || e.hasPattern()) {
            Type value = e.hasFixed() ? e.getFixed() : e.getPattern();
            String fshValue = primitiveValue(value);
            if (fshValue != null) {
                sb.append("* ").append(path).append(" = ").append(fshValue).append('\n');
            }
        }

        // Short / definition documentation
        if (StringUtils.hasText(e.getShort())) {
            sb.append("* ").append(path).append(" ^short = ").append(FshUtils.quoted(e.getShort())).append('\n');
        }
        if (StringUtils.hasText(e.getDefinition())) {
            sb.append("* ").append(path).append(" ^definition = ")
                    .append(FshUtils.quotedMultiline(e.getDefinition())).append('\n');
        }

        // Slicing discriminator
        if (e.hasSlicing()) {
            emitSlicingRules(sb, path, e);
        }

        // Invariants
        for (ElementDefinition.ElementDefinitionConstraintComponent c : e.getConstraint()) {
            if (!StringUtils.hasText(c.getKey())) {
                continue;
            }
            sb.append("* ").append(path).append(" obeys ").append(c.getKey()).append('\n');
            invariants.computeIfAbsent(c.getKey(), k -> new InvariantDef(
                    c.getKey(),
                    StringUtils.hasText(c.getHuman()) ? c.getHuman() : c.getKey(),
                    c.getSeverity() != null ? c.getSeverity().toCode() : "error",
                    c.getExpression(),
                    c.getXpath()));
        }
    }

    private void emitSlicingRules(StringBuilder sb, String path, ElementDefinition e) {
        ElementDefinition.ElementDefinitionSlicingComponent slicing = e.getSlicing();
        List<ElementDefinition.ElementDefinitionSlicingDiscriminatorComponent> discs = slicing.getDiscriminator();
        for (int i = 0; i < discs.size(); i++) {
            ElementDefinition.ElementDefinitionSlicingDiscriminatorComponent d = discs.get(i);
            if (d.getType() != null) {
                sb.append("* ").append(path).append(" ^slicing.discriminator[").append(i)
                        .append("].type = #").append(d.getType().toCode()).append('\n');
            }
            if (StringUtils.hasText(d.getPath())) {
                sb.append("* ").append(path).append(" ^slicing.discriminator[").append(i)
                        .append("].path = ").append(FshUtils.quoted(d.getPath())).append('\n');
            }
        }
        if (slicing.getRules() != null) {
            sb.append("* ").append(path).append(" ^slicing.rules = #")
                    .append(slicing.getRules().toCode()).append('\n');
        }
        if (slicing.hasOrdered()) {
            sb.append("* ").append(path).append(" ^slicing.ordered = ")
                    .append(slicing.getOrdered()).append('\n');
        }
    }

    // ---- helpers -------------------------------------------------------------------------

    private boolean isExtensionSlice(ElementDefinition e) {
        String path = e.getPath();
        return path != null
                && (path.endsWith(".extension") || path.endsWith(".modifierExtension"))
                && StringUtils.hasText(e.getSliceName());
    }

    private String extensionProfileUrl(ElementDefinition e) {
        for (ElementDefinition.TypeRefComponent t : e.getType()) {
            if ("Extension".equals(t.getCode()) && !t.getProfile().isEmpty()) {
                return t.getProfile().get(0).getValue();
            }
        }
        return null;
    }

    private String onlyExpression(ElementDefinition e) {
        List<ElementDefinition.TypeRefComponent> types = e.getType();
        if (types.isEmpty()) {
            return null;
        }
        boolean hasProfileInfo = false;
        boolean isChoice = e.getPath() != null && e.getPath().endsWith("[x]");
        List<String> tokens = new ArrayList<>();
        for (ElementDefinition.TypeRefComponent t : types) {
            String code = t.getCode();
            if ("Reference".equals(code) || "canonical".equals(code)) {
                List<String> targets = new ArrayList<>();
                for (CanonicalType target : t.getTargetProfile()) {
                    targets.add(FshUtils.lastUrlSegment(target.getValue()));
                }
                if (!targets.isEmpty()) {
                    hasProfileInfo = true;
                    tokens.add(code + "(" + String.join(" or ", targets) + ")");
                } else {
                    tokens.add(code);
                }
            } else if (!t.getProfile().isEmpty()) {
                hasProfileInfo = true;
                for (CanonicalType p : t.getProfile()) {
                    tokens.add(FshUtils.lastUrlSegment(p.getValue()));
                }
            } else {
                tokens.add(code);
            }
        }
        if (tokens.isEmpty()) {
            return null;
        }
        // Only emit when there is genuine narrowing to avoid redundant rules.
        if (!hasProfileInfo && types.size() == 1 && !isChoice) {
            return null;
        }
        return String.join(" or ", tokens);
    }

    private String primitiveValue(Type value) {
        if (value instanceof CodeType code) {
            String v = code.getValue();
            if (v == null) {
                return null;
            }
            return v.contains(" ") ? "#\"" + v + "\"" : "#" + v;
        }
        if (value instanceof org.hl7.fhir.r4.model.BooleanType b) {
            return b.getValueAsString();
        }
        if (value instanceof IntegerType || value instanceof DecimalType) {
            return ((PrimitiveType<?>) value).getValueAsString();
        }
        if (value instanceof PrimitiveType<?> p) {
            return FshUtils.quoted(p.getValueAsString());
        }
        // Complex fixed/pattern values are not emitted as inline assignments.
        return null;
    }

    private String cardinality(ElementDefinition e, String defaultValue) {
        String min = e.hasMin() ? String.valueOf(e.getMin()) : "";
        String max = e.hasMax() ? e.getMax() : "";
        if (min.isEmpty() && max.isEmpty()) {
            return defaultValue != null ? defaultValue : "0..*";
        }
        return min + ".." + max;
    }

    private String relativePath(String type, String fullPath) {
        String prefix = type + ".";
        if (fullPath.startsWith(prefix)) {
            return fullPath.substring(prefix.length());
        }
        return fullPath;
    }
}
