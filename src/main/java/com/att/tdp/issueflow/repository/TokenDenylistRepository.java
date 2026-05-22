package com.att.tdp.issueflow.repository;

import com.att.tdp.issueflow.entity.TokenDenylist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface TokenDenylistRepository extends JpaRepository<TokenDenylist, Long> {
    boolean existsByToken(String token);
    void deleteByExpiresAtBefore(LocalDateTime now);
}
