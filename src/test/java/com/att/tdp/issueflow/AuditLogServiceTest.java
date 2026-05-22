package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.response.AuditLogResponse;
import com.att.tdp.issueflow.entity.AuditLog;
import com.att.tdp.issueflow.repository.AuditLogRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private AuditLogService auditLogService;

    private AuditLog ticketLog;
    private AuditLog projectLog;

    @BeforeEach
    void setUp() {
        ticketLog = AuditLog.builder()
                .id(1L).entityType("TICKET").entityId(1L)
                .action("CREATED").actorUsername("jdoe").details(null)
                .createdAt(LocalDateTime.now())
                .build();

        projectLog = AuditLog.builder()
                .id(2L).entityType("PROJECT").entityId(1L)
                .action("UPDATED").actorUsername("admin").details(null)
                .createdAt(LocalDateTime.now())
                .build();
    }

    @Test
    void log_savesEntryToRepository() {
        auditLogService.log("TICKET", 1L, "CREATED", null);

        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    void getAuditLogs_noFilter_returnsAll() {
        when(auditLogRepository.findAll()).thenReturn(List.of(ticketLog, projectLog));

        List<AuditLogResponse> result = auditLogService.getAuditLogs(null, null, null, null);

        assertThat(result).hasSize(2);
    }

    @Test
    void getAuditLogs_entityTypeOnly_filtersByType() {
        when(auditLogRepository.findAllByEntityType("TICKET")).thenReturn(List.of(ticketLog));

        List<AuditLogResponse> result = auditLogService.getAuditLogs("TICKET", null, null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEntityType()).isEqualTo("TICKET");
    }

    @Test
    void getAuditLogs_entityTypeAndId_filtersByBoth() {
        when(auditLogRepository.findAllByEntityTypeAndEntityId("TICKET", 1L))
                .thenReturn(List.of(ticketLog));

        List<AuditLogResponse> result = auditLogService.getAuditLogs("TICKET", 1L, null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEntityId()).isEqualTo(1L);
        assertThat(result.get(0).getAction()).isEqualTo("CREATED");
    }

    @Test
    void getAuditLogs_emptyResult_returnsEmptyList() {
        when(auditLogRepository.findAllByEntityTypeAndEntityId("TICKET", 99L))
                .thenReturn(List.of());

        List<AuditLogResponse> result = auditLogService.getAuditLogs("TICKET", 99L, null, null);

        assertThat(result).isEmpty();
    }
}
