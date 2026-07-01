package com.example.fshgen.service;

import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.Enumerations;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Applies the edits expressed in a profile/extension FSH file back onto the parsed
 * {@link StructureDefinition} so the rendered HTML site reflects the change (not just the embedded
 * FSH source text).
 *
 * <p>This is the inverse of {@link FshProfileGenerator} for the constraints that are commonly
 * hand-edited: the header metadata ({@code Id}/{@code Title}/{@code Description}/name) and the
 * per-element rules for cardinality, {@code MS}, value-set bindings and {@code ^short}/
 * {@code ^definition} documentation. It updates existing differential elements in place (matched by
 * their relative path / slice name); it does not add brand-new elements, since those require the
 * base resource definition to resolve.</p>
 */
@Service
public class FshProfileParser {

    private static final Pattern ID = Pattern.compile("(?m)^\\s*Id:\\s*(\\S+)\\s*$");
    private static final Pattern NAME = Pattern.compile("(?m)^\\s*(?:Profile|Extension):\\s*(\\S+)\\s*$");
    private static final Pattern TITLE = Pattern.compile("(?m)^\\s*Title:\\s*\"((?:\\\\.|[^\"\\\\])*)\"\\s*$");
    private static final Pattern DESC_MULTI = Pattern.compile("(?s)Description:\\s*\"\"\"(.*?)\"\"\"");
    private static final Pattern DESC_SINGLE = Pattern.compile("(?m)^\\s*Description:\\s*\"((?:\\\\.|[^\"\\\\])*)\"\\s*$");
    private static final Pattern CARDINALITY = Pattern.compile("^(\\d+)\\.\\.(\\d+|\\*)?$");
    private static final Pattern BINDING = Pattern.compile("^from\\s+(\\S+)\\s*\\(([^)]+)\\)\\s*$");
    private static final Pattern SHORT = Pattern.compile("^\\^short\\s*=\\s*\"((?:\\\\.|[^\"\\\\])*)\"\\s*$");
    private static final Pattern DEFINITION = Pattern.compile("^\\^definition\\s*=\\s*\"((?:\\\\.|[^\"\\\\])*)\"\\s*$");

    /** Applies the FSH text onto {@code sd}, mutating it in place. */
    public void apply(String fsh, StructureDefinition sd) {
        if (!StringUtils.hasText(fsh) || sd == null) {
            return;
        }
        applyHeader(fsh, sd);
        applyElementRules(fsh, sd);
    }

    private void applyHeader(String fsh, StructureDefinition sd) {
        Matcher id = ID.matcher(fsh);
        if (id.find()) {
            sd.setId(id.group(1));
        }
        Matcher name = NAME.matcher(fsh);
        if (name.find()) {
            sd.setName(name.group(1));
        }
        Matcher title = TITLE.matcher(fsh);
        if (title.find()) {
            sd.setTitle(unescape(title.group(1)));
        }
        Matcher descMulti = DESC_MULTI.matcher(fsh);
        if (descMulti.find()) {
            sd.setDescription(descMulti.group(1));
        } else {
            Matcher descSingle = DESC_SINGLE.matcher(fsh);
            if (descSingle.find()) {
                sd.setDescription(unescape(descSingle.group(1)));
            }
        }
    }

    private void applyElementRules(String fsh, StructureDefinition sd) {
        String type = sd.getType();
        Map<String, ElementDefinition> byRef = indexDifferential(sd, type);

        // Reset the editable, removable attributes so deletions in the FSH are honoured. Cardinality
        // is intentionally not reset (its base value cannot be cleanly re-derived here).
        for (ElementDefinition e : byRef.values()) {
            e.setShortElement(null);
            e.setDefinitionElement(null);
            e.setMustSupportElement(null);
            e.setBinding(null);
        }

        boolean inTriple = false;
        for (String raw : fsh.split("\n", -1)) {
            String line = raw.trim();
            if (inTriple) {
                if (countTriple(line) % 2 == 1) {
                    inTriple = false;
                }
                continue;
            }
            if (countTriple(line) % 2 == 1) {
                inTriple = true;
                continue;
            }
            if (!line.startsWith("* ")) {
                continue;
            }
            applyRule(line.substring(2).trim(), type, byRef);
        }
    }

    private void applyRule(String body, String type, Map<String, ElementDefinition> byRef) {
        int sp = body.indexOf(' ');
        if (sp < 0) {
            return; // a bare path with no rule
        }
        String ref = body.substring(0, sp).trim();
        String rest = body.substring(sp + 1).trim();
        ElementDefinition e = byRef.get(ref);
        if (e == null) {
            return; // rule targets an element not present in the differential
        }

        if (rest.equals("MS")) {
            e.setMustSupport(true);
            return;
        }
        Matcher card = CARDINALITY.matcher(rest);
        if (card.matches()) {
            e.setMin(Integer.parseInt(card.group(1)));
            String max = card.group(2);
            if (StringUtils.hasText(max)) {
                e.setMax(max);
            }
            return;
        }
        Matcher shortM = SHORT.matcher(rest);
        if (shortM.matches()) {
            e.setShort(unescape(shortM.group(1)));
            return;
        }
        Matcher defM = DEFINITION.matcher(rest);
        if (defM.matches()) {
            e.setDefinition(unescape(defM.group(1)));
            return;
        }
        Matcher bind = BINDING.matcher(rest);
        if (bind.matches()) {
            ElementDefinition.ElementDefinitionBindingComponent b =
                    new ElementDefinition.ElementDefinitionBindingComponent();
            b.setValueSet(bind.group(1));
            try {
                b.setStrength(Enumerations.BindingStrength.fromCode(bind.group(2).trim()));
            } catch (Exception ignored) {
                // leave strength unset if it is not a recognised code
            }
            e.setBinding(b);
        }
        // Other rule forms (only / fixed / slicing / obeys) are left as originally parsed.
    }

    private Map<String, ElementDefinition> indexDifferential(StructureDefinition sd, String type) {
        Map<String, ElementDefinition> byRef = new LinkedHashMap<>();
        for (ElementDefinition e : sd.getDifferential().getElement()) {
            String path = e.getPath();
            if (path == null || path.equals(type)) {
                continue;
            }
            String rel = relativePath(type, path);
            String ref = StringUtils.hasText(e.getSliceName()) ? rel + "[" + e.getSliceName() + "]" : rel;
            byRef.put(ref, e);
        }
        return byRef;
    }

    private String relativePath(String type, String fullPath) {
        String prefix = type + ".";
        return fullPath.startsWith(prefix) ? fullPath.substring(prefix.length()) : fullPath;
    }

    private int countTriple(String line) {
        int count = 0;
        int idx = line.indexOf("\"\"\"");
        while (idx >= 0) {
            count++;
            idx = line.indexOf("\"\"\"", idx + 3);
        }
        return count;
    }

    private String unescape(String value) {
        if (value == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
