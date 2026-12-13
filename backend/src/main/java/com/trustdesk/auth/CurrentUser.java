package com.trustdesk.auth;

import jakarta.servlet.http.HttpServletRequest;

public final class CurrentUser {
    private CurrentUser() {
    }

    public static AuthUser from(HttpServletRequest request) {
        AuthUser user = (AuthUser) request.getAttribute(AuthUser.REQUEST_ATTRIBUTE);
        return user == null ? new AuthUser("anonymous", "none") : user;
    }
}
