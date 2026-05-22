package com.att.tdp.issueflow.comment.mention;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MentionRepository extends JpaRepository<Mention, Long> {
    List<Mention> findAllByCommentId(Long commentId);
    void deleteAllByCommentId(Long commentId);
    List<Mention> findAllByUserId(Long userId, Sort sort);
}
