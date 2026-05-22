package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.response.CsvImportResponse;
import com.att.tdp.issueflow.dto.response.TicketResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.CsvService;
import com.att.tdp.issueflow.service.ProjectService;
import com.att.tdp.issueflow.service.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CsvServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private ProjectService projectService;
    @Mock private TicketService ticketService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private CsvService csvService;

    private User owner;
    private Project project;
    private Ticket ticket;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.ADMIN).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(owner).deleted(false)
                .build();

        ticket = Ticket.builder()
                .id(1L).title("Fix bug").description("A bug")
                .status(TicketStatus.TODO).priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();
    }

    @Test
    void exportTickets_validProject_returnsCsvBytes() {
        when(projectService.findActiveOrThrow(1L)).thenReturn(project);
        when(ticketRepository.findAllByProjectIdAndDeletedFalse(1L)).thenReturn(List.of(ticket));

        byte[] result = csvService.exportTickets(1L);

        assertThat(result).isNotEmpty();
        String csv = new String(result);
        assertThat(csv).contains("id,title");
        assertThat(csv).contains("Fix bug");
        assertThat(csv).contains("HIGH");
    }

    @Test
    void exportTickets_emptyProject_returnsCsvHeaderOnly() {
        when(projectService.findActiveOrThrow(1L)).thenReturn(project);
        when(ticketRepository.findAllByProjectIdAndDeletedFalse(1L)).thenReturn(List.of());

        byte[] result = csvService.exportTickets(1L);

        String csv = new String(result);
        assertThat(csv).contains("id,title");
        assertThat(csv.lines().count()).isEqualTo(1);
    }

    @Test
    void importTickets_validCsv_importsAllRows() {
        String csvContent = "title,description,priority,type,assigneeId,dueDate\n"
                + "Bug fix,desc,HIGH,BUG,,\n"
                + "New feature,feat desc,LOW,FEATURE,,\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "tickets.csv", "text/csv", csvContent.getBytes());

        when(projectService.findActiveOrThrow(1L)).thenReturn(project);
        when(ticketService.createTicket(any())).thenReturn(
                TicketResponse.builder().id(1L).title("Bug fix")
                        .status(TicketStatus.TODO).priority(TicketPriority.HIGH)
                        .type(TicketType.BUG).projectId(1L).version(0L).build());

        CsvImportResponse response = csvService.importTickets(1L, file);

        assertThat(response.getImportedCount()).isEqualTo(2);
        assertThat(response.getFailedCount()).isEqualTo(0);
        assertThat(response.getErrors()).isEmpty();
        verify(ticketService, times(2)).createTicket(any());
    }

    @Test
    void importTickets_partiallyInvalidCsv_reportsFailures() {
        String csvContent = "title,description,priority,type,assigneeId,dueDate\n"
                + "Bug fix,desc,HIGH,BUG,,\n"
                + "Bad row,desc,INVALID_PRIORITY,BUG,,\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "tickets.csv", "text/csv", csvContent.getBytes());

        when(projectService.findActiveOrThrow(1L)).thenReturn(project);
        when(ticketService.createTicket(any()))
                .thenReturn(TicketResponse.builder().id(1L).title("Bug fix")
                        .status(TicketStatus.TODO).priority(TicketPriority.HIGH)
                        .type(TicketType.BUG).projectId(1L).version(0L).build())
                .thenThrow(new IllegalArgumentException("No enum constant"));

        CsvImportResponse response = csvService.importTickets(1L, file);

        assertThat(response.getImportedCount()).isEqualTo(1);
        assertThat(response.getFailedCount()).isEqualTo(1);
        assertThat(response.getErrors()).hasSize(1);
    }

    @Test
    void importTickets_emptyCsv_returnsZeroCounts() {
        String csvContent = "title,description,priority,type,assigneeId,dueDate\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "tickets.csv", "text/csv", csvContent.getBytes());

        when(projectService.findActiveOrThrow(1L)).thenReturn(project);

        CsvImportResponse response = csvService.importTickets(1L, file);

        assertThat(response.getImportedCount()).isEqualTo(0);
        assertThat(response.getFailedCount()).isEqualTo(0);
    }
}
