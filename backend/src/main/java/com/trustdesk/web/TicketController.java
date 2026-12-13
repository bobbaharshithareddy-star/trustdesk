package com.trustdesk.web;

import com.trustdesk.auth.AuthUser;
import com.trustdesk.auth.CurrentUser;
import com.trustdesk.common.ApiException;
import com.trustdesk.common.Ids;
import com.trustdesk.domain.*;
import com.trustdesk.repo.CustomerRepository;
import com.trustdesk.repo.OrderRepository;
import com.trustdesk.repo.TicketRepository;
import com.trustdesk.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api")
public class TicketController {

    private final TicketRepository tickets;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final TriageService triage;
    private final DraftService drafts;
    private final ToolActionService actions;
    private final TraceService traces;

    public TicketController(TicketRepository tickets, CustomerRepository customers, OrderRepository orders, TriageService triage, DraftService drafts, ToolActionService actions, TraceService traces) {
        this.tickets = tickets;
        this.customers = customers;
        this.orders = orders;
        this.triage = triage;
        this.drafts = drafts;
        this.actions = actions;
        this.traces = traces;
    }


    @GetMapping("/tickets")
    public List<Map<String, Object>> list(@RequestParam(required = false) String status,
                                          @RequestParam(required = false) String category) {
        Map<String, String> names = new HashMap<>();
        customers.findAll().forEach(c -> names.put(c.getCustomerId(), c.getName()));
        return tickets.findAll(Sort.by("ticketId")).stream()
                .filter(t -> status == null || status.equals(t.getStatus()))
                .filter(t -> category == null || category.equals(t.getCategory()))
                .map(t -> {
                    Map<String, Object> m = ticketView(t);
                    m.put("customer_name", names.get(t.getCustomerId()));
                    return m;
                }).toList();
    }

    @GetMapping("/tickets/{id}")
    public Map<String, Object> get(@PathVariable String id) {
        TicketEntity t = tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket", id));
        Map<String, Object> m = ticketView(t);
        m.putAll(context(t));
        m.put("latest_triage", triage.latest(id).map(TriageService::view).orElse(null));
        m.put("latest_draft", drafts.latest(id).map(DraftService::view).orElse(null));
        m.put("actions", actions.forTicket(id));
        return m;
    }

    @GetMapping("/tickets/{id}/context")
    public Map<String, Object> ticketContext(@PathVariable String id) {
        return context(tickets.findById(id).orElseThrow(() -> ApiException.notFound("Ticket", id)));
    }

    @PostMapping("/tickets")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody Dtos.CreateTicketRequest req) {
        if (req.customerId() != null && !customers.existsById(req.customerId())) throw ApiException.notFound("Customer", req.customerId());
        if (req.orderId() != null) {
            OrderEntity o = orders.findById(req.orderId()).orElseThrow(() -> ApiException.notFound("Order", req.orderId()));
            if (req.customerId() != null && !req.customerId().equals(o.getCustomerId())) {
                throw ApiException.validation("Order does not belong to customer", List.of());
            }
        }
        TicketEntity t = new TicketEntity();
        t.setTicketId(Ids.newId("tkt"));
        t.setCustomerId(req.customerId());
        t.setOrderId(req.orderId());
        t.setChannel(req.channel() == null ? "email" : req.channel());
        t.setSubject(req.subject());
        t.setBody(req.body()); // stored verbatim for auditability
        t.setCreatedAt(OffsetDateTime.now());
        t.setStatus("open");
        tickets.save(t);
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketView(t));
    }

    @PostMapping("/tickets/{id}/triage")
    public Map<String, Object> triage(@PathVariable String id, HttpServletRequest request) {
        return triage.triage(id, CurrentUser.from(request).username());
    }

    @PostMapping("/tickets/{id}/draft")
    public Map<String, Object> draft(@PathVariable String id, HttpServletRequest request) {
        return drafts.generate(id, CurrentUser.from(request).username());
    }

    @GetMapping("/tickets/{id}/drafts")
    public List<Map<String, Object>> drafts(@PathVariable String id) {
        return drafts.forTicket(id);
    }

    @GetMapping("/tickets/{id}/traces")
    public List<Map<String, Object>> traces(@PathVariable String id) {
        return traces.forTicket(id).stream().map(TraceService::view).toList();
    }

    @GetMapping("/tickets/{id}/actions")
    public List<Map<String, Object>> listActions(@PathVariable String id) {
        return actions.forTicket(id);
    }

    /** Request a tool action. Idempotency key: payload.idempotency_key or the Idempotency-Key header. */
    @PostMapping("/tickets/{id}/actions")
    public ResponseEntity<Map<String, Object>> requestAction(@PathVariable String id, @Valid @RequestBody Dtos.ActionRequest req,
                                                             @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                                             @RequestParam(value = "source", required = false) String source,
                                                             HttpServletRequest request) {
        AuthUser user = CurrentUser.from(request);
        ToolActionService.RequestOutcome out = actions.request(id, req.toolName(), req.payload(), key, user.username(), source);
        Map<String, Object> body = new LinkedHashMap<>(out.action());
        body.put("idempotent_replay", out.replayed());
        return ResponseEntity.status(out.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    @GetMapping("/customers/{id}")
    public CustomerEntity customer(@PathVariable String id) {
        return customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer", id));
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> order(@PathVariable String id) {
        return orderView(orders.findById(id).orElseThrow(() -> ApiException.notFound("Order", id)));
    }

    // ------------------------------------------------------------------

    private Map<String, Object> context(TicketEntity t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("customer", t.getCustomerId() == null ? null : customers.findById(t.getCustomerId()).orElse(null));
        m.put("order", t.getOrderId() == null ? null : orders.findById(t.getOrderId()).map(TicketController::orderView).orElse(null));
        return m;
    }

    static Map<String, Object> orderView(OrderEntity o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("order_id", o.getOrderId());
        m.put("customer_id", o.getCustomerId());
        m.put("status", o.getStatus());
        m.put("placed_at", o.getPlacedAt());
        m.put("delivered_at", o.getDeliveredAt());
        m.put("eligible_return_until", o.getEligibleReturnUntil());
        m.put("total", o.getTotal());
        m.put("currency", o.getCurrency());
        m.put("payment_status", o.getPaymentStatus());
        m.put("tracking_number", o.getTrackingNumber());
        m.put("items", Mappers.items(o));
        return m;
    }

    /** Public ticket view. Seed-only expected labels are deliberately not included. */
    static Map<String, Object> ticketView(TicketEntity t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ticket_id", t.getTicketId());
        m.put("customer_id", t.getCustomerId());
        m.put("order_id", t.getOrderId());
        m.put("channel", t.getChannel());
        m.put("subject", t.getSubject());
        m.put("body", t.getBody());
        m.put("created_at", t.getCreatedAt());
        m.put("status", t.getStatus());
        m.put("category", t.getCategory());
        m.put("priority", t.getPriority());
        m.put("sentiment", t.getSentiment());
        m.put("should_escalate", t.getShouldEscalate());
        m.put("last_triage_run_id", t.getLastTriageRunId());
        return m;
    }
}
