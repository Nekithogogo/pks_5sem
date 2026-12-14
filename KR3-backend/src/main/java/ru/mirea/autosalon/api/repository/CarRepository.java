package ru.mirea.autosalon.api.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.mirea.autosalon.api.domain.Car;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CarRepository extends JpaRepository<Car, Long> {
    Optional<Car> findByPublicId(UUID publicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Car> findWithLockByPublicId(UUID publicId);

    Optional<Car> findByVinIgnoreCase(String vin);

    List<Car> findAllByOrderByBrandAscModelAsc();
}
