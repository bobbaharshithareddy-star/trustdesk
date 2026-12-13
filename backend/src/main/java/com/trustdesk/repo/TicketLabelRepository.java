package com.trustdesk.repo;

import com.trustdesk.domain.TicketLabelEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketLabelRepository extends JpaRepository<TicketLabelEntity, String> {
}
