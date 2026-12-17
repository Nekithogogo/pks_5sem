package ru.mirea.autosalon.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.autosalon.api.domain.Client;
import ru.mirea.autosalon.api.dto.AutosalonDtos.ClientInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.ClientView;
import ru.mirea.autosalon.api.error.BadRequestException;
import ru.mirea.autosalon.api.repository.ClientRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class ClientService {
    private static final int MIN_AGE = 18;
    private final ClientRepository clients;
    private final AuditService audit;

    public ClientService(ClientRepository clients, AuditService audit) {
        this.clients = clients;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ClientView> list() {
        return clients.findAllByOrderByFullNameAsc().stream().map(ClientService::view).toList();
    }

    @Transactional
    public ClientView create(ClientInput input) {
        if (input.birthDate().plusYears(MIN_AGE).isAfter(LocalDate.now()))
            throw new BadRequestException("Клиент должен быть старше 18 лет");
        Client client = new Client();
        client.setFullName(input.fullName().strip());
        client.setPhone(input.phone());
        client.setEmail(input.email());
        client.setBirthDate(input.birthDate());
        client.setLicenseNumber(input.licenseNumber());
        clients.saveAndFlush(client);
        audit.record("CLIENT_CREATED", "CLIENT", client.getPublicId(), "Добавлен клиент", Map.of());
        return view(client);
    }

    private static ClientView view(Client client) {
        return new ClientView(client.getPublicId(), client.getFullName(), client.getPhone(), client.getEmail(),
                client.getBirthDate(), client.getLicenseNumber());
    }
}
