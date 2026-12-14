package ru.mirea.autosalon.api.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.mirea.autosalon.api.domain.RefreshSession;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByTokenHash(String tokenHash);

    List<RefreshSession> findAllByUserIdAndRevokedAtIsNull(UUID userId);

    long deleteByExpiresAtBefore(Instant threshold);

    default void revokeAllForUser(UUID userId, Instant now) {
        findAllByUserIdAndRevokedAtIsNull(userId).forEach(session -> session.setRevokedAt(now));
    }
}
