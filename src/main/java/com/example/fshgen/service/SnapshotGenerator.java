package com.example.fshgen.service;

import ca.uhn.fhir.context.FhirContext;
import org.hl7.fhir.r4.model.ElementDefinition;
import org.hl7.fhir.r4.model.StructureDefinition;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds a full element tree for a differential-only {@link StructureDefinition} by overlaying its
 * constraints onto the base FHIR R4 resource's snapshot — the merge the official IG Publisher
 * performs.
 *
 * <p>The base resource definitions are fetched on demand from the public HL7 FHIR R4 specification
 * ({@code https://hl7.org/fhir/R4/<type>.profile.json}) and cached in memory. This avoids bundling
 * the (large) FHIR definitions package, which the build environment's Maven proxy cannot download.
 * If the base definition is unavailable (e.g. offline), the original differential-only resource is
 * returned unchanged so rendering still works.
 */
@Service
public class SnapshotGenerator {

    private final FhirContext fhirContext;
    private final HttpClient http;
    private final Map<String, StructureDefinition> baseCache = new ConcurrentHashMap<>();

    public SnapshotGenerator(FhirContext fhirContext) {
        this.fhirContext = fhirContext;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * Returns a copy of {@code sd} with a synthesized snapshot (base elements + differential
     * overlay), or the original resource if it already has a snapshot or the base is unavailable.
     */
    public StructureDefinition withSnapshot(StructureDefinition sd) {
        if (sd == null || sd.hasSnapshot()) {
            return sd;
        }
        try {
            String type = sd.getType();
            if (!StringUtils.hasText(type)) {
                return sd;
            }
            StructureDefinition base = fetchBase(type);
            if (base == null || !base.hasSnapshot()) {
                return sd;
            }

            // Index the differential by element id and by path.
            Map<String, ElementDefinition> diffById = new LinkedHashMap<>();
            Map<String, List<ElementDefinition>> diffByPath = new LinkedHashMap<>();
            for (ElementDefinition de : sd.getDifferential().getElement()) {
                if (StringUtils.hasText(de.getId())) {
                    diffById.put(de.getId(), de);
                }
                diffByPath.computeIfAbsent(de.getPath(), k -> new ArrayList<>()).add(de);
            }

            StructureDefinition result = sd.copy();
            StructureDefinition.StructureDefinitionSnapshotComponent snap =
                    new StructureDefinition.StructureDefinitionSnapshotComponent();

            Set<String> used = new HashSet<>();
            for (ElementDefinition be : base.getSnapshot().getElement()) {
                ElementDefinition merged = be.copy();
                ElementDefinition de = diffById.get(be.getId());
                if (de != null) {
                    overlay(merged, de);
                    used.add(keyOf(de));
                }
                snap.addElement(merged);

                // Insert profile-added slices (e.g. extension:foo) right after their base element.
                List<ElementDefinition> samePath = diffByPath.get(be.getPath());
                if (samePath != null) {
                    for (ElementDefinition slice : samePath) {
                        if (StringUtils.hasText(slice.getSliceName()) && used.add(keyOf(slice))) {
                            snap.addElement(slice.copy());
                        }
                    }
                }
            }

            // Append any remaining differential-only elements not matched above.
            for (ElementDefinition de : sd.getDifferential().getElement()) {
                if (used.add(keyOf(de))) {
                    snap.addElement(de.copy());
                }
            }

            result.setSnapshot(snap);
            return result;
        } catch (Exception ex) {
            return sd;
        }
    }

    /** Fetches (and caches) the base FHIR R4 StructureDefinition snapshot for a resource type. */
    private StructureDefinition fetchBase(String type) {
        return baseCache.computeIfAbsent(type, t -> {
            try {
                String url = "https://hl7.org/fhir/R4/" + t.toLowerCase() + ".profile.json";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/fhir+json,application/json")
                        .GET()
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200 || !StringUtils.hasText(resp.body())) {
                    return null;
                }
                return fhirContext.newJsonParser()
                        .parseResource(StructureDefinition.class, resp.body());
            } catch (Exception ex) {
                return null;
            }
        });
    }

    private String keyOf(ElementDefinition e) {
        return StringUtils.hasText(e.getId()) ? e.getId() : e.getPath();
    }

    /** Copies the constraints expressed in {@code diff} onto the base {@code target} element. */
    private void overlay(ElementDefinition target, ElementDefinition diff) {
        if (diff.hasMin()) {
            target.setMin(diff.getMin());
        }
        if (diff.hasMax()) {
            target.setMax(diff.getMax());
        }
        if (diff.hasMustSupport()) {
            target.setMustSupport(diff.getMustSupport());
        }
        if (diff.hasBinding()) {
            target.setBinding(diff.getBinding());
        }
        if (!diff.getType().isEmpty()) {
            target.setType(diff.getType());
        }
        if (diff.hasFixed()) {
            target.setFixed(diff.getFixed());
        }
        if (diff.hasPattern()) {
            target.setPattern(diff.getPattern());
        }
        if (diff.hasShort()) {
            target.setShort(diff.getShort());
        }
        if (diff.hasSliceName()) {
            target.setSliceName(diff.getSliceName());
        }
        if (!diff.getConstraint().isEmpty()) {
            target.getConstraint().addAll(diff.getConstraint());
        }
    }
}
