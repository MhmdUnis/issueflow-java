package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.response.AuditLogResponse;
import com.att.tdp.issueflow.entity.AuditLog;
import com.att.tdp.issueflow.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public void log(String entityType, Long entityId, String action, String details) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.isAuthenticated()) ? auth.getName() : "system";
        saveLog(entityType, entityId, action, actor, details);
    }

    public void logAsSystem(String entityType, Long entityId, String action, String details) {
        saveLog(entityType, entityId, action, "system", details);
    }

    private void saveLog(String entityType, Long entityId, String action, String actor, String details) {
        AuditLog entry = AuditLog.builder()
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .actorUsername(actor)
                .details(details)
                .build();
        auditLogRepository.save(entry);
    }

    public List<AuditLogResponse> getAuditLogs(String entityType, Long entityId, String action, String actor) {
        List<AuditLog> logs;

        if (entityType != null && entityId != null) {
            logs = auditLogRepository.findAllByEntityTypeAndEntityId(entityType, entityId);
        } else if (entityType != null) {
            logs = auditLogRepository.findAllByEntityType(entityType);
        } else if (actor != null) {
            logs = auditLogRepository.findAllByActorUsername(actor);
        } else if (action != null) {
            logs = auditLogRepository.findAllByAction(action);
        } else {
            logs = auditLogRepository.findAll();
        }

        return logs.stream().map(AuditLogResponse::from).toList();
    }
}
