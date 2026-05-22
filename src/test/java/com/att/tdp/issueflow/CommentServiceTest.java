package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.CreateCommentRequest;
import com.att.tdp.issueflow.dto.request.UpdateCommentRequest;
import com.att.tdp.issueflow.dto.response.CommentResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.CommentRepository;
import com.att.tdp.issueflow.repository.MentionRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.CommentService;
import com.att.tdp.issueflow.service.MentionService;
import com.att.tdp.issueflow.service.TicketService;
import com.att.tdp.issueflow.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock private CommentRepository commentRepository;
    @Mock private MentionRepository mentionRepository;
    @Mock private TicketService ticketService;
    @Mock private UserService userService;
    @Mock private AuditLogService auditLogService;
    @Mock private MentionService mentionService;

    @InjectMocks
    private CommentService commentService;

    private User author;
    private Project project;
    private Ticket ticket;
    private Comment comment;

    @BeforeEach
    void setUp() {
        author = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.DEVELOPER).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(author).deleted(false)
                .build();

        ticket = Ticket.builder()
                .id(1L).title("Fix bug").status(TicketStatus.TODO)
                .priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();

        comment = Comment.builder()
                .id(1L).content("This is a comment").ticket(ticket).author(author).version(0L)
                .build();
    }

    @Test
    void getCommentsByTicket_returnsAllForTicket() {
        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(commentRepository.findAllByTicketId(1L)).thenReturn(List.of(comment));
        when(mentionRepository.findAllByCommentId(1L)).thenReturn(List.of());

        List<CommentResponse> result = commentService.getCommentsByTicket(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).isEqualTo("This is a comment");
    }

    @Test
    void getCommentsByTicket_invalidTicket_throwsResourceNotFoundException() {
        when(ticketService.findActiveOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("Ticket not found with id: 99"));

        assertThatThrownBy(() -> commentService.getCommentsByTicket(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createComment_valid_savesAndReturns() {
        CreateCommentRequest request = new CreateCommentRequest();
        request.setContent("This is a comment");
        request.setAuthorId(1L);

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(userService.findUserOrThrow(1L)).thenReturn(author);
        when(commentRepository.save(any(Comment.class))).thenReturn(comment);
        when(mentionRepository.findAllByCommentId(1L)).thenReturn(List.of());

        CommentResponse result = commentService.createComment(1L, request);

        assertThat(result.getContent()).isEqualTo("This is a comment");
        assertThat(result.getAuthorId()).isEqualTo(1L);
        verify(commentRepository).save(any(Comment.class));
    }

    @Test
    void createComment_invalidTicket_throwsResourceNotFoundException() {
        CreateCommentRequest request = new CreateCommentRequest();
        request.setContent("hello");
        request.setAuthorId(1L);

        when(ticketService.findActiveOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("Ticket not found with id: 99"));

        assertThatThrownBy(() -> commentService.createComment(99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createComment_invalidAuthor_throwsResourceNotFoundException() {
        CreateCommentRequest request = new CreateCommentRequest();
        request.setContent("hello");
        request.setAuthorId(99L);

        when(ticketService.findActiveOrThrow(1L)).thenReturn(ticket);
        when(userService.findUserOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("User not found with id: 99"));

        assertThatThrownBy(() -> commentService.createComment(1L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateComment_updatesContent() {
        UpdateCommentRequest request = new UpdateCommentRequest();
        request.setContent("Updated content");

        when(commentRepository.findById(1L)).thenReturn(Optional.of(comment));
        when(commentRepository.save(any(Comment.class))).thenReturn(comment);
        when(mentionRepository.findAllByCommentId(1L)).thenReturn(List.of());

        commentService.updateComment(1L, request);

        assertThat(comment.getContent()).isEqualTo("Updated content");
        verify(commentRepository).save(comment);
    }

    @Test
    void updateComment_notFound_throwsResourceNotFoundException() {
        UpdateCommentRequest request = new UpdateCommentRequest();
        request.setContent("Updated");

        when(commentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commentService.updateComment(99L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteComment_deletesSuccessfully() {
        when(commentRepository.findById(1L)).thenReturn(Optional.of(comment));

        commentService.deleteComment(1L);

        verify(commentRepository).delete(comment);
    }

    @Test
    void deleteComment_notFound_throwsResourceNotFoundException() {
        when(commentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commentService.deleteComment(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateComment_simultaneousUpdate_throwsOptimisticLockingException() {
        UpdateCommentRequest request = new UpdateCommentRequest();
        request.setContent("Concurrent update");

        when(commentRepository.findById(1L)).thenReturn(Optional.of(comment));
        when(commentRepository.save(any(Comment.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Comment.class, 1L));

        assertThatThrownBy(() -> commentService.updateComment(1L, request))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
