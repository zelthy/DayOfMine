package com.dayofmine.supplement;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupplementService {
    private static final int MAX_INGREDIENTS = 50;
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1_000);
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final SupplementRepository supplements;
    private final SupplementIngredientRepository ingredients;
    private final SupplementNutrientOrderRepository nutrientOrders;
    private final SupplementUiPreferenceRepository uiPreferences;

    public SupplementService(SupplementRepository supplements, SupplementIngredientRepository ingredients, SupplementNutrientOrderRepository nutrientOrders, SupplementUiPreferenceRepository uiPreferences) {
        this.supplements = supplements;
        this.ingredients = ingredients;
        this.nutrientOrders = nutrientOrders;
        this.uiPreferences = uiPreferences;
    }

    @Transactional(readOnly = true)
    public List<SupplementView> list(Long userId) {
        List<Supplement> items = supplements.findByUserIdAndDeletedFalseOrderBySortOrderAscIdAsc(userId);
        Map<Long, Boolean> expandedBySupplement = expandedBySupplement(userId, items);
        return items.stream()
                .map(item -> toView(item, expandedBySupplement.getOrDefault(item.id, false)))
                .toList();
    }

    @Transactional(readOnly = true)
    public SupplementView get(Long userId, Long id) {
        return toViewForUser(userId, find(userId, id));
    }

    @Transactional(readOnly = true)
    public NutrientSummaryView nutrientSummary(Long userId) {
        Map<String, NutrientAggregate> aggregate = buildNutrientAggregate(userId);
        Map<String, Integer> savedOrder = new LinkedHashMap<>();
        for (SupplementNutrientOrder order : nutrientOrders.findByUserIdOrderBySortOrderAscIdAsc(userId)) {
            savedOrder.putIfAbsent(order.nutrientKey, order.sortOrder);
        }
        List<String> orderedKeys = new ArrayList<>();
        savedOrder.keySet().stream().filter(aggregate::containsKey).forEach(orderedKeys::add);
        aggregate.keySet().stream().filter(key -> !savedOrder.containsKey(key)).forEach(orderedKeys::add);
        List<NutrientView> views = new ArrayList<>();
        for (int index = 0; index < orderedKeys.size(); index++) {
            views.add(aggregate.get(orderedKeys.get(index)).toView(index));
        }
        return new NutrientSummaryView(views);
    }

    private Map<String, NutrientAggregate> buildNutrientAggregate(Long userId) {
        Map<String, NutrientAggregate> aggregate = new LinkedHashMap<>();
        for (Supplement supplement : supplements.findByUserIdAndDeletedFalseOrderBySortOrderAscIdAsc(userId)) {
            if (!"ACTIVE".equals(supplement.status)) {
                continue;
            }
            for (SupplementIngredient ingredient : ingredients.findBySupplementIdOrderBySortOrderAscIdAsc(supplement.id)) {
                BigDecimal dailyAmount = ingredient.amountPerUnit.multiply(supplement.dailyAmount);
                UnitAmount normalized = normalizeUnit(dailyAmount, ingredient.unit, ingredient.iuConversionFactor, ingredient.iuConversionUnit);
                String aggregateKey = ingredient.ingredientKey + "|" + normalized.family();
                NutrientAggregate current = aggregate.computeIfAbsent(aggregateKey,
                        ignored -> new NutrientAggregate(aggregateKey, ingredient.ingredientKey, ingredient.displayName, normalized.unit()));
                current.amount = current.amount.add(normalized.amount());
                current.sources.add(supplement.name);
            }
        }
        return aggregate;
    }

    @Transactional
    public NutrientSummaryView moveNutrient(Long userId, String nutrientKey, Integer sortOrder) {
        if (nutrientKey == null || nutrientKey.isBlank() || sortOrder == null || sortOrder < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "营养元素排序参数无效");
        }
        List<String> keys = new ArrayList<>(nutrientSummary(userId).nutrients().stream()
                .map(NutrientView::orderKey)
                .toList());
        int currentIndex = keys.indexOf(nutrientKey);
        if (currentIndex < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "营养元素不存在");
        }
        int targetIndex = Math.min(sortOrder, keys.size() - 1);
        if (currentIndex != targetIndex) {
            String moved = keys.remove(currentIndex);
            keys.add(targetIndex, moved);
        }
        Map<String, SupplementNutrientOrder> existing = new LinkedHashMap<>();
        for (SupplementNutrientOrder order : nutrientOrders.findByUserIdOrderBySortOrderAscIdAsc(userId)) {
            existing.putIfAbsent(order.nutrientKey, order);
        }
        List<SupplementNutrientOrder> rows = new ArrayList<>();
        for (int index = 0; index < keys.size(); index++) {
            SupplementNutrientOrder row = existing.computeIfAbsent(keys.get(index), key -> {
                SupplementNutrientOrder created = new SupplementNutrientOrder();
                created.userId = userId;
                created.nutrientKey = key;
                return created;
            });
            row.sortOrder = index;
            rows.add(row);
        }
        nutrientOrders.saveAll(rows);
        return nutrientSummary(userId);
    }

    @Transactional(readOnly = true)
    public List<IngredientOptionView> ingredientOptions(Long userId) {
        Map<String, IngredientOptionView> options = new LinkedHashMap<>();
        for (Supplement supplement : supplements.findByUserIdAndDeletedFalseOrderBySortOrderAscIdAsc(userId)) {
            for (SupplementIngredient ingredient : ingredients.findBySupplementIdOrderBySortOrderAscIdAsc(supplement.id)) {
                String name = ingredient.displayName == null ? "" : ingredient.displayName.trim();
                if (name.isEmpty()) {
                    continue;
                }
                String rawKey = ingredient.ingredientKey == null || ingredient.ingredientKey.isBlank()
                        ? name
                        : ingredient.ingredientKey;
                String key = normalizeKey(rawKey);
                if (key.isEmpty()) {
                    continue;
                }
                options.put(key, new IngredientOptionView(
                        key,
                        name,
                        ingredient.unit,
                        ingredient.iuConversionFactor,
                        ingredient.iuConversionUnit));
            }
        }
        return new ArrayList<>(options.values());
    }

    @Transactional
    public SupplementView create(Long userId, SaveRequest request) {
        Supplement supplement = new Supplement();
        supplement.userId = userId;
        supplement.sortOrder = nextSortOrder(userId);
        return saveSupplement(userId, supplement, request);
    }

    @Transactional
    public SupplementView update(Long userId, Long id, SaveRequest request) {
        Supplement supplement = find(userId, id);
        return saveSupplement(userId, supplement, request);
    }

    private SupplementView saveSupplement(Long userId, Supplement supplement, SaveRequest request) {
        apply(supplement, request);
        supplements.save(supplement);
        replaceIngredients(supplement, request.ingredients());
        return toViewForUser(userId, supplement);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Supplement supplement = find(userId, id);
        ingredients.deleteAllBySupplementId(supplement.id);
        ingredients.flush();
        uiPreferences.deleteByUserIdAndSupplementId(userId, supplement.id);
        supplement.deleted = true;
        supplements.save(supplement);
    }

    @Transactional
    public SupplementView setStatus(Long userId, Long id, String status) {
        Supplement supplement = find(userId, id);
        supplement.status = status;
        return toViewForUser(userId, supplements.save(supplement));
    }

    @Transactional
    public UiStateView setIngredientsExpanded(Long userId, Long id, Boolean expanded) {
        if (expanded == null) {
            throw badRequest("展开状态不能为空");
        }
        Supplement supplement = find(userId, id);
        SupplementUiPreference preference = uiPreferences.findByUserIdAndSupplementId(userId, supplement.id)
                .orElseGet(() -> {
                    SupplementUiPreference created = new SupplementUiPreference();
                    created.userId = userId;
                    created.supplementId = supplement.id;
                    return created;
                });
        preference.ingredientsExpanded = expanded;
        uiPreferences.save(preference);
        return new UiStateView(supplement.id, preference.ingredientsExpanded);
    }

    @Transactional
    public SupplementView move(Long userId, Long id, Integer sortOrder) {
        if (sortOrder == null || sortOrder < 0) throw badRequest("排序值必须是非负整数");
        Supplement supplement = find(userId, id);
        supplement.sortOrder = sortOrder;
        return toViewForUser(userId, supplements.save(supplement));
    }

    private void apply(Supplement supplement, SaveRequest request) {
        if (request == null) throw badRequest("请求体不能为空");
        supplement.name = required(request.name(), "补剂名称", 120);
        if (request.dailyAmount() == null || request.dailyAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw badRequest("每日用量必须大于 0");
        }
        supplement.dailyAmount = request.dailyAmount().stripTrailingZeros();
        supplement.unit = required(request.unit(), "用量单位", 20);
        supplement.description = optional(request.description(), 500);
        supplement.remark = optional(request.remark(), 500);
        supplement.status = enumValue(request.status(), Set.of("ACTIVE", "PAUSED"), "ACTIVE");
    }

    private void replaceIngredients(Supplement supplement, List<IngredientRequest> requests) {
        List<IngredientRequest> values = requests == null ? List.of() : requests;
        if (values.size() > MAX_INGREDIENTS) throw badRequest("单个补剂最多配置 50 个有效成分");
        ingredients.deleteAllBySupplementId(supplement.id);
        ingredients.flush();

        List<SupplementIngredient> entities = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>();
        for (int index = 0; index < values.size(); index++) {
            IngredientRequest request = values.get(index);
            String displayName = required(request.ingredientName(), "有效成分名称", 120);
            String key = optional(request.ingredientKey(), 120);
            key = key == null ? normalizeKey(displayName) : normalizeKey(key);
            if (key.isEmpty()) throw badRequest("有效成分标识不能为空");
            if (!keys.add(key)) throw badRequest("该有效成分已存在：" + displayName);
            if (request.amountPerUnit() == null || request.amountPerUnit().compareTo(BigDecimal.ZERO) <= 0) {
                throw badRequest("有效成分含量必须大于 0");
            }

            String unit = normalizeSupportedUnit(request.unit());
            SupplementIngredient entity = new SupplementIngredient();
            entity.supplementId = supplement.id;
            entity.ingredientKey = key;
            entity.displayName = displayName;
            entity.amountPerUnit = request.amountPerUnit().stripTrailingZeros();
            entity.unit = unit;
            if ("IU".equals(unit)) {
                BigDecimal factor = request.iuConversionFactor();
                String conversionUnit = optional(request.iuConversionUnit(), 20);
                if (factor != null) {
                    if (factor.compareTo(BigDecimal.ZERO) <= 0) throw badRequest("IU 换算系数必须大于 0");
                    if (conversionUnit == null) throw badRequest("填写 IU 换算系数时必须填写换算单位");
                    conversionUnit = normalizeMassUnit(conversionUnit);
                    entity.iuConversionFactor = factor.stripTrailingZeros();
                    entity.iuConversionUnit = conversionUnit;
                }
            }
            entity.sortOrder = request.sortOrder() == null ? index : request.sortOrder();
            if (entity.sortOrder < 0) throw badRequest("营养成分排序值必须是非负整数");
            entities.add(entity);
        }
        ingredients.saveAll(entities);
    }

    private Supplement find(Long userId, Long id) {
        return supplements.findByIdAndUserIdAndDeletedFalse(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "补剂不存在"));
    }

    private Map<Long, Boolean> expandedBySupplement(Long userId, Collection<Supplement> items) {
        if (items.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = items.stream().map(item -> item.id).toList();
        Map<Long, Boolean> result = new LinkedHashMap<>();
        for (SupplementUiPreference preference : uiPreferences.findByUserIdAndSupplementIdIn(userId, ids)) {
            result.put(preference.supplementId, preference.ingredientsExpanded);
        }
        return result;
    }

    private SupplementView toViewForUser(Long userId, Supplement supplement) {
        boolean expanded = uiPreferences.findByUserIdAndSupplementId(userId, supplement.id)
                .map(preference -> preference.ingredientsExpanded)
                .orElse(false);
        return toView(supplement, expanded);
    }

    private SupplementView toView(Supplement supplement, boolean ingredientsExpanded) {
        List<IngredientView> ingredientViews = ingredients.findBySupplementIdOrderBySortOrderAscIdAsc(supplement.id).stream()
                .map(ingredient -> {
                    BigDecimal daily = ingredient.amountPerUnit.multiply(supplement.dailyAmount);
                    String unit = canonicalUnit(ingredient.unit);
                    return new IngredientView(ingredient.id, ingredient.ingredientKey, ingredient.displayName,
                            clean(ingredient.amountPerUnit), unit, clean(daily), unit,
                            clean(ingredient.iuConversionFactor), ingredient.iuConversionUnit);
                }).toList();
        return new SupplementView(supplement.id, supplement.name, supplement.description,
                clean(supplement.dailyAmount), supplement.unit, supplement.remark, supplement.status,
                supplement.sortOrder, ingredientsExpanded, ingredientViews);
    }

    private int nextSortOrder(Long userId) {
        return supplements.findByUserIdAndDeletedFalseOrderBySortOrderAscIdAsc(userId).stream()
                .map(s -> s.sortOrder == null ? 0 : s.sortOrder)
                .max(Integer::compareTo).orElse(-1) + 1;
    }

    private static UnitAmount normalizeUnit(BigDecimal amount, String rawUnit, BigDecimal factor, String factorUnit) {
        String unit = canonicalUnit(rawUnit);
        if (isMassUnit(unit)) return new UnitAmount(amount.multiply(massToMicrograms(unit)), "mass", "μg");
        if ("IU".equals(unit) && factor != null && factor.compareTo(BigDecimal.ZERO) > 0 && isMassUnit(factorUnit)) {
            return new UnitAmount(amount.multiply(factor).multiply(massToMicrograms(factorUnit)), "mass", "μg");
        }
        return new UnitAmount(amount, "exact:" + unit.toLowerCase(Locale.ROOT), unit.isEmpty() ? "未设置单位" : unit);
    }

    private static BigDecimal massToMicrograms(String unit) {
        return switch (canonicalUnit(unit)) {
            case "g" -> MILLION;
            case "mg" -> THOUSAND;
            case "μg" -> BigDecimal.ONE;
            default -> BigDecimal.ONE;
        };
    }

    private static String normalizeSupportedUnit(String value) {
        String normalized = canonicalUnit(required(value, "有效成分单位", 20));
        if (!Set.of("g", "mg", "μg", "IU").contains(normalized)) {
            throw badRequest("有效成分单位仅支持 g、mg、μg、IU");
        }
        return normalized;
    }

    private static String normalizeMassUnit(String value) {
        String normalized = canonicalUnit(value);
        if (!Set.of("g", "mg", "μg").contains(normalized)) throw badRequest("IU 换算单位仅支持 g、mg、μg");
        return normalized;
    }

    private static boolean isMassUnit(String value) {
        return value != null && Set.of("g", "mg", "μg").contains(value);
    }

    private static String canonicalUnit(String value) {
        String lower = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "g", "克" -> "g";
            case "mg", "毫克" -> "mg";
            case "μg", "µg", "ug", "mcg", "微克" -> "μg";
            case "iu", "国际单位" -> "IU";
            default -> value == null ? "" : value.trim();
        };
    }

    private static String normalizeKey(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private static String required(String value, String label, int maxLength) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) throw badRequest(label + "不能为空");
        if (normalized.length() > maxLength) throw badRequest(label + "不能超过" + maxLength + "个字符");
        return normalized;
    }

    private static String optional(String value, int maxLength) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > maxLength) throw badRequest("文本长度不能超过" + maxLength + "个字符");
        return normalized;
    }

    private static String enumValue(String value, Set<String> allowed, String fallback) {
        String normalized = value == null ? fallback : value.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(normalized) ? normalized : fallback;
    }

    private static BigDecimal clean(BigDecimal value) {
        if (value == null) return null;
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record UnitAmount(BigDecimal amount, String family, String unit) { }

    private static final class NutrientAggregate {
        private final String orderKey;
        private final String key;
        private final String name;
        private final String unit;
        private BigDecimal amount = BigDecimal.ZERO;
        private final Set<String> sources = new LinkedHashSet<>();

        private NutrientAggregate(String orderKey, String key, String name, String unit) {
            this.orderKey = orderKey;
            this.key = key;
            this.name = name;
            this.unit = unit;
        }

        private NutrientView toView(int sortOrder) {
            BigDecimal displayAmount = amount;
            String displayUnit = unit;
            if ("μg".equals(unit)) {
                if (amount.compareTo(MILLION) >= 0) {
                    displayAmount = amount.divide(MILLION, 12, RoundingMode.HALF_UP);
                    displayUnit = "g";
                } else if (amount.compareTo(THOUSAND) >= 0) {
                    displayAmount = amount.divide(THOUSAND, 12, RoundingMode.HALF_UP);
                    displayUnit = "mg";
                }
            }
            return new NutrientView(key, name, clean(displayAmount), displayUnit, List.copyOf(sources), orderKey, sortOrder);
        }
    }

    public record IngredientRequest(String ingredientKey, String ingredientName, BigDecimal amountPerUnit,
                                    String unit, BigDecimal iuConversionFactor, String iuConversionUnit,
                                    Integer sortOrder) { }

    public record IngredientOptionView(
            String ingredientKey,
            String ingredientName,
            String unit,
            BigDecimal iuConversionFactor,
            String iuConversionUnit) { }

    public record SaveRequest(String name, String description, BigDecimal dailyAmount,
                              String unit, String remark, String status,
                              List<IngredientRequest> ingredients) { }

    public record IngredientView(Long id, String key, String name, BigDecimal amountPerUnit, String unit,
                                 BigDecimal dailyIngredientAmount, String dailyIngredientUnit,
                                 BigDecimal iuConversionFactor, String iuConversionUnit) { }

    public record SupplementView(Long id, String name, String description, BigDecimal dailyAmount,
                                 String unit, String remark, String status, Integer sortOrder,
                                 boolean ingredientsExpanded, List<IngredientView> ingredients) { }

    public record UiStateView(Long supplementId, boolean ingredientsExpanded) { }

    public record NutrientView(String key, String name, BigDecimal amount, String unit, List<String> sources, String orderKey, Integer sortOrder) { }

    public record NutrientSummaryView(List<NutrientView> nutrients) { }
}
