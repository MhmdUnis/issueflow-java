package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.response.MentionPageResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.MentionRepository;
import com.att.tdp.issueflow.repository.UserRepository;
import com.att.tdp.issueflow.service.MentionService;
import com.att.tdp.issueflow.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MentionServiceTest {

    @Mock private MentionRepository mentionRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserService userService;

    @InjectMocks
    private MentionService mentionService;

    private User alice;
    private User bob;
    private Project project;
    private Ticket ticket;
    private Comment comment;
    private Mention mention;

    @BeforeEach
    void setUp() {
        alice = User.builder()
                .id(1L).username("alice").email("alice@example.com")
                .fullName("Alice").role(Role.DEVELOPER).passwordHash("hashed")
                .build();

        bob = User.builder()
                .id(2L).username("bob").email("bob@example.com")
                .fullName("Bob").role(Role.DEVELOPER).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(alice).deleted(false)
                .build();

        ticket = Ticket.builder()
                .id(1L).title("Fix bug").status(TicketStatus.TODO)
                .priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();

        comment = Comment.builder()
                .id(1L).content("Hey @bob, can you review this?")
                .ticket(ticket).author(alice).version(0L)
                .build();

        mention = Mention.builder()
                .id(1L).comment(comment).mentionedUser(bob)
                .build();
    }

    @Test
    void extractMentions_singleMention_returnsUsername() {
        Set<String> result = mentionService.extractMentions("Hey @bob, please review");
        assertThat(result).containsExactly("bob");
    }

    @Test
    void extractMentions_multipleMentions_returnsAll() {
        Set<String> result = mentionService.extractMentions("@alice and @bob should look at this");
        assertThat(result).containsExactlyInAnyOrder("alice", "bob");
    }

    @Test
    void extractMentions_noMentions_returnsEmpty() {
        Set<String> result = mentionService.extractMentions("No mentions here");
        assertThat(result).isEmpty();
    }

    @Test
    void extractMentions_nullContent_returnsEmpty() {
        Set<String> result = mentionService.extractMentions(null);
        assertThat(result).isEmpty();
    }

    @Test
    void syncMentions_existingUser_createsMention() {
        when(userRepository.findByUsernameIgnoreCase("bob")).thenReturn(Optional.of(bob));

        mentionService.syncMentions(comment);

        verify(mentionRepository).deleteAllByCommentId(1L);
        verify(mentionRepository).save(any(Mention.class));
    }

    @Test
    void syncMentions_nonexistentUser_skips() {
        when(userRepository.findByUsernameIgnoreCase("bob")).thenReturn(Optional.empty());

        mentionService.syncMentions(comment);

        verify(mentionRepository).deleteAllByCommentId(1L);
        verify(mentionRepository, never()).save(any());
    }

    @Test
    void deleteByCommentId_delegatesToRepository() {
        mentionService.deleteByCommentId(1L);
        verify(mentionRepository).deleteAllByCommentId(1L);
    }

    @Test
    void getMentionsForUser_validUser_returnsPagedResponse() {
        when(userService.findUserOrThrow(2L)).thenReturn(bob);
        when(mentionRepository.findAllByMentionedUserIdOrderByCreatedAtDesc(2L)).thenReturn(List.of(mention));
        when(mentionRepository.findAllByCommentId(1L)).thenReturn(List.of(mention));

        MentionPageResponse result = mentionService.getMentionsForUser(2L, 1, 20);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getData()).hasSize(1);
        assertThat(result.getData().get(0).getTicketId()).isEqualTo(1L);
        assertThat(result.getData().get(0).getContent()).isEqualTo("Hey @bob, can you review this?");
    }

    @Test
    void getMentionsForUser_invalidUser_throwsResourceNotFoundException() {
        when(userService.findUserOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("User not found with id: 99"));

        assertThatThrownBy(() -> mentionService.getMentionsForUser(99L, 1, 20))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
