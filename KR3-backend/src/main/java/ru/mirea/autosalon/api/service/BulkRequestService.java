package ru.mirea.autosalon.api.service;

import org.springframework.stereotype.Service;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkAction;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkFailure;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkResult;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestView;
import ru.mirea.autosalon.api.error.BadRequestException;
import ru.mirea.autosalon.api.error.ConflictException;
import ru.mirea.autosalon.api.error.NotFoundException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class BulkRequestService {
    private final RequestService requests;

    public BulkRequestService(RequestService requests) {
        this.requests = requests;
    }

    public BulkResult apply(BulkInput input) {
        List<BulkFailure> failures = new ArrayList<>();
        int succeeded = 0;
        for (UUID id : input.ids()) {
            try {
                applyTo(id, input);
                succeeded++;
            } catch (RuntimeException ex) {
                boolean expected = ex instanceof BadRequestException || ex instanceof ConflictException
                        || ex instanceof NotFoundException;
                failures.add(new BulkFailure(id, expected ? ex.getMessage() : "Не удалось выполнить операцию"));
            }
        }
        return new BulkResult(input.ids().size(), succeeded, failures);
    }

    private void applyTo(UUID id, BulkInput input) {
        RequestView request = requests.get(id);
        switch (input.action()) {
            case ARCHIVE -> requests.archive(id, true);
            case RESTORE -> requests.archive(id, false);
            case SET_STATUS, ADD_TAG, REMOVE_TAG -> {
                Set<String> tags = changedTags(request.tags(), input);
                RequestStatus status = input.action() == BulkAction.SET_STATUS ? input.status() : request.status();
                if (status == null) throw new BadRequestException("Статус обязателен");
                requests.update(id, new RequestInput(request.externalId(), request.clientId(), request.carId(),
                        request.scheduledAt(), request.durationMinutes(), status, request.comment(),
                        request.callbackRequested(), tags, request.version()));
            }
        }
    }

    private static Set<String> changedTags(Set<String> current, BulkInput input) {
        Set<String> tags = new LinkedHashSet<>(current);
        if (input.action() != BulkAction.ADD_TAG && input.action() != BulkAction.REMOVE_TAG) return tags;
        if (input.tag() == null || input.tag().isBlank()) throw new BadRequestException("Тег обязателен");
        if (input.action() == BulkAction.ADD_TAG) tags.add(input.tag().strip());
        else tags.remove(input.tag().strip().toLowerCase(Locale.ROOT));
        return tags;
    }
}
