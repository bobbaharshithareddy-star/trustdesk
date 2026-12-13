package com.trustdesk.repo;

import com.trustdesk.domain.ApprovalEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalRepository extends JpaRepository<ApprovalEntity, String> {
    java.util.List<ApprovalEntity> findByActionIdOrderByCreatedAtAsc(String actionId);
    java.util.List<ApprovalEntity> findByDraftIdOrderByCreatedAtAsc(String draftId);
}
