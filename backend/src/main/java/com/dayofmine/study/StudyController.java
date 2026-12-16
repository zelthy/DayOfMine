package com.dayofmine.study;

import com.dayofmine.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class StudyController {
  private static final String DEFAULT_ROADMAP_NAME = "Agent开发";
  private final StudyRoadmapRepository roadmaps;
  private final StudyDirectionRepository directions;
  private final StudyPlanRepository plans;

  public StudyController(StudyRoadmapRepository r, StudyDirectionRepository d, StudyPlanRepository p) {
    roadmaps = r;
    directions = d;
    plans = p;
  }

  public record RoadmapInput(@NotBlank @Size(max = 120) String name, Long cloneFromRoadmapId, Boolean createDefaultStage, String goal, String quickLinksJson) {}
  public record DirectionInput(
      @NotBlank @Size(max = 120) String name,
      String goal,
      String color,
      String status,
      Integer sortOrder,
      Boolean archived,
      Long roadmapId,
      String stageCode
  ) {}
  public record PlanInput(
      @NotNull Long directionId,
      @NotBlank String title,
      LocalDate startDate,
      LocalDate targetDate,
      String status,
      String priority,
      Integer progress,
      String resources,
      String notes
  ) {}
  public record MovePlanInput(@NotNull Long directionId, @NotNull Integer sortOrder) {}
  public record MoveDirectionInput(@NotNull Integer sortOrder) {}

  @GetMapping("/study-roadmaps")
  @Transactional
  List<StudyRoadmap> listRoadmaps(Authentication a) {
    Long u = CurrentUser.id(a);
    List<StudyRoadmap> list = roadmaps.findAllByUserIdOrderBySortOrderAscIdAsc(u);
    if (list.isEmpty()) {
      StudyRoadmap defRm = ensureDefaultRoadmap(u);
      list = List.of(defRm);
    }
    Long primaryId = list.get(0).id;
    List<StudyDirection> allDirs = directions.findAllByUserIdOrderBySortOrderAsc(u);
    boolean dirty = false;
    int seq = 0;
    for (StudyDirection d : allDirs) {
      seq++;
      if (d.roadmapId == null) {
        d.roadmapId = primaryId;
        dirty = true;
      }
      if (d.stageCode == null || d.stageCode.isBlank()) {
        d.stageCode = "STAGE " + seq;
        dirty = true;
      }
    }
    if (dirty) directions.saveAll(allDirs);
    return list;
  }

  @PostMapping("/study-roadmaps")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  StudyRoadmap createRoadmap(@Valid @RequestBody RoadmapInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    List<StudyRoadmap> existing = roadmaps.findAllByUserIdOrderBySortOrderAscIdAsc(u);
    StudyRoadmap rm = new StudyRoadmap();
    rm.userId = u;
    rm.name = b.name().trim();
    rm.sortOrder = existing.size();
    rm.goal = b.goal() != null && !b.goal().isBlank() ? b.goal().trim() : null;
    rm.quickLinksJson = b.quickLinksJson();
    rm = roadmaps.save(rm);

    if (b.cloneFromRoadmapId() != null) {
      StudyRoadmap src = roadmaps.findByIdAndUserId(b.cloneFromRoadmapId(), u)
          .orElseThrow(() -> new NoSuchElementException("源学习路线不存在"));
      if (rm.goal == null && src.goal != null) rm.goal = src.goal;
      if (rm.quickLinksJson == null && src.quickLinksJson != null) rm.quickLinksJson = src.quickLinksJson;
      rm = roadmaps.save(rm);
      List<StudyDirection> srcDirs = directions.findAllByRoadmapIdAndUserIdOrderBySortOrderAscIdAsc(src.id, u);
      for (int i = 0; i < srcDirs.size(); i++) {
        StudyDirection sd = srcDirs.get(i);
        StudyDirection copyDir = new StudyDirection();
        copyDir.userId = u;
        copyDir.roadmapId = rm.id;
        copyDir.stageCode = def(sd.stageCode, "STAGE " + (i + 1));
        copyDir.name = sd.name;
        copyDir.goal = sd.goal;
        copyDir.color = def(sd.color, "#2563eb");
        copyDir.status = "ACTIVE";
        copyDir.sortOrder = i;
        copyDir.archived = false;
        copyDir = directions.save(copyDir);

        List<StudyPlan> srcPlans = plans.findAllByDirectionIdAndUserIdOrderBySortOrderAscCreatedAtAscIdAsc(sd.id, u);
        for (int j = 0; j < srcPlans.size(); j++) {
          StudyPlan sp = srcPlans.get(j);
          StudyPlan copyPlan = new StudyPlan();
          copyPlan.userId = u;
          copyPlan.directionId = copyDir.id;
          copyPlan.title = sp.title;
          copyPlan.status = "NOT_STARTED";
          copyPlan.priority = def(sp.priority, "MEDIUM");
          copyPlan.progress = 0;
          copyPlan.sortOrder = j;
          copyPlan.setResources(sp.getResources());
          copyPlan.notes = sp.notes;
          plans.save(copyPlan);
        }
      }
    } else if (Boolean.TRUE.equals(b.createDefaultStage())) {
      StudyDirection starter = new StudyDirection();
      starter.userId = u;
      starter.roadmapId = rm.id;
      starter.stageCode = "STAGE 1";
      starter.name = "第 1 阶段";
      starter.color = "#0891b2";
      starter.status = "ACTIVE";
      starter.sortOrder = 0;
      starter.archived = false;
      directions.save(starter);
    }
    return rm;
  }

  @PutMapping("/study-roadmaps/{id}")
  StudyRoadmap updateRoadmap(@PathVariable Long id, @Valid @RequestBody RoadmapInput b, Authentication a) {
    StudyRoadmap rm = roadmaps.findByIdAndUserId(id, CurrentUser.id(a))
        .orElseThrow(() -> new NoSuchElementException("学习路线不存在"));
    rm.name = b.name().trim();
    if (b.goal() != null) {
      rm.goal = b.goal().trim().isEmpty() ? null : b.goal().trim();
    }
    if (b.quickLinksJson() != null) {
      rm.quickLinksJson = b.quickLinksJson().trim().isEmpty() ? null : b.quickLinksJson();
    }
    return roadmaps.save(rm);
  }

  @DeleteMapping("/study-roadmaps/{id}")
  @Transactional
  void deleteRoadmap(@PathVariable Long id, Authentication a) {
    Long u = CurrentUser.id(a);
    List<StudyRoadmap> all = roadmaps.findAllByUserIdOrderBySortOrderAscIdAsc(u);
    if (all.size() <= 1) {
      throw new IllegalArgumentException("至少保留一条学习路线");
    }
    StudyRoadmap rm = roadmaps.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习路线不存在"));
    List<StudyDirection> rmDirs = directions.findAllByRoadmapIdAndUserId(rm.id, u);
    for (StudyDirection dir : rmDirs) {
      plans.deleteAll(plans.findAllByDirectionIdAndUserId(dir.id, u));
    }
    directions.deleteAll(rmDirs);
    roadmaps.delete(rm);
  }

  @GetMapping("/study-directions")
  List<StudyDirection> directions(Authentication a) {
    return directions.findAllByUserIdOrderBySortOrderAsc(CurrentUser.id(a));
  }

  @PostMapping("/study-directions")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  StudyDirection createDirection(@Valid @RequestBody DirectionInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    Long roadmapId = resolveRoadmapId(u, b.roadmapId());
    List<StudyDirection> siblings = directions.findAllByRoadmapIdAndUserIdOrderBySortOrderAscIdAsc(roadmapId, u);
    var x = new StudyDirection();
    x.userId = u;
    x.roadmapId = roadmapId;
    applyDirection(x, b, siblings.size());
    return directions.save(x);
  }

  @PutMapping("/study-directions/{id}")
  StudyDirection updateDirection(@PathVariable Long id, @Valid @RequestBody DirectionInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    var x = directions.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    if (b.roadmapId() != null) {
      roadmaps.findByIdAndUserId(b.roadmapId(), u)
          .orElseThrow(() -> new NoSuchElementException("学习路线不存在"));
      x.roadmapId = b.roadmapId();
    }
    x.name = b.name().trim();
    if (b.goal() != null) x.goal = b.goal();
    if (b.color() != null && !b.color().isBlank()) x.color = b.color();
    if (b.status() != null && !b.status().isBlank()) x.status = b.status();
    if (b.sortOrder() != null) x.sortOrder = b.sortOrder();
    if (b.archived() != null) x.archived = b.archived();
    if (b.stageCode() != null && !b.stageCode().isBlank()) x.stageCode = b.stageCode().trim();
    return directions.save(x);
  }

  private void normalizeStageOrderAndCodes(List<StudyDirection> ordered) {
    for (int index = 0; index < ordered.size(); index++) {
      StudyDirection item = ordered.get(index);
      item.sortOrder = index;
      if (item.stageCode == null || item.stageCode.isBlank()
          || item.stageCode.trim().matches("(?i)^STAGE\\s+\\d+$")) {
        item.stageCode = "STAGE " + (index + 1);
      }
    }
  }

  @DeleteMapping("/study-directions/{id}")
  @Transactional
  void deleteDirection(@PathVariable Long id, Authentication a) {
    Long u = CurrentUser.id(a);
    var x = directions.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    Long roadmapId = x.roadmapId;
    plans.deleteAll(plans.findAllByDirectionIdAndUserId(x.id, x.userId));
    directions.delete(x);
    directions.flush();
    List<StudyDirection> remaining = roadmapId != null
        ? directions.findAllByRoadmapIdAndUserIdOrderBySortOrderAscIdAsc(roadmapId, u)
        : directions.findAllByUserIdOrderBySortOrderAsc(u);
    normalizeStageOrderAndCodes(remaining);
    directions.saveAll(remaining);
  }

  @PatchMapping("/study-directions/{id}/move")
  @Transactional
  StudyDirection moveDirection(@PathVariable Long id, @Valid @RequestBody MoveDirectionInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    StudyDirection direction = directions.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    List<StudyDirection> ordered = direction.roadmapId != null
        ? directions.findAllByRoadmapIdAndUserIdOrderBySortOrderAscIdAsc(direction.roadmapId, u)
        : directions.findAllByUserIdOrderBySortOrderAsc(u);
    ordered.removeIf(item -> item.id.equals(direction.id));
    int targetIndex = Math.max(0, Math.min(b.sortOrder(), ordered.size()));
    ordered.add(targetIndex, direction);
    normalizeStageOrderAndCodes(ordered);
    directions.saveAll(ordered);
    return direction;
  }

  @GetMapping("/study-plans")
  List<StudyPlan> plans(Authentication a) {
    return plans.findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(CurrentUser.id(a));
  }

  @PostMapping("/study-plans")
  @ResponseStatus(HttpStatus.CREATED)
  StudyPlan createPlan(@Valid @RequestBody PlanInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    directions.findByIdAndUserId(b.directionId(), u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    var x = new StudyPlan();
    x.userId = u;
    x.sortOrder = plans.findAllByDirectionIdAndUserIdOrderBySortOrderAscCreatedAtAscIdAsc(b.directionId(), u).size();
    applyPlan(x, b);
    return plans.save(x);
  }

  @PutMapping("/study-plans/{id}")
  StudyPlan updatePlan(@PathVariable Long id, @Valid @RequestBody PlanInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    var x = plans.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习任务不存在"));
    directions.findByIdAndUserId(b.directionId(), u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    applyPlan(x, b);
    return plans.save(x);
  }

  @DeleteMapping("/study-plans/{id}")
  void deletePlan(@PathVariable Long id, Authentication a) {
    plans.delete(plans.findByIdAndUserId(id, CurrentUser.id(a))
        .orElseThrow(() -> new NoSuchElementException("学习任务不存在")));
  }

  @PatchMapping("/study-plans/{id}/move")
  @Transactional
  StudyPlan movePlan(@PathVariable Long id, @Valid @RequestBody MovePlanInput b, Authentication a) {
    Long u = CurrentUser.id(a);
    var plan = plans.findByIdAndUserId(id, u)
        .orElseThrow(() -> new NoSuchElementException("学习任务不存在"));
    directions.findByIdAndUserId(b.directionId(), u)
        .orElseThrow(() -> new NoSuchElementException("学习阶段不存在"));
    Long sourceId = plan.directionId;
    var source = plans.findAllByDirectionIdAndUserIdOrderBySortOrderAscCreatedAtAscIdAsc(sourceId, u);
    var target = sourceId.equals(b.directionId())
        ? source
        : plans.findAllByDirectionIdAndUserIdOrderBySortOrderAscCreatedAtAscIdAsc(b.directionId(), u);
    source.removeIf(item -> item.id.equals(plan.id));
    int targetIndex = Math.max(0, Math.min(b.sortOrder(), target.size()));
    if (sourceId.equals(b.directionId())) source.add(targetIndex, plan);
    else {
      plan.directionId = b.directionId();
      target.add(targetIndex, plan);
    }
    normalize(source, sourceId);
    if (!sourceId.equals(b.directionId())) normalize(target, b.directionId());
    plans.saveAll(source);
    if (!sourceId.equals(b.directionId())) plans.saveAll(target);
    return plan;
  }

  private StudyRoadmap ensureDefaultRoadmap(Long userId) {
    List<StudyRoadmap> existing = roadmaps.findAllByUserIdOrderBySortOrderAscIdAsc(userId);
    if (!existing.isEmpty()) return existing.get(0);
    StudyRoadmap rm = new StudyRoadmap();
    rm.userId = userId;
    rm.name = DEFAULT_ROADMAP_NAME;
    rm.sortOrder = 0;
    return roadmaps.save(rm);
  }

  private Long resolveRoadmapId(Long userId, Long requestedRoadmapId) {
    if (requestedRoadmapId != null) {
      return roadmaps.findByIdAndUserId(requestedRoadmapId, userId)
          .orElseThrow(() -> new NoSuchElementException("学习路线不存在"))
          .id;
    }
    return ensureDefaultRoadmap(userId).id;
  }

  private void applyDirection(StudyDirection x, DirectionInput b, int nextIndex) {
    x.name = b.name().trim();
    x.goal = b.goal();
    x.color = def(b.color(), "#0891b2");
    x.status = def(b.status(), "ACTIVE");
    x.sortOrder = b.sortOrder() == null ? nextIndex : b.sortOrder();
    x.archived = Boolean.TRUE.equals(b.archived());
    x.stageCode = def(b.stageCode(), "STAGE " + (nextIndex + 1));
  }

  private void normalize(List<StudyPlan> items, Long directionId) {
    for (int i = 0; i < items.size(); i++) {
      items.get(i).directionId = directionId;
      items.get(i).sortOrder = i;
    }
  }

  private void applyPlan(StudyPlan x, PlanInput b) {
    x.directionId = b.directionId();
    x.title = b.title().trim();
    x.startDate = b.startDate();
    x.targetDate = b.targetDate();
    x.status = def(b.status(), "NOT_STARTED");
    x.priority = def(b.priority(), "MEDIUM");
    x.progress = b.progress() == null ? 0 : b.progress();
    x.setResources(b.resources());
    x.notes = b.notes();
  }

  private static String def(String v, String d) {
    return v == null || v.isBlank() ? d : v.trim();
  }
}
