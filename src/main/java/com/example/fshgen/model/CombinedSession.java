package com.example.fshgen.model;

import java.util.List;

/**
 * Holds the editable state of a combined multi-profile Implementation Guide. Each member is a
 * full {@link ProjectSession} so its FSH can be edited individually; saving any member's FSH
 * re-renders the single combined site.
 */
public class CombinedSession {

    private final List<ProjectSession> members;

    public CombinedSession(List<ProjectSession> members) {
        this.members = members;
    }

    public List<ProjectSession> getMembers() {
        return members;
    }
}
