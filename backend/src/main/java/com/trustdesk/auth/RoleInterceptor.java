package com.trustdesk.auth;

import com.trustdesk.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

@Component
public class RoleInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod hm)) return true;
        RequireRole rule = hm.getMethodAnnotation(RequireRole.class);
        if (rule == null) rule = hm.getBeanType().getAnnotation(RequireRole.class);
        if (rule == null) return true;
        AuthUser user = (AuthUser) request.getAttribute(AuthUser.REQUEST_ATTRIBUTE);
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required");
        }
        if (Arrays.stream(rule.value()).noneMatch(r -> r.equals(user.role()))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Role '" + user.role() + "' is not allowed; requires one of " + Arrays.toString(rule.value()));
        }
        return true;
    }
}
