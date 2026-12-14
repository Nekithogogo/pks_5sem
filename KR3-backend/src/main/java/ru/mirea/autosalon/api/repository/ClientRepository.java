package ru.mirea.autosalon.api.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.mirea.autosalon.api.domain.Client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, Long> {
    Optional<Client> findByPublicId(UUID publicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Client> findWithLockByPublicId(UUID publicId);

    Optional<Client> findByPhone(String phone);

    List<Client> findAllByOrderByFullNameAsc();
}
