package com.example.fshgen.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregates every artifact produced for a generated Implementation Guide project.
 * Files are keyed by their project-relative path so that duplicate paths are de-duplicated.
 */
public class IgProject {

    private final Map<String, GeneratedFile> files = new LinkedHashMap<>();

    public void addFile(String path, String content) {
        files.put(path, new GeneratedFile(path, content));
    }

    public List<GeneratedFile> getFiles() {
        return new ArrayList<>(files.values());
    }

    /** Returns the content of the file at {@code path}, or {@code null} if it is not present. */
    public String content(String path) {
        GeneratedFile file = files.get(path);
        return file == null ? null : file.content();
    }

    public boolean contains(String path) {
        return files.containsKey(path);
    }

    public int size() {
        return files.size();
    }
}
