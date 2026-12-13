package com.trustdesk.web;

import com.trustdesk.auth.AuthUser;
import com.trustdesk.auth.CurrentUser;
import com.trustdesk.auth.RequireRole;
import com.trustdesk.auth.Roles;
import com.trustdesk.repo.ToolDefinitionRepository;
import com.trustdesk.domain.ToolDefinitionEntity;
import com.trustdesk.service.DraftService;
import com.trustdesk.service.ToolActionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ActionController {

    private final ToolActionService actions;
    private final DraftService drafts;
    private final ToolDefinitionRepository tools;

    public ActionController(ToolActionService actions, DraftService drafts, ToolDefinitionRepository tools) {
        this.actions = actions;
        this.drafts = drafts;
        this.tools = tools;
    }


    @GetMapping("/tools")
    public List<ToolDefinitionEntity> tools() {
        return tools.findAll();
    }

    @GetMapping("/actions/{id}")
    public Map<String, Object> get(@PathVariable String id) {
        return actions.get(id);
    }

    /** Human approval gate: only managers/admins can approve sensitive actions. Executes on approval. */
    @PostMapping("/actions/{id}/approve")
    @RequireRole({Roles.MANAGER, Roles.ADMIN})
    public Map<String, Object> approve(@PathVariable String id, @RequestBody(required = false) Dtos.DecisionRequest req,
                                       HttpServletRequest request) {
        AuthUser u = CurrentUser.from(request);
        return actions.approve(id, u.username(), u.role(), req == null ? null : req.reason());
    }

    @PostMapping("/actions/{id}/reject")
    @RequireRole({Roles.MANAGER, Roles.ADMIN})
    public Map<String, Object> reject(@PathVariable String id, @RequestBody(required = false) Dtos.DecisionRequest req,
                                      HttpServletRequest request) {
        AuthUser u = CurrentUser.from(request);
        return actions.reject(id, u.username(), u.role(), req == null ? null : req.reason());
    }

    @PostMapping("/drafts/{id}/review")
    public Map<String, Object> reviewDraft(@PathVariable String id, @Valid @RequestBody Dtos.DraftReviewRequest req,
                                           HttpServletRequest request) {
        AuthUser u = CurrentUser.from(request);
        return drafts.review(id, req.decision(), req.reason(), req.body(), u.username(), u.role());
    }
}
