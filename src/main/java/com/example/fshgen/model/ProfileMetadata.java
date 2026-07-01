package com.example.fshgen.model;

/**
 * Lightweight, framework-agnostic view of the key header fields of a parsed
 * {@code StructureDefinition}. Used by configuration generators that do not need
 * the full HAPI model.
 */
public record ProfileMetadata(
        String id,
        String url,
        String name,
        String title,
        String description,
        String version,
        String status,
        String publisher,
        String fhirVersion,
        String kind,
        String type,
        String baseDefinition,
        boolean isExtension) {
}
