package com.example.jira.config;

import java.security.Principal;

public class StompPrincipal implements Principal {
    private final String name;
    private final String role;
    private final String email;
    private final long expiresAtMillis;

    public StompPrincipal(String name, String role) {
        this(name, role, null, Long.MAX_VALUE);
    }

    public StompPrincipal(String name, String role, String email) {
        this(name, role, email, Long.MAX_VALUE);
    }

    public StompPrincipal(String name, String role, String email, long expiresAtMillis) {
        this.name = name;
        this.role = role;
        this.email = email;
        this.expiresAtMillis = expiresAtMillis;
    }

    @Override
    public String getName() {
        return name;
    }

    public String getRole() {
        return role;
    }

    public String getEmail() {
        return email;
    }

    public long getExpiresAtMillis() {
        return expiresAtMillis;
    }

    boolean isExpired(long nowMillis) {
        return nowMillis >= expiresAtMillis;
    }
}
