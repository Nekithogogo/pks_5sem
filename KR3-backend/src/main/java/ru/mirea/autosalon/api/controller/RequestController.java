package ru.mirea.autosalon.api.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.autosalon.api.dto.AutosalonDtos.Analytics;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.BulkResult;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestView;
import ru.mirea.autosalon.api.dto.PageResponse;
import ru.mirea.autosalon.api.filter.RequestFilters;
import ru.mirea.autosalon.api.service.BulkRequestService;
import ru.mirea.autosalon.api.service.RequestService;
import ru.mirea.autosalon.api.web.PageableFactory;

import java.util.UUID;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearerAuth")
public class RequestController {
    private final RequestService requests;
    private final BulkRequestService bulk;
    private final PageableFactory pageableFactory;

    public RequestController(RequestService requests, BulkRequestService bulk, PageableFactory pageableFactory) {
        this.requests = requests;
        this.bulk = bulk;
        this.pageableFactory = pageableFactory;
    }

    @GetMapping("/requests")
    public PageResponse<RequestView> search(@ParameterObject RequestFilters.Filter filter,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "25") int size,
                                            @RequestParam(defaultValue = "scheduledAt,asc") String sort) {
        return PageResponse.from(requests.search(filter, pageableFactory.requests(page, size, sort)));
    }

    @GetMapping("/requests/{id}")
    public RequestView get(@PathVariable UUID id) {
        return requests.get(id);
    }

    @PostMapping("/requests")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public ResponseEntity<RequestView> create(@Valid @RequestBody RequestInput input) {
        return ResponseEntity.status(201).body(requests.create(input));
    }

    @PutMapping("/requests/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public RequestView update(@PathVariable UUID id, @Valid @RequestBody RequestInput input) {
        return requests.update(id, input);
    }

    @DeleteMapping("/requests/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public RequestView archive(@PathVariable UUID id) {
        return requests.archive(id, true);
    }

    @PostMapping("/requests/{id}/restore")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public RequestView restore(@PathVariable UUID id) {
        return requests.archive(id, false);
    }

    @DeleteMapping("/requests/{id}/permanent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> permanent(@PathVariable UUID id) {
        requests.permanent(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/requests/bulk")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public BulkResult bulk(@Valid @RequestBody BulkInput input) {
        return bulk.apply(input);
    }

    @GetMapping("/analytics/summary")
    public Analytics analytics() {
        return requests.analytics();
    }
}
