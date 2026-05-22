package com.att.tdp.issueflow.dto.response;

import com.att.tdp.issueflow.entity.Mention;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class MentionResponse {

    private Long id;
    private Long commentId;
    private Long ticketId;
    private Long mentionedUserId;
    private LocalDateTime createdAt;

    public static MentionResponse from(Mention mention) {
        return MentionResponse.builder()
                .id(mention.getId())
                .commentId(mention.getComment().getId())
                .ticketId(mention.getComment().getTicket().getId())
                .mentionedUserId(mention.getMentionedUser().getId())
                .createdAt(mention.getCreatedAt())
                .build();
    }
}
