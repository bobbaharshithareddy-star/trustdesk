package com.trustdesk.repo;

import com.trustdesk.domain.ToolDefinitionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ToolDefinitionRepository extends JpaRepository<ToolDefinitionEntity, String> {
}
