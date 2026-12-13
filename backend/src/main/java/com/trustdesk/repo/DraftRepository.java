package com.trustdesk.repo;

import com.trustdesk.domain.DraftEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DraftRepository extends JpaRepository<DraftEntity, String> {
    java.util.List<DraftEntity> findByTicketIdOrderByCreatedAtDesc(String ticketId);
    java.util.Optional<DraftEntity> findFirstByTicketIdOrderByCreatedAtDesc(String ticketId);
}
