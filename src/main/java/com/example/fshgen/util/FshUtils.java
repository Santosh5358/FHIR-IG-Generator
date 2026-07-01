package com.example.fshgen.util;

import org.springframework.util.StringUtils;

/**
 * Small helpers shared by the FSH generators: string escaping, name derivation
 * and canonical-URL handling.
 */
public final class FshUtils {

    private static final String FHIR_BASE_PREFIX = "http://hl7.org/fhir/StructureDefinition/";

    private FshUtils() {
    }

    /**
     * Escapes a value so it can be safely embedded inside a double-quoted FSH string.
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                // FSH is line-oriented; collapse real newlines into the literal "\n" escape
                .replace("\r\n", "\\n")
                .replace("\r", "\\n")
                .replace("\n", "\\n");
    }

    /**
     * Wraps a value in a double-quoted, escaped FSH string literal.
     */
    public static String quoted(String value) {
        return '"' + escape(value) + '"';
    }

    /**
     * Produces a multi-line-friendly FSH string. Long values use the triple-quote form
     * so embedded markdown survives intact.
     */
    public static String quotedMultiline(String value) {
        if (value == null) {
            return "\"\"";
        }
        if (value.contains("\n") || value.contains("\r")) {
            String normalised = value.replace("\r\n", "\n").replace("\r", "\n");
            return "\"\"\"" + normalised + "\"\"\"";
        }
        return quoted(value);
    }

    /**
     * Returns the last path segment of a canonical URL (everything after the final '/').
     */
    public static String lastUrlSegment(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        int idx = url.lastIndexOf('/');
        return idx >= 0 ? url.substring(idx + 1) : url;
    }

    /**
     * Resolves the FSH {@code Parent:} value for a base definition canonical URL.
     * Core FHIR resources are referenced by their bare type name; everything else by URL.
     */
    public static String parentFor(String baseDefinition, String fallbackType) {
        if (!StringUtils.hasText(baseDefinition)) {
            return fallbackType;
        }
        if (baseDefinition.startsWith(FHIR_BASE_PREFIX)) {
            return baseDefinition.substring(FHIR_BASE_PREFIX.length());
        }
        return baseDefinition;
    }

    /**
     * Sanitises an arbitrary string into a valid FSH name token. FSH names allow only letters,
     * digits and underscores (hyphens are valid in ids but not names), so they are stripped here.
     */
    public static String toName(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "Unnamed";
        }
        String cleaned = raw.replaceAll("[^A-Za-z0-9_]", "");
        if (cleaned.isEmpty()) {
            cleaned = "Unnamed";
        }
        if (Character.isDigit(cleaned.charAt(0))) {
            cleaned = "X" + cleaned;
        }
        return cleaned;
    }

    /**
     * Returns true when the canonical URL is hosted by the same authority as the IG
     * (i.e. it is "owned" by the project being generated).
     */
    public static boolean sameAuthority(String candidateUrl, String referenceUrl) {
        String a = authority(candidateUrl);
        String b = authority(referenceUrl);
        return StringUtils.hasText(a) && a.equals(b);
    }

    private static String authority(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        int schemeIdx = url.indexOf("://");
        if (schemeIdx < 0) {
            return "";
        }
        String rest = url.substring(schemeIdx + 3);
        int slash = rest.indexOf('/');
        return slash >= 0 ? rest.substring(0, slash) : rest;
    }
}
