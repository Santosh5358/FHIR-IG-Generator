package com.example.fshgen.service;

import com.example.fshgen.model.CombinedSession;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Holds editable {@link CombinedSession} instances in memory, keyed by the same id under which
 * the rendered combined site is stored, so a combined guide's per-profile FSH can be edited and
 * the site re-rendered. Entries are capped and the oldest are evicted to keep memory bounded.
 */
@Service
public class CombinedStore {

    private static final int MAX_SESSIONS = 25;

    private final Map<String, CombinedSession> sessions =
            Collections.synchronizedMap(new LinkedHashMap<>());

    /** Stores (or replaces) the combined session under the given id. */
    public void put(String id, CombinedSession session) {
        synchronized (sessions) {
            if (!sessions.containsKey(id) && sessions.size() >= MAX_SESSIONS) {
                sessions.keySet().stream().findFirst().ifPresent(sessions::remove);
            }
            sessions.put(id, session);
        }
    }

    /** Returns the stored combined session, or {@code null} if absent or evicted. */
    public CombinedSession get(String id) {
        return sessions.get(id);
    }
}
