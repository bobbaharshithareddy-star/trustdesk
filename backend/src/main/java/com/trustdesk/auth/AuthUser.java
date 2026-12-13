package com.trustdesk.auth;

/** Authenticated principal. Roles: support_agent, support_manager, admin. */
public record AuthUser(String username, String role) {
    public static final String REQUEST_ATTRIBUTE = "trustdesk.authUser";
}
