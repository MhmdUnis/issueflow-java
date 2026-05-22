package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.request.CreateCommentRequest;
import com.att.tdp.issueflow.dto.request.UpdateCommentRequest;
import com.att.tdp.issueflow.dto.response.CommentResponse;
import com.att.tdp.issueflow.entity.Comment;
import com.att.tdp.issueflow.entity.Mention;
import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.CommentRepository;
import com.att.tdp.issueflow.repository.MentionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final MentionRepository mentionRepository;
    private final TicketService ticketService;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final MentionService mentionService;

    public List<CommentResponse> getCommentsByTicket(Long ticketId) {
        ticketService.findActiveOrThrow(ticketId);
        return commentRepository.findAllByTicketId(ticketId).stream()
                .map(c -> CommentResponse.from(c, mentionRepository.findAllByCommentId(c.getId())))
                .toList();
    }

    public CommentResponse createComment(Long ticketId, CreateCommentRequest request) {
        Ticket ticket = ticketService.findActiveOrThrow(ticketId);
        User author = userService.findUserOrThrow(request.getAuthorId());

        Comment comment = Comment.builder()
                .content(request.getContent())
                .ticket(ticket)
                .author(author)
                .build();

        Comment saved = commentRepository.save(comment);
        mentionService.syncMentions(saved);
        List<Mention> mentions = mentionRepository.findAllByCommentId(saved.getId());
        auditLogService.log("COMMENT", saved.getId(), "CREATED", null);
        return CommentResponse.from(saved, mentions);
    }

    public CommentResponse updateComment(Long commentId, UpdateCommentRequest request) {
        Comment comment = findOrThrow(commentId);

        comment.setContent(request.getContent());
        Comment saved = commentRepository.save(comment);
        mentionService.syncMentions(saved);
        List<Mention> mentions = mentionRepository.findAllByCommentId(saved.getId());
        auditLogService.log("COMMENT", commentId, "UPDATED", null);
        return CommentResponse.from(saved, mentions);
    }

    public void deleteComment(Long commentId) {
        Comment comment = findOrThrow(commentId);
        mentionService.deleteByCommentId(commentId);
        commentRepository.delete(comment);
        auditLogService.log("COMMENT", commentId, "DELETED", null);
    }

    private Comment findOrThrow(Long id) {
        return commentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found with id: " + id));
    }
}
