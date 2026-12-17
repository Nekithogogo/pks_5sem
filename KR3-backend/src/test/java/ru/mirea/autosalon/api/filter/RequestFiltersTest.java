package ru.mirea.autosalon.api.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class RequestFiltersTest {
    @Autowired CarRepository cars;
    @Autowired ClientRepository clients;
    @Autowired RequestRepository requests;

    @Test
    void filtersByStatusCarAndDuration() {
        Car car = new Car();
        car.setBrand("Toyota");
        car.setModel("Camry");
        car.setManufactureYear(2024);
        car.setVin("XW7BF4FK10S123451");
        car.setColor("Белый");
        car.setPrice(new BigDecimal("3000000"));
        car.setStatus(CarStatus.AVAILABLE);
        cars.save(car);

        Client client = new Client();
        client.setFullName("Иванов Иван");
        client.setPhone("+79161234501");
        client.setBirthDate(LocalDate.of(1990, 1, 1));
        client.setLicenseNumber("7712345601");
        clients.save(client);

        TestDriveRequest request = new TestDriveRequest();
        request.setExternalId("TD-1");
        request.setCar(car);
        request.setClient(client);
        request.setScheduledAt(LocalDateTime.now().plusDays(1));
        request.setDurationMinutes(60);
        request.setStatus(RequestStatus.NEW);
        request.setPriority(RequestPriority.MEDIUM);
        request.getTags().add("срочный");
        requests.saveAndFlush(request);

        var matching = new RequestFilters.Filter("иванов", car.getPublicId(), RequestStatus.NEW, false,
                RequestPriority.MEDIUM, null, "false", 45, 90);
        assertThat(requests.findAll(RequestFilters.from(matching))).hasSize(1);

        var other = new RequestFilters.Filter("иванов", car.getPublicId(), RequestStatus.COMPLETED, null,
                null, null, "false", null, null);
        assertThat(requests.findAll(RequestFilters.from(other))).isEmpty();

        var byTag = new RequestFilters.Filter(null, null, null, null, null, "Срочный", "all", null, null);
        var sortedByClient = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "client.fullName"));
        assertThat(requests.findAll(RequestFilters.from(byTag), sortedByClient).getContent()).hasSize(1);
    }
}
