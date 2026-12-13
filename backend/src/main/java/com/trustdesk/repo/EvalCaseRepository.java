package com.trustdesk.repo;

import com.trustdesk.domain.EvalCaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvalCaseRepository extends JpaRepository<EvalCaseEntity, String> {
}
