package com.att.tdp.issueflow.repository;

import com.att.tdp.issueflow.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findAllByEntityTypeAndEntityId(String entityType, Long entityId);

    List<AuditLog> findAllByEntityType(String entityType);

    List<AuditLog> findAllByActorUsername(String actorUsername);

    List<AuditLog> findAllByAction(String action);
}
