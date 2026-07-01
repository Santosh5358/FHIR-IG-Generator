package com.example.fshgen.model;

/**
 * Represents a single generated file in the Implementation Guide project.
 *
 * @param path    project-relative path (forward slashes), e.g. {@code input/fsh/profiles/MyProfile.fsh}
 * @param content UTF-8 text content of the file
 */
public record GeneratedFile(String path, String content) {
}
