package ru.mirea.autosalon.api.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.autosalon.api.dto.AutosalonDtos.CarInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.CarView;
import ru.mirea.autosalon.api.service.CarService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/cars")
@SecurityRequirement(name = "bearerAuth")
public class CarController {
    private final CarService cars;

    public CarController(CarService cars) {
        this.cars = cars;
    }

    @GetMapping
    public List<CarView> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return cars.list(activeOnly);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CarView create(@Valid @RequestBody CarInput input) {
        return cars.create(input);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public CarView update(@PathVariable UUID id, @Valid @RequestBody CarInput input) {
        return cars.update(id, input);
    }
}
