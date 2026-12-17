package ru.mirea.autosalon.api.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import ru.mirea.autosalon.api.domain.Car;
import ru.mirea.autosalon.api.domain.CarStatus;
import ru.mirea.autosalon.api.domain.Client;
import ru.mirea.autosalon.api.domain.RequestPriority;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;
import ru.mirea.autosalon.api.repository.CarRepository;
import ru.mirea.autosalon.api.repository.ClientRepository;
import ru.mirea.autosalon.api.repository.RequestRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class RequestTimeTest {
    @Autowired ClientRepository clients;
    @Autowired CarRepository cars;
    @Autowired RequestRepository requests;
    @Autowired JdbcTemplate jdbc;

    @Test
    void scheduledTimeIsStoredAsTheSameLocalTime() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        int digits = Integer.parseInt(suffix, 16) % 1000000;
        Client client = new Client();
        client.setFullName("Клиент проверки времени");
        client.setPhone("+7901" + String.format("%07d", digits));
        client.setEmail("time-" + suffix + "@example.org");
        client.setBirthDate(LocalDate.of(1990, 1, 1));
        client.setLicenseNumber("88" + String.format("%08d", digits));
        clients.saveAndFlush(client);
        Car car = new Car();
        car.setBrand("Время");
        car.setModel("Проверка");
        car.setManufactureYear(2024);
        car.setVin("XW7BF4FK10S" + String.format("%06d", digits));
        car.setColor("Белый");
        car.setPrice(new BigDecimal("100000.00"));
        car.setStatus(CarStatus.AVAILABLE);
        cars.saveAndFlush(car);
        TestDriveRequest request = new TestDriveRequest();
        request.setExternalId("TIME-" + UUID.randomUUID());
        request.setClient(client);
        request.setCar(car);
        request.setScheduledAt(LocalDate.now().plusDays(2).atTime(10, 30));
        request.setDurationMinutes(30);
        request.setStatus(RequestStatus.NEW);
        request.setPriority(RequestPriority.MEDIUM);
        requests.saveAndFlush(request);

        LocalDateTime stored = jdbc.queryForObject("SELECT scheduled_at FROM test_drive_requests WHERE external_id = ?",
                (row, index) -> row.getObject(1, LocalDateTime.class), request.getExternalId());
        assertThat(stored).isEqualTo(request.getScheduledAt());
    }
}
