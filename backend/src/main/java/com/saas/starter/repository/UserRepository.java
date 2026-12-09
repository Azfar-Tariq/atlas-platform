package com.saas.starter.repository;

import com.saas.starter.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    @Query("""
            select u from RefreshToken s join s.user u
            where s.id = :sessionId and u.id = :userId and u.status = 'ACTIVE' and s.expiresAt > :now
            """)
    Optional<User> activeSessionUser(Long sessionId, Long userId, LocalDateTime now);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
