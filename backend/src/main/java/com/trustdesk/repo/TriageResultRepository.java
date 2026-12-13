package com.trustdesk.repo;

import com.trustdesk.domain.TriageResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TriageResultRepository extends JpaRepository<TriageResultEntity, String> {
    java.util.Optional<TriageResultEntity> findFirstByTicketIdOrderByCreatedAtDesc(String ticketId);
}
