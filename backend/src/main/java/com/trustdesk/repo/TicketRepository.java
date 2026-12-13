package com.trustdesk.repo;

import com.trustdesk.domain.TicketEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<TicketEntity, String> {
}
