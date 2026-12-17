package ru.mirea.autosalon.api.service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.autosalon.api.domain.Car;
import ru.mirea.autosalon.api.domain.Client;
import ru.mirea.autosalon.api.domain.RequestStatus;
import ru.mirea.autosalon.api.domain.TestDriveRequest;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.RequestView;
import ru.mirea.autosalon.api.error.BadRequestException;
import ru.mirea.autosalon.api.error.ConflictException;
import ru.mirea.autosalon.api.error.NotFoundException;
import ru.mirea.autosalon.api.filter.RequestFilters;
import ru.mirea.autosalon.api.repository.CarRepository;
import ru.mirea.autosalon.api.repository.ClientRepository;
import ru.mirea.autosalon.api.repository.RequestRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RequestCsvService {
    private static final String[] HEADERS = {"externalId", "clientPhone", "carVin", "scheduledAt",
            "durationMinutes", "status", "comment", "callbackRequested", "tags"};
    private static final String BOM = "\ufeff";
    private static final String FORMULA_START = "=+-@\t\r";
    private static final int MAX_ROWS = 5000;
    private final RequestService service;
    private final ClientRepository clients;
    private final CarRepository cars;
    private final RequestRepository requests;
    private final Validator validator;

    public RequestCsvService(RequestService service, ClientRepository clients, CarRepository cars,
                             RequestRepository requests, Validator validator) {
        this.service = service;
        this.clients = clients;
        this.cars = cars;
        this.requests = requests;
        this.validator = validator;
    }

    public record Issue(long row, String message) {
    }

    public record Preview(int total, int valid, int invalid, List<Issue> errors) {
    }

    public record ImportResult(int total, int created, int updated, int skipped, List<Issue> errors) {
    }

    private record Row(long number, RequestInput input, UUID existingId) {
    }

    private record Parsed(int total, List<Row> rows, List<Issue> errors) {
    }

    public Preview preview(MultipartFile file, String mode) {
        Parsed parsed = parse(file, mode);
        return new Preview(parsed.total(), parsed.rows().size(), parsed.errors().size(), parsed.errors());
    }

    public ImportResult apply(MultipartFile file, String mode) {
        Parsed parsed = parse(file, mode);
        int created = 0;
        int updated = 0;
        List<Issue> errors = new ArrayList<>(parsed.errors());
        for (Row row : parsed.rows()) {
            try {
                if (row.existingId() == null) {
                    service.create(row.input());
                    created++;
                } else {
                    service.update(row.existingId(), row.input());
                    updated++;
                }
            } catch (RuntimeException ex) {
                boolean expected = ex instanceof BadRequestException || ex instanceof ConflictException
                        || ex instanceof NotFoundException;
                errors.add(new Issue(row.number(), expected ? ex.getMessage() : "Не удалось импортировать строку"));
            }
        }
        return new ImportResult(parsed.total(), created, updated, errors.size(), errors);
    }

    public byte[] export(RequestFilters.Filter filter) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.writeBytes(BOM.getBytes(StandardCharsets.UTF_8));
        try (Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
             CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).get())) {
            int page = 0;
            Page<RequestView> batch;
            do {
                batch = service.search(filter, PageRequest.of(page++, 100, Sort.by("id")));
                for (RequestView request : batch) {
                    csv.printRecord(safe(request.externalId()), safe(request.clientPhone()), safe(request.vin()),
                            request.scheduledAt(), request.durationMinutes(), request.status(), safe(request.comment()),
                            request.callbackRequested(), safe(formatTags(request.tags())));
                }
            } while (!batch.isLast());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return output.toByteArray();
    }

    private Parsed parse(MultipartFile file, String mode) {
        if (!mode.equals("CREATE_ONLY") && !mode.equals("UPSERT"))
            throw new BadRequestException("Режим: CREATE_ONLY или UPSERT");
        if (file == null || file.isEmpty()) throw new BadRequestException("Файл пуст");
        List<Row> rows = new ArrayList<>();
        List<Issue> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int count = 0;
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).get();
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = format.parse(reader)) {
            Set<String> headers = new HashSet<>(parser.getHeaderNames());
            if (headers.remove(BOM + "externalId")) headers.add("externalId");
            for (String header : HEADERS)
                if (!headers.contains(header)) throw new BadRequestException("Нет колонки " + header);
            for (CSVRecord record : parser) {
                count++;
                if (count > MAX_ROWS) throw new BadRequestException("Не более " + MAX_ROWS + " строк");
                long line = record.getRecordNumber() + 1;
                try {
                    rows.add(parseRow(record, line, mode, seen, rows));
                } catch (RuntimeException ex) {
                    String message = ex.getMessage();
                    boolean hasMessage = message != null && !message.isBlank();
                    errors.add(new Issue(line, hasMessage ? message : "Некорректная строка"));
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw new BadRequestException("Не удалось прочитать CSV");
        }
        return new Parsed(count, List.copyOf(rows), List.copyOf(errors));
    }

    private Row parseRow(CSVRecord record, long line, String mode, Set<String> seen, List<Row> previous) {
        String externalId = value(record, "externalId").strip();
        if (externalId.isBlank() || !seen.add(externalId.toLowerCase(Locale.ROOT)))
            throw new BadRequestException("Пустой или повторный externalId");
        Client client = clients.findByPhone(value(record, "clientPhone").strip())
                .orElseThrow(() -> new BadRequestException("Клиент по телефону не найден"));
        Car car = cars.findByVinIgnoreCase(value(record, "carVin").strip())
                .orElseThrow(() -> new BadRequestException("Автомобиль по VIN не найден"));
        TestDriveRequest existing = requests.findByExternalIdIgnoreCase(externalId).orElse(null);
        if (existing != null && mode.equals("CREATE_ONLY"))
            throw new BadRequestException("Заявка уже существует");
        String callback = value(record, "callbackRequested").strip();
        if (!callback.equalsIgnoreCase("true") && !callback.equalsIgnoreCase("false"))
            throw new BadRequestException("callbackRequested: true или false");
        RequestInput input = new RequestInput(externalId, client.getPublicId(), car.getPublicId(),
                LocalDateTime.parse(value(record, "scheduledAt").strip()),
                Integer.parseInt(value(record, "durationMinutes").strip()),
                RequestStatus.valueOf(value(record, "status").strip().toUpperCase(Locale.ROOT)),
                value(record, "comment"), Boolean.parseBoolean(callback), parseTags(value(record, "tags")),
                existing == null ? null : existing.getVersion());
        Set<ConstraintViolation<RequestInput>> violations = validator.validate(input);
        if (!violations.isEmpty()) throw new BadRequestException(violations.iterator().next().getMessage());
        UUID existingId = existing == null ? null : existing.getPublicId();
        service.validateImport(input, existingId, previous.stream()
                .map(row -> new RequestService.ImportRow(row.number(), row.existingId(), row.input()))
                .toList());
        return new Row(line, input, existingId);
    }

    private String value(CSVRecord record, String name) {
        String key = name.equals("externalId") && record.isMapped(BOM + "externalId") ? BOM + "externalId" : name;
        return unescapeCell(record.get(key));
    }

    private static Set<String> parseTags(String text) {
        Set<String> tags = new LinkedHashSet<>();
        StringBuilder tag = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\\' && i + 1 < text.length() && (text.charAt(i + 1) == '\\' || text.charAt(i + 1) == '|')) {
                tag.append(text.charAt(++i));
            } else if (ch == '|') {
                if (!tag.toString().isBlank()) tags.add(tag.toString().strip());
                tag.setLength(0);
            } else {
                tag.append(ch);
            }
        }
        if (!tag.toString().isBlank()) tags.add(tag.toString().strip());
        return tags;
    }

    private static String formatTags(Set<String> tags) {
        return tags.stream()
                .map(tag -> tag.replace("\\", "\\\\").replace("|", "\\|"))
                .collect(Collectors.joining("|"));
    }

    private static String safe(String value) {
        if (value == null) return "";
        if (value.isEmpty()) return value;
        char first = value.charAt(0);
        boolean dangerous = first == '\'' || FORMULA_START.indexOf(first) >= 0;
        return dangerous ? "'" + value : value;
    }

    private static String unescapeCell(String value) {
        if (value == null) return "";
        boolean escaped = value.length() >= 2 && value.charAt(0) == '\''
                && (value.charAt(1) == '\'' || FORMULA_START.indexOf(value.charAt(1)) >= 0);
        return escaped ? value.substring(1) : value;
    }
}
