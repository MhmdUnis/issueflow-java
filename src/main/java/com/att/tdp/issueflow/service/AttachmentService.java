package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.response.AttachmentResponse;
import com.att.tdp.issueflow.entity.Attachment;
import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.AttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttachmentService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "application/pdf", "text/plain"
    );

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    @Value("${attachment.upload-dir}")
    private String uploadDir;

    private final AttachmentRepository attachmentRepository;
    private final TicketService ticketService;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public List<AttachmentResponse> getAttachments(Long ticketId) {
        ticketService.findActiveOrThrow(ticketId);
        return attachmentRepository.findAllByTicketId(ticketId).stream()
                .map(AttachmentResponse::from)
                .toList();
    }

    public AttachmentResponse uploadAttachment(Long ticketId, MultipartFile file, Long uploadedById) {
        Ticket ticket = ticketService.findActiveOrThrow(ticketId);
        User uploader = userService.findUserOrThrow(uploadedById);

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new BusinessRuleException("File type not allowed: " + contentType);
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessRuleException("File size exceeds the 10 MB limit");
        }

        String originalFilename = file.getOriginalFilename();
        String extension = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf('.'))
                : "";
        String storedFilename = UUID.randomUUID() + extension;

        try {
            Path dir = Paths.get(uploadDir);
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(storedFilename).toFile());
        } catch (IOException e) {
            throw new BusinessRuleException("Failed to store file: " + e.getMessage());
        }

        Attachment attachment = Attachment.builder()
                .originalFilename(originalFilename)
                .storedFilename(storedFilename)
                .contentType(contentType)
                .fileSize(file.getSize())
                .ticket(ticket)
                .uploadedBy(uploader)
                .build();

        AttachmentResponse response = AttachmentResponse.from(attachmentRepository.save(attachment));
        auditLogService.log("TICKET", ticketId, "ATTACHMENT_UPLOADED", originalFilename);
        return response;
    }

    public Resource downloadAttachment(Long ticketId, Long attachmentId) {
        ticketService.findActiveOrThrow(ticketId);
        Attachment attachment = findOrThrow(ticketId, attachmentId);

        try {
            Path filePath = Paths.get(uploadDir).resolve(attachment.getStoredFilename());
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists()) {
                throw new ResourceNotFoundException("File not found on disk for attachment id: " + attachmentId);
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new ResourceNotFoundException("File not found for attachment id: " + attachmentId);
        }
    }

    public String getContentType(Long ticketId, Long attachmentId) {
        return findOrThrow(ticketId, attachmentId).getContentType();
    }

    public String getOriginalFilename(Long ticketId, Long attachmentId) {
        return findOrThrow(ticketId, attachmentId).getOriginalFilename();
    }

    public void deleteAttachment(Long ticketId, Long attachmentId) {
        ticketService.findActiveOrThrow(ticketId);
        Attachment attachment = findOrThrow(ticketId, attachmentId);

        try {
            Path filePath = Paths.get(uploadDir).resolve(attachment.getStoredFilename());
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            throw new BusinessRuleException("Failed to delete file: " + e.getMessage());
        }

        attachmentRepository.delete(attachment);
        auditLogService.log("TICKET", ticketId, "ATTACHMENT_DELETED", attachment.getOriginalFilename());
    }

    private Attachment findOrThrow(Long ticketId, Long attachmentId) {
        return attachmentRepository.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attachment not found with id: " + attachmentId + " for ticket: " + ticketId));
    }
}
