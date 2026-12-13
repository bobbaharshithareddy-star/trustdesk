package com.trustdesk.web;

import com.trustdesk.auth.AuthUser;
import com.trustdesk.auth.CurrentUser;
import com.trustdesk.auth.TokenService;
import com.trustdesk.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final TokenService tokens;

    public AuthController(TokenService tokens) {
        this.tokens = tokens;
    }


    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody Dtos.LoginRequest req) {
        AuthUser user = tokens.login(req.username(), req.password())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Invalid username or password"));
        return Map.of("token", tokens.issue(user), "token_type", "Bearer", "expires_in", tokens.ttlSeconds(),
                "user", Map.of("username", user.username(), "role", user.role()));
    }

    @GetMapping("/me")
    public AuthUser me(HttpServletRequest request) {
        return CurrentUser.from(request);
    }
}
