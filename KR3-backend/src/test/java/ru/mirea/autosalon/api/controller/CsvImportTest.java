package ru.mirea.autosalon.api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.test.context.support.WithMockUser;
import ru.mirea.autosalon.api.domain.Car;
import ru.mirea.autosalon.api.domain.CarStatus;
import ru.mirea.autosalon.api.domain.Client;
import ru.mirea.autosalon.api.domain.RequestPriority;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;
import ru.mirea.autosalon.api.filter.RequestFilters;
import ru.mirea.autosalon.api.repository.CarRepository;
import ru.mirea.autosalon.api.repository.ClientRepository;
import ru.mirea.autosalon.api.repository.RequestRepository;
import ru.mirea.autosalon.api.service.RequestService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@WithMockUser(roles = "MANAGER")
class CsvImportTest {
    private static final AtomicInteger SERIAL = new AtomicInteger(100000);
    private static final String HEADER = "externalId,clientPhone,carVin,scheduledAt,durationMinutes,status,comment,callbackRequested,tags\n";
    @Autowired CsvController csv;
    @Autowired ClientRepository clients;
    @Autowired CarRepository cars;
    @Autowired RequestRepository requests;
    @Autowired RequestService service;

    @Test
    void previewRejectsUnavailableCarAndDoesNotWrite() {
        Fixture data = fixture("IN_SERVICE");
        long before = requests.count();
        var preview = csv.preview(file(HEADER + row("NEW-" + UUID.randomUUID(), data, data.time(), "описание")), "CREATE_ONLY");
        assertThat(preview.valid()).isZero();
        assertThat(preview.invalid()).isEqualTo(1);
        assertThat(preview.errors().getFirst().message()).contains("недоступен");
        assertThat(requests.count()).isEqualTo(before);
    }

    @Test
    void previewDetectsOverlapsInsideOneFile() {
        Fixture data = fixture("AVAILABLE");
        String rows = row("FIRST-" + UUID.randomUUID(), data, data.time(), "one")
                + row("SECOND-" + UUID.randomUUID(), data, data.time().plusMinutes(5), "two");
        var preview = csv.preview(file(HEADER + rows), "CREATE_ONLY");
        assertThat(preview.valid()).isEqualTo(1);
        assertThat(preview.invalid()).isEqualTo(1);
        assertThat(preview.errors().getFirst().message()).contains("пересекающаяся");
    }

    @Test
    void cancellationFreesLimitAndTimeForFollowingRow() {
        Fixture data = fixture("AVAILABLE");
        String cancelled = "CANCEL-" + UUID.randomUUID();
        seedRequest(data, cancelled, data.time());
        seedRequest(data, "OTHER-" + UUID.randomUUID(), data.time().plusHours(1));
        seedRequest(data, "OTHER-" + UUID.randomUUID(), data.time().plusHours(2));
        String created = "REPLACEMENT-" + UUID.randomUUID();
        var input = file(HEADER + row(cancelled, data, data.time(), "cancel").replace(",NEW,", ",CANCELLED,")
                + row(created, data, data.time(), "new"));

        var preview = csv.preview(input, "UPSERT");
        assertThat(preview.valid()).isEqualTo(2);
        assertThat(preview.invalid()).isZero();
        assertThat(requests.findByExternalIdIgnoreCase(cancelled).orElseThrow().getStatus()).isEqualTo(RequestStatus.NEW);
        var result = csv.apply(input, "UPSERT");
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.skipped()).isZero();
        assertThat(requests.findByExternalIdIgnoreCase(cancelled).orElseThrow().getStatus()).isEqualTo(RequestStatus.CANCELLED);
        assertThat(requests.findByExternalIdIgnoreCase(created)).isPresent();
    }

    @Test
    void invalidCancellationDoesNotFreeSlot() {
        Fixture data = fixture("AVAILABLE");
        String existing = "EXISTING-" + UUID.randomUUID();
        seedRequest(data, existing, data.time());
        var input = file(HEADER + row(existing, data, data.time(), "invalid").replace(",NEW,", ",NO_SHOW,")
                + row("NEW-" + UUID.randomUUID(), data, data.time(), "new"));
        var preview = csv.preview(input, "UPSERT");
        assertThat(preview.valid()).isZero();
        assertThat(preview.invalid()).isEqualTo(2);
    }

    @Test
    void rescheduledRowFreesOldTimeButOccupiesNewTime() {
        Fixture data = fixture("AVAILABLE");
        String existing = "MOVED-" + UUID.randomUUID();
        seedRequest(data, existing, data.time());
        String newId = "NEW-" + UUID.randomUUID();
        var input = file(HEADER + row(existing, data, data.time().plusHours(2), "moved")
                + row(newId, data, data.time(), "old time")
                + row("CONFLICT-" + UUID.randomUUID(), data, data.time().plusHours(2), "conflict"));
        var preview = csv.preview(input, "UPSERT");
        assertThat(preview.valid()).isEqualTo(2);
        assertThat(preview.invalid()).isEqualTo(1);
        var result = csv.apply(input, "UPSERT");
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
    }

    @Test
    void exportedFormulaLikeFieldsRoundTripInUpsert() throws Exception {
        Fixture data = fixture("AVAILABLE");
        String externalId = "-ROUND-" + UUID.randomUUID();
        String comment = "'=начинается с апострофа";
        TestDriveRequest request = new TestDriveRequest();
        request.setExternalId(externalId);
        request.setClient(data.client());
        request.setCar(data.car());
        request.setScheduledAt(data.time());
        request.setDurationMinutes(30);
        request.setStatus(RequestStatus.NEW);
        request.setPriority(RequestPriority.MEDIUM);
        request.setComment(comment);
        request.getTags().add("alpha|beta");
        request.getTags().add("path\\name");
        requests.saveAndFlush(request);
        byte[] exported = csv.export(new RequestFilters.Filter(externalId, null, null, null, null, null, "false", null, null)).getBody();
        var file = new MockMultipartFile("file", "requests.csv", "text/csv", exported);
        var preview = csv.preview(file, "UPSERT");
        assertThat(preview.valid()).isEqualTo(1);
        assertThat(preview.invalid()).isZero();
        var result = csv.apply(file, "UPSERT");
        assertThat(result.updated()).isEqualTo(1);
        assertThat(result.created()).isZero();
        assertThat(requests.findByExternalIdIgnoreCase(externalId).orElseThrow().getComment()).isEqualTo(comment);
        assertThat(service.get(request.getPublicId()).tags()).containsExactlyInAnyOrder("alpha|beta", "path\\name");
    }

    private Fixture fixture(String status) {
        int serial = SERIAL.incrementAndGet();
        Client client = new Client();
        client.setFullName("Проверочный клиент");
        client.setPhone("+7900" + String.format("%07d", serial));
        client.setEmail("csv-" + serial + "@example.org");
        client.setBirthDate(LocalDate.of(1990, 1, 1));
        client.setLicenseNumber("99" + String.format("%08d", serial));
        clients.saveAndFlush(client);
        Car car = new Car();
        car.setBrand("Тест");
        car.setModel("Модель");
        car.setManufactureYear(2024);
        car.setVin("XW7BF4FK10S" + String.format("%06d", serial));
        car.setColor("Серый");
        car.setPrice(new BigDecimal("100000.00"));
        car.setStatus(CarStatus.valueOf(status));
        cars.saveAndFlush(car);
        return new Fixture(client, car, LocalDate.now().plusDays(2).atTime(10, 0));
    }

    private void seedRequest(Fixture data, String id, LocalDateTime time) {
        TestDriveRequest request = new TestDriveRequest();
        request.setExternalId(id);
        request.setClient(data.client());
        request.setCar(data.car());
        request.setScheduledAt(time);
        request.setDurationMinutes(30);
        request.setStatus(RequestStatus.NEW);
        request.setPriority(RequestPriority.MEDIUM);
        requests.saveAndFlush(request);
    }

    private String row(String id, Fixture data, LocalDateTime time, String comment) {
        return id + "," + data.client().getPhone() + "," + data.car().getVin() + "," + time
                + ",30,NEW," + comment + ",false,tag\n";
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "test.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private record Fixture(Client client, Car car, LocalDateTime time) { }
}
