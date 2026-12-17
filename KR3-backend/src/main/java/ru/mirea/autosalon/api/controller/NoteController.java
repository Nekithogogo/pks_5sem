package ru.mirea.autosalon.api.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.autosalon.api.dto.AutosalonDtos.NoteInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.NoteView;
import ru.mirea.autosalon.api.service.NoteService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/requests/{requestId}/notes")
@SecurityRequirement(name = "bearerAuth")
public class NoteController {
    private final NoteService notes;

    public NoteController(NoteService notes) {
        this.notes = notes;
    }

    @GetMapping
    public List<NoteView> list(@PathVariable UUID requestId) {
        return notes.list(requestId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public NoteView add(@PathVariable UUID requestId, @Valid @RequestBody NoteInput input) {
        return notes.add(requestId, input);
    }

    @PutMapping("/{noteId}")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public NoteView update(@PathVariable UUID requestId, @PathVariable UUID noteId,
                           @Valid @RequestBody NoteInput input) {
        return notes.update(requestId, noteId, input);
    }

    @DeleteMapping("/{noteId}")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID requestId, @PathVariable UUID noteId) {
        notes.delete(requestId, noteId);
        return ResponseEntity.noContent().build();
    }
}
