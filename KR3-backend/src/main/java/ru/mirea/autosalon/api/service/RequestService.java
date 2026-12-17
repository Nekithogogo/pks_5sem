package ru.mirea.autosalon.api.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.autosalon.api.domain.Car;
import ru.mirea.autosalon.api.domain.Client;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;
import ru.mirea.autosalon.api.dto.AutosalonDtos.Analytics;
import ru.mirea.autosalon.api.dto.AutosalonDtos.NamedCount;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestView;
import ru.mirea.autosalon.api.error.BadRequestException;
import ru.mirea.autosalon.api.error.ConflictException;
import ru.mirea.autosalon.api.error.NotFoundException;
import ru.mirea.autosalon.api.filter.RequestFilters;
import ru.mirea.autosalon.api.repository.CarRepository;
import ru.mirea.autosalon.api.repository.ClientRepository;
import ru.mirea.autosalon.api.repository.RequestRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class RequestService {
    private static final List<RequestStatus> ACTIVE = List.of(RequestStatus.NEW, RequestStatus.CONFIRMED);
    private final RequestRepository requests;
    private final CarRepository cars;
    private final ClientRepository clients;
    private final RequestRules rules;
    private final AuditService audit;

    public RequestService(RequestRepository requests, CarRepository cars, ClientRepository clients,
                          RequestRules rules, AuditService audit) {
        this.requests = requests;
        this.cars = cars;
        this.clients = clients;
        this.rules = rules;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<RequestView> search(RequestFilters.Filter filter, Pageable page) {
        return requests.findAll(RequestFilters.from(filter), page).map(this::view);
    }

    @Transactional(readOnly = true)
    public RequestView get(UUID id) {
        return view(require(id));
    }

    @Transactional
    public RequestView create(RequestInput input) {
        TestDriveRequest request = new TestDriveRequest();
        apply(request, input, false);
        requests.saveAndFlush(request);
        audit.record("REQUEST_CREATED", "REQUEST", request.getPublicId(), "Создана заявка", Map.of());
        return view(request);
    }

    @Transactional
    public RequestView update(UUID id, RequestInput input) {
        TestDriveRequest request = require(id);
        apply(request, input, true);
        requests.flush();
        audit.record("REQUEST_UPDATED", "REQUEST", id, "Изменена заявка", Map.of());
        return view(request);
    }

    @Transactional(readOnly = true)
    public void validateImport(RequestInput input, UUID existingId, List<ImportRow> previous) {
        TestDriveRequest request = existingId == null ? new TestDriveRequest() : require(existingId);
        validate(request, input, existingId != null, false, previous);
    }

    public record ImportRow(long number, UUID existingId, RequestInput input) {
    }

    @Transactional
    public RequestView archive(UUID id, boolean value) {
        TestDriveRequest request = require(id);
        request.setArchived(value);
        request.setArchivedAt(value ? Instant.now() : null);
        requests.flush();
        audit.record(value ? "REQUEST_ARCHIVED" : "REQUEST_RESTORED", "REQUEST", id,
                value ? "Заявка архивирована" : "Заявка восстановлена", Map.of());
        return view(request);
    }

    @Transactional
    public void permanent(UUID id) {
        TestDriveRequest request = require(id);
        requests.delete(request);
        requests.flush();
        audit.record("REQUEST_DELETED", "REQUEST", id, "Заявка удалена", Map.of());
    }

    public TestDriveRequest require(UUID id) {
        return requests.findByPublicId(id).orElseThrow(() -> new NotFoundException("Заявка не найдена"));
    }

    private void apply(TestDriveRequest request, RequestInput input, boolean update) {
        Resolved resolved = validate(request, input, update, true, List.of());
        request.setClient(resolved.client());
        request.setCar(resolved.car());
        request.setExternalId(input.externalId().strip());
        request.setScheduledAt(input.scheduledAt());
        request.setDurationMinutes(input.durationMinutes());
        request.setStatus(input.status());
        request.setComment(input.comment());
        request.setCallbackRequested(input.callbackRequested());
        request.setPriority(rules.priority(input.status(), input.callbackRequested()));
        Set<String> tags = new LinkedHashSet<>();
        if (input.tags() != null) {
            for (String tag : input.tags()) tags.add(tag.strip().toLowerCase(Locale.ROOT));
        }
        request.setTags(tags);
    }

    private Resolved validate(TestDriveRequest request, RequestInput input, boolean update, boolean lock,
                              List<ImportRow> previous) {
        checkInput(request, input, update);
        Client client = findClient(input.clientId(), lock);
        Car car = findCar(input.carId(), lock);
        boolean scheduleChanged = !update
                || !Objects.equals(request.getScheduledAt(), input.scheduledAt())
                || request.getDurationMinutes() != input.durationMinutes()
                || !Objects.equals(request.getCar().getId(), car.getId());
        if (scheduleChanged) {
            if (!car.isAvailableForTestDrive()) throw new BadRequestException("Автомобиль недоступен");
            validateSchedule(input.scheduledAt(), input.durationMinutes());
        }
        if (update && request.getStatus() != input.status()) {
            validateStatusChange(request.getStatus(), input);
        }
        if (update && scheduleChanged && !ACTIVE.contains(request.getStatus())) {
            throw new BadRequestException("Закрытую заявку менять нельзя");
        }
        if (scheduleChanged) {
            checkTimeIsFree(request, input, client, car, update, previous);
        }
        return new Resolved(client, car);
    }

    private void checkInput(TestDriveRequest request, RequestInput input, boolean update) {
        if (!update && input.status() != RequestStatus.NEW)
            throw new BadRequestException("Новая заявка создаётся со статусом NEW");
        if (update && (input.version() == null || input.version() != request.getVersion()))
            throw new ConflictException("Заявка изменена, обновите данные");
        if (update && request.isArchived())
            throw new BadRequestException("Архивную заявку нельзя изменять");
        if (update && !request.getClient().getPublicId().equals(input.clientId()))
            throw new BadRequestException("Клиента заявки менять нельзя");
        if (input.tags() != null && input.tags().size() > 20)
            throw new BadRequestException("Допустимо не более 20 тегов");
        requests.findByExternalIdIgnoreCase(input.externalId().strip())
                .filter(other -> !Objects.equals(other.getId(), request.getId()))
                .ifPresent(other -> {
                    throw new ConflictException("Номер заявки уже используется");
                });
    }

    private Client findClient(UUID id, boolean lock) {
        Optional<Client> client = lock ? clients.findWithLockByPublicId(id) : clients.findByPublicId(id);
        return client.orElseThrow(() -> new BadRequestException("Клиент не найден"));
    }

    private Car findCar(UUID id, boolean lock) {
        Optional<Car> car = lock ? cars.findWithLockByPublicId(id) : cars.findByPublicId(id);
        return car.orElseThrow(() -> new BadRequestException("Автомобиль не найден"));
    }

    private void checkTimeIsFree(TestDriveRequest request, RequestInput input, Client client, Car car,
                                 boolean update, List<ImportRow> previous) {
        Set<UUID> replaced = previous.stream()
                .map(ImportRow::existingId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Predicate<TestDriveRequest> isOther = item -> !Objects.equals(item.getId(), request.getId())
                && !replaced.contains(item.getPublicId());
        List<TestDriveRequest> activeForClient = requests.findByStatusInAndClientId(ACTIVE, client.getId()).stream()
                .filter(isOther)
                .toList();
        List<ImportRow> pendingActive = previous.stream()
                .filter(row -> ACTIVE.contains(row.input().status()))
                .toList();
        long pendingForClient = pendingActive.stream()
                .filter(row -> row.input().clientId().equals(input.clientId()))
                .count();
        if (!update && activeForClient.size() + pendingForClient >= 3)
            throw new BadRequestException("У клиента уже три активные заявки");

        LocalDateTime start = input.scheduledAt();
        LocalDateTime end = start.plusMinutes(input.durationMinutes());
        Predicate<TestDriveRequest> overlaps = item -> item.getScheduledAt().isBefore(end)
                && start.isBefore(item.getEndAt());
        boolean busy = activeForClient.stream().anyMatch(overlaps)
                || requests.findByStatusInAndCarId(ACTIVE, car.getId()).stream().filter(isOther).anyMatch(overlaps);
        if (busy) throw new ConflictException("Клиент или автомобиль уже занят в это время");

        for (ImportRow row : pendingActive) {
            RequestInput pending = row.input();
            boolean sameResource = pending.clientId().equals(input.clientId()) || pending.carId().equals(input.carId());
            boolean overlap = pending.scheduledAt().isBefore(end)
                    && start.isBefore(pending.scheduledAt().plusMinutes(pending.durationMinutes()));
            if (sameResource && overlap)
                throw new ConflictException("В файле есть пересекающаяся заявка в строке " + row.number());
        }
    }

    private static void validateStatusChange(RequestStatus current, RequestInput input) {
        RequestStatus next = input.status();
        boolean valid = (current == RequestStatus.NEW
                && (next == RequestStatus.CONFIRMED || next == RequestStatus.CANCELLED))
                || (current == RequestStatus.CONFIRMED
                && (next == RequestStatus.COMPLETED || next == RequestStatus.CANCELLED
                || next == RequestStatus.NO_SHOW));
        if (!valid) throw new BadRequestException("Недопустимый переход статуса");
        if ((next == RequestStatus.COMPLETED || next == RequestStatus.NO_SHOW)
                && LocalDateTime.now().isBefore(input.scheduledAt()))
            throw new BadRequestException("Тест-драйв ещё не начался");
        if (next == RequestStatus.CONFIRMED && !input.scheduledAt().isAfter(LocalDateTime.now()))
            throw new BadRequestException("Нельзя подтвердить прошедший тест-драйв");
    }

    private record Resolved(Client client, Car car) {
    }

    public static void validateSchedule(LocalDateTime time, int minutes) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime end = time.plusMinutes(minutes);
        if (!time.isAfter(now) || time.isAfter(now.plusDays(60)))
            throw new BadRequestException("Дата должна быть в будущем и не более чем через 60 дней");
        if (time.toLocalTime().isBefore(LocalTime.of(9, 0)) || !end.toLocalDate().equals(time.toLocalDate())
                || end.toLocalTime().isAfter(LocalTime.of(21, 0)))
            throw new BadRequestException("Тест-драйв должен проходить с 09:00 до 21:00");
    }

    public RequestView view(TestDriveRequest request) {
        Client client = request.getClient();
        Car car = request.getCar();
        return new RequestView(request.getPublicId(), request.getExternalId(),
                client.getPublicId(), client.getFullName(), client.getPhone(),
                car.getPublicId(), car.getTitle(), car.getVin(),
                request.getScheduledAt(), request.getDurationMinutes(), request.getStatus(), request.getComment(),
                request.isCallbackRequested(), request.getPriority(), request.isArchived(), request.getArchivedAt(),
                Set.copyOf(request.getTags()), request.getCreatedAt(), request.getUpdatedAt(), request.getVersion());
    }

    @Transactional(readOnly = true)
    public Analytics analytics() {
        List<TestDriveRequest> active = requests.findAllByArchivedFalse();
        OptionalDouble average = active.stream().mapToInt(TestDriveRequest::getDurationMinutes).average();
        return new Analytics(requests.count(), active.size(), requests.countByArchivedTrue(),
                active.stream().filter(TestDriveRequest::isCallbackRequested).count(),
                average.isPresent() ? average.getAsDouble() : null,
                counts(active, request -> request.getCar().getTitle()),
                counts(active, TestDriveRequest::getStatus),
                counts(active, TestDriveRequest::getPriority));
    }

    private static List<NamedCount> counts(List<TestDriveRequest> active, Function<TestDriveRequest, Object> key) {
        return active.stream()
                .collect(Collectors.groupingBy(request -> String.valueOf(key.apply(request)), LinkedHashMap::new,
                        Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> new NamedCount(entry.getKey(), entry.getValue()))
                .toList();
    }
}
