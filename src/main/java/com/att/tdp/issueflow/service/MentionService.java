package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.response.CommentResponse;
import com.att.tdp.issueflow.dto.response.MentionPageResponse;
import com.att.tdp.issueflow.entity.Comment;
import com.att.tdp.issueflow.entity.Mention;
import com.att.tdp.issueflow.repository.MentionRepository;
import com.att.tdp.issueflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
@Service
@RequiredArgsConstructor
public class MentionService {

    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)");

    private final MentionRepository mentionRepository;
    private final UserRepository userRepository;
    private final UserService userService;

    @Transactional
    public void syncMentions(Comment comment) {
        mentionRepository.deleteAllByCommentId(comment.getId());

        Set<String> usernames = extractMentions(comment.getContent());
        for (String username : usernames) {
            userRepository.findByUsernameIgnoreCase(username).ifPresent(user -> {
                Mention mention = Mention.builder()
                        .comment(comment)
                        .mentionedUser(user)
                        .build();
                mentionRepository.save(mention);
            });
        }
    }

    @Transactional
    public void deleteByCommentId(Long commentId) {
        mentionRepository.deleteAllByCommentId(commentId);
    }

    public MentionPageResponse getMentionsForUser(Long userId, int page, int pageSize) {
        userService.findUserOrThrow(userId);
        List<Mention> allMentions = mentionRepository.findAllByMentionedUserIdOrderByCreatedAtDesc(userId);
        long total = allMentions.size();

        int fromIndex = Math.min((page - 1) * pageSize, (int) total);
        int toIndex = Math.min(fromIndex + pageSize, (int) total);
        List<Mention> paged = allMentions.subList(fromIndex, toIndex);

        List<CommentResponse> data = paged.stream().map(mention -> {
            Comment comment = mention.getComment();
            List<Mention> commentMentions = mentionRepository.findAllByCommentId(comment.getId());
            return CommentResponse.from(comment, commentMentions);
        }).toList();

        return MentionPageResponse.builder()
                .data(data)
                .total(total)
                .page(page)
                .build();
    }

    public Set<String> extractMentions(String content) {
        if (content == null) return Set.of();
        Matcher matcher = MENTION_PATTERN.matcher(content);
        Set<String> usernames = new java.util.HashSet<>();
        while (matcher.find()) {
            usernames.add(matcher.group(1));
        }
        return usernames;
    }
}
