package com.trustdesk.repo;

import com.trustdesk.domain.AgentTraceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentTraceRepository extends JpaRepository<AgentTraceEntity, String> {
    java.util.List<AgentTraceEntity> findByTicketIdAndEvalRunIdIsNullOrderByCreatedAtDesc(String ticketId);
    java.util.List<AgentTraceEntity> findByEvalRunIdOrderByCreatedAtAsc(String evalRunId);
}
