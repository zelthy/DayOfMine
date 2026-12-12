package com.dayofmine.note;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteService {
    private final NoteRepository notes;
    public NoteService(NoteRepository notes) { this.notes = notes; }

    public record View(Long id, String title, String body, boolean pinned,
                       boolean archived, boolean deleted, int sortOrder, Long version, Instant createdAt, Instant updatedAt) {}
    public static class Conflict extends RuntimeException {
        public Conflict() { super("笔记已在其他窗口更新，请导出当前内容后重新载入"); }
    }

    @Transactional(readOnly = true)
    public List<View> list(Long userId) {
        return notes.findAllByUserIdOrderByPinnedDescSortOrderAscUpdatedAtDescIdDesc(userId).stream().map(this::view).toList();
    }
    @Transactional
    public View create(Long userId, NoteController.Input input) {
        Note note = new Note();
        note.userId = userId;
        note.sortOrder = notes.findMinSortOrderByUserId(userId) - 1;
        apply(note, input);
        return view(notes.saveAndFlush(note));
    }
    @Transactional
    public View update(Long userId, Long id, NoteController.Input input) {
        Note note = notes.findByIdAndUserId(id, userId).orElseThrow(() -> new NoSuchElementException("笔记不存在"));
        if (input.version() == null || !Objects.equals(input.version(), note.version)) throw new Conflict();
        apply(note, input);
        return view(notes.saveAndFlush(note));
    }
    @Transactional
    public List<View> reorder(Long userId, List<Long> orderedIds) {
        if (orderedIds == null || orderedIds.isEmpty()) return list(userId);
        for (int i = 0; i < orderedIds.size(); i++) {
            Long id = orderedIds.get(i);
            if (id != null) {
                notes.updateSortOrder(id, userId, i);
            }
        }
        notes.flush();
        return list(userId);
    }
    @Transactional
    public void deletePermanently(Long userId, Long id, Long version) {
        Note note = notes.findByIdAndUserId(id, userId).orElseThrow(() -> new NoSuchElementException("笔记不存在"));
        if (!Objects.equals(version, note.version)) throw new Conflict();
        if (!note.deleted) throw new IllegalArgumentException("只能永久删除回收站中的笔记");
        notes.delete(note);
        // The entity version is part of the DELETE, so a concurrent restore cannot be lost.
        notes.flush();
    }
    private void apply(Note note, NoteController.Input input) {
        note.title = input.title(); note.body = input.body();
        note.pinned = input.pinned(); note.archived = input.archived(); note.deleted = input.deleted();
    }
    private View view(Note n) {
        return new View(n.id, n.title, n.body, n.pinned, n.archived, n.deleted, n.sortOrder, n.version, n.createdAt, n.updatedAt);
    }
}
