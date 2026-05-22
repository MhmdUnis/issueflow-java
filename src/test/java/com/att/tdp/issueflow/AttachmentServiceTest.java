package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.response.AttachmentResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.AttachmentRepository;
import com.att.tdp.issueflow.service.AttachmentService;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.TicketService;
import com.att.tdp.issueflow.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    @TempDir
    Path tempDir;

    @Mock private AttachmentRepository attachmentRepository;
    @Mock private TicketService ticketService;
    @Mock private UserService userService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private AttachmentService attachmentService;

    private User uploader;
    private Project project;
    private Ticket ticket;
    private Attachment attachment;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(attachmentService, "uploadDir", tempDir.toString());

        uploader = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.DEVELOPER).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(uploader).deleted(false)
                .build();

        ticket = Ticket.builder()
                .id(1L).title("Fix bug").status(TicketStatus.TODO)
                .priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();

        attachment = Attachment.builder()
                .id(1L).originalFilename("report.pdf").storedFilename("uuid-report.pdf")
                .contentType("application/pdf").fileSize(1024L)
                .ticket(ticket).uploadedBy(uploader)
                .build();
    }

    @Test
    void getAttachments_returnsListForTicket() {
        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(attachmentRepository.findAllByTicketId(1L)).thenReturn(List.of(attachment));

        List<AttachmentResponse> result = attachmentService.getAttachments(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOriginalFilename()).isEqualTo("report.pdf");
    }

    @Test
    void uploadAttachment_validFile_savesAndReturns() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", new byte[1024]);

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(userService.findUserOrThrow(1L)).thenReturn(uploader);
        when(attachmentRepository.save(any(Attachment.class))).thenReturn(attachment);

        AttachmentResponse result = attachmentService.uploadAttachment(1L, file, 1L);

        assertThat(result.getContentType()).isEqualTo("application/pdf");
        verify(attachmentRepository).save(any(Attachment.class));
    }

    @Test
    void uploadAttachment_disallowedType_throwsBusinessRuleException() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "script.sh", "application/x-sh", new byte[100]);

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(userService.findUserOrThrow(1L)).thenReturn(uploader);

        assertThatThrownBy(() -> attachmentService.uploadAttachment(1L, file, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void uploadAttachment_tooLarge_throwsBusinessRuleException() {
        byte[] bigContent = new byte[11 * 1024 * 1024];
        MockMultipartFile file = new MockMultipartFile(
                "file", "big.pdf", "application/pdf", bigContent);

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(userService.findUserOrThrow(1L)).thenReturn(uploader);

        assertThatThrownBy(() -> attachmentService.uploadAttachment(1L, file, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("10 MB");
    }

    @Test
    void deleteAttachment_deletesFileAndRecord() throws Exception {
        Path storedFile = tempDir.resolve("uuid-report.pdf");
        storedFile.toFile().createNewFile();

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(attachmentRepository.findByIdAndTicketId(1L, 1L)).thenReturn(Optional.of(attachment));

        attachmentService.deleteAttachment(1L, 1L);

        verify(attachmentRepository).delete(attachment);
        assertThat(storedFile).doesNotExist();
    }

    @Test
    void deleteAttachment_notFound_throwsResourceNotFoundException() {
        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(attachmentRepository.findByIdAndTicketId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attachmentService.deleteAttachment(1L, 99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
