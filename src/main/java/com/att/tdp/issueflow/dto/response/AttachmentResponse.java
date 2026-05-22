package com.att.tdp.issueflow.dto.response;

import com.att.tdp.issueflow.entity.Attachment;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AttachmentResponse {

    private Long id;
    private String originalFilename;
    private String contentType;
    private Long fileSize;
    private Long ticketId;
    private Long uploadedById;
    private LocalDateTime createdAt;

    public static AttachmentResponse from(Attachment attachment) {
        return AttachmentResponse.builder()
                .id(attachment.getId())
                .originalFilename(attachment.getOriginalFilename())
                .contentType(attachment.getContentType())
                .fileSize(attachment.getFileSize())
                .ticketId(attachment.getTicket().getId())
                .uploadedById(attachment.getUploadedBy().getId())
                .createdAt(attachment.getCreatedAt())
                .build();
    }
}
