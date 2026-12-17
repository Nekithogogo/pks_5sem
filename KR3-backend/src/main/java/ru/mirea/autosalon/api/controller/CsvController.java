package ru.mirea.autosalon.api.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.autosalon.api.filter.RequestFilters;
import ru.mirea.autosalon.api.service.RequestCsvService;
import ru.mirea.autosalon.api.service.RequestCsvService.ImportResult;
import ru.mirea.autosalon.api.service.RequestCsvService.Preview;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/requests")
@SecurityRequirement(name = "bearerAuth")
public class CsvController {
    private final RequestCsvService csv;

    public CsvController(RequestCsvService csv) {
        this.csv = csv;
    }

    @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public Preview preview(@RequestPart MultipartFile file,
                           @RequestParam(defaultValue = "CREATE_ONLY") String mode) {
        return csv.preview(file, mode);
    }

    @PostMapping(value = "/import/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public ImportResult apply(@RequestPart MultipartFile file,
                              @RequestParam(defaultValue = "CREATE_ONLY") String mode) {
        return csv.apply(file, mode);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(@ParameterObject RequestFilters.Filter filter) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=requests.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.export(filter));
    }
}
