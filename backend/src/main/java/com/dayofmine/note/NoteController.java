package com.dayofmine.note;

import com.dayofmine.auth.CurrentUser;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notes")
public class NoteController {
    private final NoteService service;
    public NoteController(NoteService service) { this.service = service; }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Input(@NotNull @Size(max = 180) String title,
                        @NotNull @Size(max = 100000) String body,
                        @NotNull Boolean pinned, @NotNull Boolean archived, @NotNull Boolean deleted, Long version) {}
    public record ReorderRequest(@NotEmpty List<@NotNull Long> orderedIds) {}
    public record ConflictBody(String code, String message) {}
    @GetMapping
    public List<NoteService.View> list(Authentication auth) { return service.list(CurrentUser.id(auth)); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NoteService.View create(@Valid @RequestBody Input input, Authentication auth) {
        return service.create(CurrentUser.id(auth), input);
    }
    @PutMapping("/{id}")
    public NoteService.View update(@PathVariable Long id, @Valid @RequestBody Input input, Authentication auth) {
        return service.update(CurrentUser.id(auth), id, input);
    }
    @PutMapping("/reorder")
    public List<NoteService.View> reorder(@Valid @RequestBody ReorderRequest request, Authentication auth) {
        return service.reorder(CurrentUser.id(auth), request.orderedIds());
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePermanently(@PathVariable Long id, @RequestParam Long version, Authentication auth) {
        service.deletePermanently(CurrentUser.id(auth), id, version);
    }
    @ExceptionHandler({NoteService.Conflict.class, ObjectOptimisticLockingFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ConflictBody conflict() {
        return new ConflictBody("NOTE_CONFLICT", "笔记已在其他窗口更新，请导出当前内容后重新载入");
    }
}
