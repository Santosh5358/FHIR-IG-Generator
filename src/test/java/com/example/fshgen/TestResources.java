package com.example.fshgen;

import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Test helper for loading sample StructureDefinition XML from the test classpath.
 */
public final class TestResources {

    private TestResources() {
    }

    public static String conditionXml() {
        return read("StructureDefinition-UKCore-Condition.xml");
    }

    public static String read(String classpathLocation) {
        try (InputStream in = new ClassPathResource(classpathLocation).getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read test resource: " + classpathLocation, ex);
        }
    }
}
