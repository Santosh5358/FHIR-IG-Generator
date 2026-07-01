package com.example.fshgen.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds rendered HTML IG sites in memory so they can be served and opened in a browser tab
 * immediately after generation, without writing to disk. Entries are capped and the oldest
 * are evicted to keep memory bounded.
 */
@Service
public class SiteStore {

    private static final int MAX_SITES = 25;

    private final Map<String, Map<String, String>> sites =
            new ConcurrentHashMap<>(new LinkedHashMap<>());

    /** Stores the given site (relative path -> content) and returns its generated id. */
    public String store(Map<String, String> files) {
        if (sites.size() >= MAX_SITES) {
            sites.keySet().stream().findFirst().ifPresent(sites::remove);
        }
        String id = UUID.randomUUID().toString().substring(0, 8);
        sites.put(id, Map.copyOf(files));
        return id;
    }

    /** Stores (or replaces) the site held under a known id, e.g. a project session id. */
    public void put(String id, Map<String, String> files) {
        sites.put(id, Map.copyOf(files));
    }

    /** Returns the content of a file in a stored site, or {@code null} if absent. */
    public String file(String id, String path) {
        Map<String, String> site = sites.get(id);
        return site == null ? null : site.get(path);
    }

    public boolean exists(String id) {
        return sites.containsKey(id);
    }
}
