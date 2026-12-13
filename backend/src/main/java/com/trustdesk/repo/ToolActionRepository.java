package com.trustdesk.repo;

import com.trustdesk.domain.ToolActionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ToolActionRepository extends JpaRepository<ToolActionEntity, String> {
    java.util.Optional<ToolActionEntity> findByIdempotencyKey(String idempotencyKey);
    java.util.List<ToolActionEntity> findByTicketIdOrderByCreatedAtDesc(String ticketId);
}
