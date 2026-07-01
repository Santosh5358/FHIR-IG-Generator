package com.example.fshgen.service;

import ca.uhn.fhir.context.BaseRuntimeChildDefinition;
import ca.uhn.fhir.context.BaseRuntimeElementCompositeDefinition;
import ca.uhn.fhir.context.BaseRuntimeElementDefinition;
import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.RuntimeResourceDefinition;
import com.example.fshgen.util.FshUtils;
import org.hl7.fhir.instance.model.api.IBase;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.instance.model.api.IPrimitiveType;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Converts a posted FHIR example resource (JSON) into an FSH {@code Instance} so a user can supply
 * a real example payload and have the example FSH (and therefore the rendered site and download)
 * regenerated from it.
 *
 * <p>The resource is parsed with HAPI and walked using its runtime type model so each value is
 * emitted with the correct FSH literal form (codes as {@code #code}, primitives quoted/raw as
 * appropriate, nested complex types as dotted paths, repeating elements indexed).</p>
 */
@Service
public class FshExampleFromJsonConverter {

    /** Root resource children that are not useful as example assignments. */
    private static final Set<String> ROOT_SKIP = Set.of("id", "meta", "text", "implicitRules", "contained");

    private final FhirContext fhirContext;

    public FshExampleFromJsonConverter(FhirContext fhirContext) {
        this.fhirContext = fhirContext;
    }

    /**
     * Builds example FSH for {@code sd} from the supplied FHIR resource JSON.
     *
     * @throws IllegalArgumentException if the JSON cannot be parsed or its resource type does not
     *                                  match the profile's constrained type.
     */
    public String convert(String json, StructureDefinition sd) {
        if (!StringUtils.hasText(json)) {
            throw new IllegalArgumentException("Provide a FHIR example resource as JSON.");
        }

        IBaseResource resource;
        try {
            resource = fhirContext.newJsonParser().parseResource(json.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not parse the JSON as a FHIR resource: " + e.getMessage());
        }

        RuntimeResourceDefinition rdef = fhirContext.getResourceDefinition(resource);
        String resourceType = rdef.getName();
        String expectedType = sd.getType();
        if (StringUtils.hasText(expectedType) && !expectedType.equals(resourceType)) {
            throw new IllegalArgumentException("The JSON is a " + resourceType
                    + " but this profile constrains " + expectedType + ".");
        }

        String profileName = StringUtils.hasText(sd.getName())
                ? FshUtils.toName(sd.getName())
                : FshUtils.toName(sd.getIdElement().getIdPart());

        String jsonId = resource.getIdElement() != null ? resource.getIdElement().getIdPart() : null;
        String instanceId = StringUtils.hasText(jsonId)
                ? jsonId
                : "example-" + sd.getIdElement().getIdPart();

        StringBuilder sb = new StringBuilder();
        sb.append("Instance: ").append(instanceId).append('\n');
        sb.append("InstanceOf: ").append(profileName).append('\n');
        String title = "Example " + (StringUtils.hasText(sd.getTitle()) ? sd.getTitle() : profileName);
        sb.append("Title: ").append(FshUtils.quoted(title)).append('\n');
        sb.append("Usage: #example\n");

        List<String> lines = new ArrayList<>();
        writeComposite(resource, rdef, "", true, lines);
        if (lines.isEmpty()) {
            sb.append("// No assignable elements were found in the supplied JSON.\n");
        } else {
            for (String line : lines) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private void writeComposite(IBase element, BaseRuntimeElementCompositeDefinition<?> def,
                                String prefix, boolean root, List<String> lines) {
        for (BaseRuntimeChildDefinition child : def.getChildren()) {
            String childName = child.getElementName();
            if (root && ROOT_SKIP.contains(childName)) {
                continue;
            }
            List<IBase> values = child.getAccessor().getValues(element);
            if (values == null || values.isEmpty()) {
                continue;
            }
            boolean indexed = values.size() > 1 || child.getMax() != 1;
            int i = 0;
            for (IBase value : values) {
                if (value == null) {
                    i++;
                    continue;
                }
                String name = nameForValue(child, value, childName);
                String path = indexed ? name + "[" + i + "]" : name;
                String full = prefix.isEmpty() ? path : prefix + "." + path;
                writeValue(value, full, lines);
                i++;
            }
        }
    }

    private String nameForValue(BaseRuntimeChildDefinition child, IBase value, String fallback) {
        try {
            String name = child.getChildNameByDatatype(value.getClass());
            if (StringUtils.hasText(name)) {
                return name;
            }
        } catch (Exception ignored) {
            // fall through to the declared element name
        }
        return fallback;
    }

    private void writeValue(IBase value, String path, List<String> lines) {
        BaseRuntimeElementDefinition<?> vdef = fhirContext.getElementDefinition(value.getClass());
        if (value instanceof IPrimitiveType<?> primitive) {
            String fsh = formatPrimitive(primitive, vdef);
            if (fsh != null) {
                lines.add("* " + path + " = " + fsh);
            }
            return;
        }
        if (vdef instanceof BaseRuntimeElementCompositeDefinition<?> composite) {
            writeComposite(value, composite, path, false, lines);
        }
    }

    private String formatPrimitive(IPrimitiveType<?> primitive, BaseRuntimeElementDefinition<?> vdef) {
        String raw = primitive.getValueAsString();
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String type = vdef != null ? vdef.getName() : "string";
        return switch (type) {
            case "boolean", "integer", "positiveInt", "unsignedInt", "integer64", "decimal" -> raw;
            case "code" -> formatCode(raw);
            default -> FshUtils.quoted(raw);
        };
    }

    /** FSH code token: {@code #code}, or {@code #"code with spaces"} when the code is not a bare token. */
    private String formatCode(String code) {
        if (code.matches("[^\\s\"]+")) {
            return "#" + code;
        }
        return "#" + FshUtils.quoted(code);
    }
}
