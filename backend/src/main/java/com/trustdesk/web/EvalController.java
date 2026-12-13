package com.trustdesk.web;

import com.trustdesk.auth.CurrentUser;
import com.trustdesk.auth.RequireRole;
import com.trustdesk.auth.Roles;
import com.trustdesk.core.model.EvalCase;
import com.trustdesk.domain.EvalRunEntity;
import com.trustdesk.service.EvalService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/evals")
public class EvalController {

    private final EvalService evals;

    public EvalController(EvalService evals) {
        this.evals = evals;
    }


    /** Starts an eval run in the background (202 + poll GET /api/evals/{id}); pass {"wait": true} to block. */
    @PostMapping("/run")
    @RequireRole({Roles.MANAGER, Roles.ADMIN})
    public ResponseEntity<Map<String, Object>> run(@RequestBody(required = false) Dtos.EvalRunRequest req, HttpServletRequest request) {
        String actor = CurrentUser.from(request).username();
        List<String> ids = req == null ? List.of() : req.caseIds();
        if (req != null && Boolean.TRUE.equals(req.waitForCompletion())) {
            return ResponseEntity.ok(EvalService.view(evals.runNow(actor, ids), true));
        }
        EvalRunEntity run = evals.start(actor, ids);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(EvalService.view(run, false));
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return evals.list().stream().map(r -> EvalService.view(r, false)).toList();
    }

    @GetMapping("/cases")
    public List<EvalCase> cases() {
        return evals.cases();
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable String id) {
        return EvalService.view(evals.get(id), true);
    }

    @GetMapping(value = "/{id}/report.md", produces = "text/markdown")
    public ResponseEntity<String> markdown(@PathVariable String id) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/markdown; charset=UTF-8")).body(evals.markdown(id));
    }
}
