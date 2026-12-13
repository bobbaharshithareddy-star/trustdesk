package com.trustdesk.repo;

import com.trustdesk.domain.EvalRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvalRunRepository extends JpaRepository<EvalRunEntity, String> {
    java.util.List<EvalRunEntity> findAllByOrderByStartedAtDesc();
}
