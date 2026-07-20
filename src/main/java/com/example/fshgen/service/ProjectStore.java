package com.example.fshgen.service;

import com.example.fshgen.model.ProjectSession;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Holds editable {@link ProjectSession} instances in memory so a generated IG project can be
 * edited (FSH files saved) and re-downloaded / re-rendered. Entries are capped and the oldest
 * are evicted to keep memory bounded.
 */
@Service
public class ProjectStore {

    private static final int MAX_SESSIONS = 25;

    private final Map<String, ProjectSession> sessions =
            Collections.synchronizedMap(new LinkedHashMap<>());

    /** Stores the session and returns its generated id. */
    public String store(ProjectSession session) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        synchronized (sessions) {
            if (sessions.size() >= MAX_SESSIONS) {
                sessions.keySet().stream().findFirst().ifPresent(sessions::remove);
            }
            sessions.put(id, session);
        }
        return id;
    }

    /** Returns the stored session, or {@code null} if it is absent or has been evicted. */
    public ProjectSession get(String id) {
        return sessions.get(id);
    }

    /** Returns a snapshot of all stored sessions (newest last), keyed by their id. */
    public List<Map.Entry<String, ProjectSession>> snapshot() {
        synchronized (sessions) {
            return new ArrayList<>(sessions.entrySet());
        }
    }
}
