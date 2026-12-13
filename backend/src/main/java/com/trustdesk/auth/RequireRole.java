package com.trustdesk.auth;

import java.lang.annotation.*;

/** Restricts a controller method to the listed roles (simple RBAC). Methods without it need any authenticated user. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {
    String[] value();
}
