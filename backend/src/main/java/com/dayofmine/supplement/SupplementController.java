package com.dayofmine.supplement;

import com.dayofmine.auth.CurrentUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/supplements")
public class SupplementController {
    private final SupplementService service;

    public SupplementController(SupplementService service) {
        this.service = service;
    }

    @GetMapping
    public List<SupplementService.SupplementView> list(Authentication auth) {
        return service.list(CurrentUser.id(auth));
    }

    @GetMapping("/nutrients")
    public SupplementService.NutrientSummaryView nutrients(Authentication auth) {
        return service.nutrientSummary(CurrentUser.id(auth));
    }

    @GetMapping("/ingredients/options")
    public List<SupplementService.IngredientOptionView> ingredientOptions(Authentication auth) {
        return service.ingredientOptions(CurrentUser.id(auth));
    }

    @GetMapping("/{id}")
    public SupplementService.SupplementView get(@PathVariable Long id, Authentication auth) {
        return service.get(CurrentUser.id(auth), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplementService.SupplementView create(@RequestBody SupplementService.SaveRequest request, Authentication auth) {
        return service.create(CurrentUser.id(auth), request);
    }

    @PutMapping("/{id}")
    public SupplementService.SupplementView update(@PathVariable Long id, @RequestBody SupplementService.SaveRequest request, Authentication auth) {
        return service.update(CurrentUser.id(auth), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        service.delete(CurrentUser.id(auth), id);
    }

    @PatchMapping("/{id}/pause")
    public SupplementService.SupplementView pause(@PathVariable Long id, Authentication auth) {
        return service.setStatus(CurrentUser.id(auth), id, "PAUSED");
    }

    @PatchMapping("/{id}/resume")
    public SupplementService.SupplementView resume(@PathVariable Long id, Authentication auth) {
        return service.setStatus(CurrentUser.id(auth), id, "ACTIVE");
    }

    @PatchMapping("/{id}/ui-state")
    public SupplementService.UiStateView updateUiState(@PathVariable Long id,
                                                        @RequestBody UiStateRequest request,
                                                        Authentication auth) {
        return service.setIngredientsExpanded(CurrentUser.id(auth), id, request.ingredientsExpanded());
    }

    @PatchMapping("/nutrients/move")
    public SupplementService.NutrientSummaryView moveNutrient(@RequestBody NutrientMoveRequest request, Authentication auth) {
        return service.moveNutrient(CurrentUser.id(auth), request.nutrientKey(), request.sortOrder());
    }

    @PatchMapping("/{id}/move")
    public SupplementService.SupplementView move(@PathVariable Long id, @RequestBody MoveRequest request, Authentication auth) {
        return service.move(CurrentUser.id(auth), id, request.sortOrder());
    }

    public record UiStateRequest(Boolean ingredientsExpanded) { }

    public record MoveRequest(Integer sortOrder) { }

    public record NutrientMoveRequest(String nutrientKey, Integer sortOrder) { }
}
