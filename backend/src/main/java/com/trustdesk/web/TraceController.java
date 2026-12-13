package com.trustdesk.web;

import com.trustdesk.service.TraceService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/traces")
public class TraceController {

    private final TraceService traces;

    public TraceController(TraceService traces) {
        this.traces = traces;
    }


    @GetMapping("/{runId}")
    public Map<String, Object> get(@PathVariable String runId) {
        return TraceService.view(traces.get(runId));
    }
}
