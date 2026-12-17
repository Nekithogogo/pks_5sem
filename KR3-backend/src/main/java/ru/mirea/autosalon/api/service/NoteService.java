package ru.mirea.autosalon.api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.autosalon.api.domain.RequestNote;
import ru.mirea.autosalon.api.dto.AutosalonDtos.NoteInput;
import ru.mirea.autosalon.api.dto.AutosalonDtos.NoteView;
import ru.mirea.autosalon.api.error.ConflictException;
import ru.mirea.autosalon.api.error.NotFoundException;
import ru.mirea.autosalon.api.repository.RequestNoteRepository;
import ru.mirea.autosalon.api.security.CurrentUserService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NoteService {
    private final RequestNoteRepository notes;
    private final RequestService requests;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    public NoteService(RequestNoteRepository notes, RequestService requests, CurrentUserService currentUser,
                       AuditService audit) {
        this.notes = notes;
        this.requests = requests;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<NoteView> list(UUID requestId) {
        requests.require(requestId);
        return notes.findAllByRequestPublicIdOrderByPinnedDescCreatedAtDesc(requestId).stream()
                .map(NoteService::view)
                .toList();
    }

    @Transactional
    public NoteView add(UUID requestId, NoteInput input) {
        RequestNote note = new RequestNote(requests.require(requestId), currentUser.requireEntity(),
                input.body().strip(), input.pinned());
        notes.saveAndFlush(note);
        audit.record("NOTE_CREATED", "REQUEST", requestId, "Добавлена заметка", Map.of());
        return view(note);
    }

    @Transactional
    public NoteView update(UUID requestId, UUID noteId, NoteInput input) {
        RequestNote note = require(requestId, noteId);
        if (input.version() == null || input.version() != note.getVersion())
            throw new ConflictException("Заметка изменена");
        note.setBody(input.body().strip());
        note.setPinned(input.pinned());
        notes.flush();
        audit.record("NOTE_UPDATED", "REQUEST", requestId, "Изменена заметка", Map.of());
        return view(note);
    }

    @Transactional
    public void delete(UUID requestId, UUID noteId) {
        notes.delete(require(requestId, noteId));
        audit.record("NOTE_DELETED", "REQUEST", requestId, "Удалена заметка", Map.of());
    }

    private RequestNote require(UUID requestId, UUID noteId) {
        return notes.findByIdAndRequestPublicId(noteId, requestId)
                .orElseThrow(() -> new NotFoundException("Заметка не найдена"));
    }

    private static NoteView view(RequestNote note) {
        return new NoteView(note.getId(), note.getAuthor().getDisplayName(), note.getBody(), note.isPinned(),
                note.getCreatedAt(), note.getUpdatedAt(), note.getVersion());
    }
}
