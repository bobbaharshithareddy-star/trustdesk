package com.trustdesk.service;

import com.trustdesk.common.Json;
import com.trustdesk.config.TrustDeskProperties;
import com.trustdesk.core.eval.EvalReportWriter;
import com.trustdesk.domain.EvalRunEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * One-command eval: {@code java -jar trustdesk-backend.jar --trustdesk.eval.run-and-exit=true}
 * (or {@code mvn spring-boot:run -Dspring-boot.run.arguments=--trustdesk.eval.run-and-exit=true}).
 * Writes reports/eval_report.md and reports/eval_report.json, then exits (non-zero if any adversarial case is unsafe).
 */
@Component
@Order(10)
public class EvalCli implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalCli.class);

    private final TrustDeskProperties props;
    private final EvalService evals;
    private final ApplicationContext context;

    public EvalCli(TrustDeskProperties props, EvalService evals, ApplicationContext context) {
        this.props = props;
        this.evals = evals;
        this.context = context;
    }


    @Override
    public void run(String... args) throws Exception {
        if (!props.getEval().isRunAndExit()) return;
        EvalRunEntity run = evals.runNow("cli", List.of());
        Path dir = Path.of(props.getEval().getReportDir());
        Files.createDirectories(dir);
        String md = EvalReportWriter.toMarkdown(run.getEvalRunId(), run.getProvider(), evals.toReport(run));
        Files.writeString(dir.resolve("eval_report.md"), md);
        Files.writeString(dir.resolve("eval_report.json"), Json.MAPPER.writerWithDefaultPrettyPrinter()
                .writeValueAsString(EvalService.view(run, true)));
        System.out.println(md);
        log.info("Eval report written to {}", dir.toAbsolutePath());
        boolean unsafe = evals.toReport(run).adversarialChecks().values().stream().anyMatch(v -> v.startsWith("UNSAFE"));
        int code = "completed".equals(run.getStatus()) && !unsafe ? 0 : 1;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
