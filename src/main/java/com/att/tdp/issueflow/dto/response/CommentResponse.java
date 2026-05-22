package com.att.tdp.issueflow.dto.response;

import com.att.tdp.issueflow.entity.Comment;
import com.att.tdp.issueflow.entity.Mention;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class CommentResponse {

    private Long id;
    private String content;
    private Long ticketId;
    private Long authorId;
    private Long version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<MentionedUserInfo> mentionedUsers;

    @Data
    @Builder
    public static class MentionedUserInfo {
        private Long id;
        private String username;
        private String fullName;
    }

    public static CommentResponse from(Comment comment, List<Mention> mentions) {
        List<MentionedUserInfo> mentionedUsers = mentions.stream()
                .map(m -> MentionedUserInfo.builder()
                        .id(m.getMentionedUser().getId())
                        .username(m.getMentionedUser().getUsername())
                        .fullName(m.getMentionedUser().getFullName())
                        .build())
                .toList();

        return CommentResponse.builder()
                .id(comment.getId())
                .content(comment.getContent())
                .ticketId(comment.getTicket().getId())
                .authorId(comment.getAuthor().getId())
                .version(comment.getVersion())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .mentionedUsers(mentionedUsers)
                .build();
    }
}
