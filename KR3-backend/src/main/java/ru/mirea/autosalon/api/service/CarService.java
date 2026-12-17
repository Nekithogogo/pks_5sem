package ru.mirea.autosalon.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.autosalon.api.domain.Car;
import ru.mirea.autosalon.api.dto.AutosalonDtos.CarInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.CarView;
import ru.mirea.autosalon.api.error.ConflictException;
import ru.mirea.autosalon.api.error.NotFoundException;
import ru.mirea.autosalon.api.repository.CarRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CarService {
    private final CarRepository cars;
    private final AuditService audit;

    public CarService(CarRepository cars, AuditService audit) {
        this.cars = cars;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CarView> list(boolean activeOnly) {
        return cars.findAllByOrderByBrandAscModelAsc().stream()
                .filter(car -> !activeOnly || car.isActive())
                .map(CarService::view)
                .toList();
    }

    @Transactional
    public CarView create(CarInput input) {
        Car car = new Car();
        apply(car, input);
        cars.saveAndFlush(car);
        audit.record("CAR_CREATED", "CAR", car.getPublicId(), "Добавлен автомобиль", Map.of());
        return view(car);
    }

    @Transactional
    public CarView update(UUID id, CarInput input) {
        Car car = cars.findByPublicId(id).orElseThrow(() -> new NotFoundException("Автомобиль не найден"));
        if (input.version() == null || input.version() != car.getVersion())
            throw new ConflictException("Автомобиль изменён");
        apply(car, input);
        cars.flush();
        audit.record("CAR_UPDATED", "CAR", id, "Изменён автомобиль", Map.of());
        return view(car);
    }

    private static void apply(Car car, CarInput input) {
        car.setBrand(input.brand().strip());
        car.setModel(input.model().strip());
        car.setManufactureYear(input.manufactureYear());
        car.setVin(input.vin());
        car.setColor(input.color().strip());
        car.setPrice(input.price());
        car.setStatus(input.status());
        car.setActive(input.active());
    }

    private static CarView view(Car car) {
        return new CarView(car.getPublicId(), car.getBrand(), car.getModel(), car.getManufactureYear(), car.getVin(),
                car.getColor(), car.getPrice(), car.getStatus(), car.isActive(), car.getVersion());
    }
}
