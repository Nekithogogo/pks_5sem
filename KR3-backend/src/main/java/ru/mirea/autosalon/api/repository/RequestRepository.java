package ru.mirea.autosalon.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequestRepository
        extends JpaRepository<TestDriveRequest, Long>, JpaSpecificationExecutor<TestDriveRequest> {
    Optional<TestDriveRequest> findByPublicId(UUID publicId);

    Optional<TestDriveRequest> findByExternalIdIgnoreCase(String externalId);

    List<TestDriveRequest> findByStatusInAndClientId(Collection<RequestStatus> statuses, Long clientId);

    List<TestDriveRequest> findByStatusInAndCarId(Collection<RequestStatus> statuses, Long carId);

    List<TestDriveRequest> findAllByArchivedFalse();

    long countByArchivedTrue();
}
