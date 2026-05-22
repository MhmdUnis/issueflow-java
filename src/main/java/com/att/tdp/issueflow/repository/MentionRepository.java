package com.att.tdp.issueflow.repository;

import com.att.tdp.issueflow.entity.Mention;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MentionRepository extends JpaRepository<Mention, Long> {

    List<Mention> findAllByMentionedUserIdOrderByCreatedAtDesc(Long userId);

    List<Mention> findAllByCommentId(Long commentId);

    void deleteAllByCommentId(Long commentId);
}
