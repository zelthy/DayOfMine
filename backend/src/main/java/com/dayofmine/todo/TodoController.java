package com.dayofmine.todo;

import com.dayofmine.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/todos")
public class TodoController {
    private final TodoService service;

    public TodoController(TodoService service) {
        this.service = service;
    }

    public record TodoInput(@NotBlank @Size(max = 200) String title,
                            LocalDate dueDate, LocalTime dueTime, String repeatRule,
                            Integer repeatInterval, String repeatUnit) {}

    public record CompletionInput(boolean completed) {}

    public record MoveInput(@NotNull Integer sortOrder) {}

    @GetMapping
    List<TodoService.View> list(Authentication authentication) {
        return service.list(CurrentUser.id(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TodoService.View create(@Valid @RequestBody TodoInput input, Authentication authentication) {
        return service.create(CurrentUser.id(authentication),
            new TodoService.Input(input.title(), input.dueDate(), input.dueTime(), input.repeatRule(),
                input.repeatInterval(), input.repeatUnit()));
    }

    @PutMapping("/{id}")
    TodoService.View update(@PathVariable Long id, @Valid @RequestBody TodoInput input,
                            Authentication authentication) {
        return service.update(CurrentUser.id(authentication), id,
            new TodoService.Input(input.title(), input.dueDate(), input.dueTime(), input.repeatRule(),
                input.repeatInterval(), input.repeatUnit()));
    }

    @PatchMapping("/{id}/move")
    TodoService.View move(@PathVariable Long id, @Valid @RequestBody MoveInput input,
                          Authentication authentication) {
        return service.move(CurrentUser.id(authentication), id, input.sortOrder());
    }

    @PatchMapping("/{id}/completion")
    TodoService.View completion(@PathVariable Long id, @RequestBody CompletionInput input,
                                Authentication authentication) {
        return service.toggle(CurrentUser.id(authentication), id, input.completed());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id, Authentication authentication) {
        service.delete(CurrentUser.id(authentication), id);
    }
}
