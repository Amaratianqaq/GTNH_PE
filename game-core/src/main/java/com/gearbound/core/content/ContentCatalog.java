package com.gearbound.core.content;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 经完整校验的只读内容目录。引擎和界面都只依赖它，不依赖任何具体时代。
 */
public final class ContentCatalog {

    public static final String STEAM_AGE_VERSION = "steam-age/1";

    private final String contentVersion;
    private final List<AgeDef> ages;
    private final List<ResourceDef> resources;
    private final List<GatherActionDef> actions;
    private final List<BuildingDef> buildings;
    private final List<RecipeDef> recipes;
    private final List<MilestoneDef> milestones;
    private final Map<String, AgeDef> agesById;
    private final Map<String, ResourceDef> resourcesById;
    private final Map<String, GatherActionDef> actionsById;
    private final Map<String, BuildingDef> buildingsById;
    private final Map<String, RecipeDef> recipesById;
    private final Map<String, MilestoneDef> milestonesById;

    private ContentCatalog(
            String contentVersion,
            List<AgeDef> ages,
            List<ResourceDef> resources,
            List<GatherActionDef> actions,
            List<BuildingDef> buildings,
            List<RecipeDef> recipes,
            List<MilestoneDef> milestones
    ) {
        this.contentVersion = contentVersion;
        this.ages = List.copyOf(ages);
        this.resources = List.copyOf(resources);
        this.actions = List.copyOf(actions);
        this.buildings = List.copyOf(buildings);
        this.recipes = List.copyOf(recipes);
        this.milestones = List.copyOf(milestones);
        this.agesById = index(this.ages, AgeDef::id);
        this.resourcesById = index(this.resources, ResourceDef::id);
        this.actionsById = index(this.actions, GatherActionDef::id);
        this.buildingsById = index(this.buildings, BuildingDef::id);
        this.recipesById = index(this.recipes, RecipeDef::id);
        this.milestonesById = index(this.milestones, MilestoneDef::id);
    }

    public static ContentCatalog steamAge() {
        return builder(STEAM_AGE_VERSION).add(new SteamAgeContentPack()).build();
    }

    public static ContentCatalog from(String contentVersion, List<? extends ContentPack> packs) {
        Builder builder = builder(contentVersion);
        packs.forEach(builder::add);
        return builder.build();
    }

    public static Builder builder(String contentVersion) {
        return new Builder(contentVersion);
    }

    private static <T> Map<String, T> index(List<T> values, java.util.function.Function<T, String> id) {
        Map<String, T> result = new LinkedHashMap<>();
        values.forEach(value -> result.put(id.apply(value), value));
        return Collections.unmodifiableMap(result);
    }

    public String contentVersion() {
        return contentVersion;
    }

    public List<AgeDef> ages() {
        return ages;
    }

    public List<ResourceDef> resources() {
        return resources;
    }

    public List<GatherActionDef> actions() {
        return actions;
    }

    public List<BuildingDef> buildings() {
        return buildings;
    }

    public List<RecipeDef> recipes() {
        return recipes;
    }

    public List<MilestoneDef> milestones() {
        return milestones;
    }

    public String initialAgeId() {
        return ages.getFirst().id();
    }

    public AgeDef age(String id) {
        return required(agesById, id, "时代");
    }

    public Optional<ResourceDef> findResource(String id) {
        return Optional.ofNullable(resourcesById.get(id));
    }

    public Optional<GatherActionDef> findAction(String id) {
        return Optional.ofNullable(actionsById.get(id));
    }

    public Optional<BuildingDef> findBuilding(String id) {
        return Optional.ofNullable(buildingsById.get(id));
    }

    public Optional<RecipeDef> findRecipe(String id) {
        return Optional.ofNullable(recipesById.get(id));
    }

    public Optional<MilestoneDef> findMilestone(String id) {
        return Optional.ofNullable(milestonesById.get(id));
    }

    public Optional<AgeDef> nextAge(String currentAgeId) {
        int currentOrder = age(currentAgeId).order();
        return ages.stream().filter(age -> age.order() > currentOrder).findFirst();
    }

    /**
     * 判断 requiredAge 是否已经被 currentAge 覆盖。所有解锁判断都走这里，避免硬编码时代名称。
     */
    public boolean isUnlocked(String requiredAge, String currentAge) {
        return age(requiredAge).order() <= age(currentAge).order();
    }

    public List<RecipeDef> recipesForBuilding(String buildingId) {
        return recipes.stream().filter(recipe -> recipe.buildingId().equals(buildingId)).toList();
    }

    private static <T> T required(Map<String, T> values, String id, String kind) {
        T value = values.get(id);
        if (value == null) {
            throw new IllegalArgumentException(kind + "不存在：" + id);
        }
        return value;
    }

    /**
     * 内容包注册入口。所有引用在 build() 时统一检查，错误会一次性汇总抛出。
     */
    public static final class Builder {

        private final String contentVersion;
        private final List<String> problems = new ArrayList<>();
        private final Map<String, AgeDef> ages = new LinkedHashMap<>();
        private final Map<String, ResourceDef> resources = new LinkedHashMap<>();
        private final Map<String, GatherActionDef> actions = new LinkedHashMap<>();
        private final Map<String, BuildingDef> buildings = new LinkedHashMap<>();
        private final Map<String, RecipeDef> recipes = new LinkedHashMap<>();
        private final Map<String, MilestoneDef> milestones = new LinkedHashMap<>();

        private Builder(String contentVersion) {
            this.contentVersion = contentVersion;
        }

        public Builder add(ContentPack pack) {
            Objects.requireNonNull(pack, "pack 不能为空");
            pack.register(this);
            return this;
        }

        public Builder age(AgeDef value) {
            return put(ages, "时代", value == null ? null : value.id(), value);
        }

        public Builder resource(ResourceDef value) {
            return put(resources, "资源", value == null ? null : value.id(), value);
        }

        public Builder action(GatherActionDef value) {
            return put(actions, "行动", value == null ? null : value.id(), value);
        }

        public Builder building(BuildingDef value) {
            return put(buildings, "设备", value == null ? null : value.id(), value);
        }

        public Builder recipe(RecipeDef value) {
            return put(recipes, "配方", value == null ? null : value.id(), value);
        }

        public Builder milestone(MilestoneDef value) {
            return put(milestones, "里程碑", value == null ? null : value.id(), value);
        }

        private <T> Builder put(Map<String, T> target, String kind, String id, T value) {
            if (value == null) {
                problems.add(kind + "定义不能为空");
                return this;
            }
            if (id == null || id.isBlank()) {
                problems.add(kind + "的 id 不能为空");
                return this;
            }
            if (target.putIfAbsent(id, value) != null) {
                problems.add(kind + " id 重复：" + id);
            }
            return this;
        }

        public ContentCatalog build() {
            if (contentVersion == null || contentVersion.isBlank()) {
                problems.add("contentVersion 不能为空");
            }
            if (ages.isEmpty()) {
                problems.add("至少需要定义一个时代");
            }
            if (resources.isEmpty()) {
                problems.add("至少需要定义一种资源");
            }

            List<AgeDef> sortedAges = new ArrayList<>(ages.values());
            sortedAges.sort(Comparator.comparingInt(AgeDef::order));
            Map<String, Integer> orderById = new LinkedHashMap<>();
            for (AgeDef age : sortedAges) {
                requireText(problems, "时代 " + age.id(), age.name(), age.icon(), age.summary());
                if (age.order() < 0) {
                    problems.add("时代 " + age.id() + " 的 order 不能为负");
                }
                if (orderById.putIfAbsent(age.id(), age.order()) != null) {
                    problems.add("时代 id 重复：" + age.id());
                }
            }
            for (int i = 0; i < sortedAges.size(); i++) {
                if (sortedAges.get(i).order() != i) {
                    problems.add("时代 order 必须从 0 开始连续递增，发现不连续或重复的 order");
                    break;
                }
            }

            for (ResourceDef resource : resources.values()) {
                requireText(problems, "资源 " + resource.id(), resource.name(), resource.icon(),
                        resource.category(), resource.description());
            }

            Map<String, Integer> earliestProductionOrder = new LinkedHashMap<>();
            for (GatherActionDef action : actions.values()) {
                requireText(problems, "行动 " + action.id(), action.name(), action.icon(), action.description());
                requireAge(problems, orderById, "行动 " + action.id(), action.requiredAge());
                if (action.durationMillis() <= 0) {
                    problems.add("行动 " + action.id() + " 的 durationMillis 必须大于 0");
                }
                validateAmounts(problems, resources, "行动 " + action.id(), "outputs", action.outputs(), false);
                noteProduction(action.requiredAge(), action.outputs(), orderById, earliestProductionOrder);
            }

            for (BuildingDef building : buildings.values()) {
                requireText(problems, "设备 " + building.id(), building.name(), building.icon(),
                        building.description());
                requireAge(problems, orderById, "设备 " + building.id(), building.requiredAge());
                if (building.maxCount() <= 0) {
                    problems.add("设备 " + building.id() + " 的 maxCount 必须大于 0");
                }
                validateAmounts(problems, resources, "设备 " + building.id(), "cost", building.cost(), true);
            }

            for (RecipeDef recipe : recipes.values()) {
                requireText(problems, "配方 " + recipe.id(), recipe.name(), recipe.description());
                requireAge(problems, orderById, "配方 " + recipe.id(), recipe.requiredAge());
                if (recipe.durationMillis() <= 0) {
                    problems.add("配方 " + recipe.id() + " 的 durationMillis 必须大于 0");
                }
                BuildingDef building = buildings.get(recipe.buildingId());
                if (building == null) {
                    problems.add("配方 " + recipe.id() + " 引用了未知设备：" + recipe.buildingId());
                } else if (orderById.getOrDefault(recipe.requiredAge(), -1)
                        < orderById.getOrDefault(building.requiredAge(), Integer.MAX_VALUE)) {
                    problems.add("配方 " + recipe.id() + " 的解锁时代早于其设备 " + building.id());
                }
                validateAmounts(problems, resources, "配方 " + recipe.id(), "inputs", recipe.inputs(), true);
                validateAmounts(problems, resources, "配方 " + recipe.id(), "outputs", recipe.outputs(), false);
                noteProduction(recipe.requiredAge(), recipe.outputs(), orderById, earliestProductionOrder);
            }

            Map<String, Integer> advancingCount = new LinkedHashMap<>();
            for (MilestoneDef milestone : milestones.values()) {
                requireText(problems, "里程碑 " + milestone.id(), milestone.name(), milestone.icon(),
                        milestone.description());
                requireAge(problems, orderById, "里程碑 " + milestone.id(), milestone.requiredAge());
                if (milestone.requirements() == null || milestone.requirements().isEmpty()) {
                    problems.add("里程碑 " + milestone.id() + " 至少需要一项条件");
                } else {
                    for (Requirement requirement : milestone.requirements()) {
                        validateRequirement(problems, resources, buildings, orderById, earliestProductionOrder,
                                milestone, requirement);
                    }
                }
                if (milestone.advancesToAge() == null) {
                    continue;
                }
                Integer targetOrder = orderById.get(milestone.advancesToAge());
                if (targetOrder == null) {
                    problems.add("里程碑 " + milestone.id() + " 指向未知时代：" + milestone.advancesToAge());
                    continue;
                }
                Integer requiredOrder = orderById.get(milestone.requiredAge());
                if (targetOrder == 0) {
                    problems.add("里程碑 " + milestone.id() + " 不能指向初始时代");
                } else if (requiredOrder != null && targetOrder != requiredOrder + 1) {
                    problems.add("里程碑 " + milestone.id() + " 必须推进到紧接着的下一个时代");
                }
                advancingCount.merge(milestone.advancesToAge(), 1, Integer::sum);
            }
            for (int i = 1; i < sortedAges.size(); i++) {
                AgeDef age = sortedAges.get(i);
                int count = advancingCount.getOrDefault(age.id(), 0);
                if (count != 1) {
                    problems.add("非初始时代 " + age.id() + " 必须恰好有一个可推进到它的里程碑，当前为 " + count);
                }
            }

            if (!problems.isEmpty()) {
                throw new ContentValidationException(List.copyOf(problems));
            }
            return new ContentCatalog(
                    contentVersion,
                    sortedAges,
                    new ArrayList<>(resources.values()),
                    new ArrayList<>(actions.values()),
                    new ArrayList<>(buildings.values()),
                    new ArrayList<>(recipes.values()),
                    new ArrayList<>(milestones.values())
            );
        }

        private static void noteProduction(
                String requiredAge,
                Map<String, Integer> outputs,
                Map<String, Integer> orderById,
                Map<String, Integer> earliestProductionOrder
        ) {
            Integer ageOrder = orderById.get(requiredAge);
            if (ageOrder == null || outputs == null) {
                return;
            }
            for (String resourceId : outputs.keySet()) {
                earliestProductionOrder.merge(resourceId, ageOrder, Math::min);
            }
        }

        private static void validateRequirement(
                List<String> problems,
                Map<String, ResourceDef> resources,
                Map<String, BuildingDef> buildings,
                Map<String, Integer> orderById,
                Map<String, Integer> earliestProductionOrder,
                MilestoneDef milestone,
                Requirement requirement
        ) {
            if (requirement == null) {
                problems.add("里程碑 " + milestone.id() + " 包含空条件");
                return;
            }
            Long amount;
            if (requirement instanceof Requirement.HaveResource value) {
                amount = value.amount();
                if (!resources.containsKey(value.resourceId())) {
                    problems.add("里程碑 " + milestone.id() + " 引用了未知资源：" + value.resourceId());
                }
                ensureProducibleBy(problems, orderById, earliestProductionOrder, milestone,
                        value.resourceId(), amount);
            } else if (requirement instanceof Requirement.LifetimeProduced value) {
                amount = value.amount();
                if (!resources.containsKey(value.resourceId())) {
                    problems.add("里程碑 " + milestone.id() + " 引用了未知资源：" + value.resourceId());
                }
                ensureProducibleBy(problems, orderById, earliestProductionOrder, milestone,
                        value.resourceId(), amount);
            } else if (requirement instanceof Requirement.BuildingCount value) {
                amount = value.amount();
                BuildingDef building = buildings.get(value.buildingId());
                if (building == null) {
                    problems.add("里程碑 " + milestone.id() + " 引用了未知设备：" + value.buildingId());
                } else {
                    Integer milestoneOrder = orderById.get(milestone.requiredAge());
                    Integer buildingOrder = orderById.get(building.requiredAge());
                    if (milestoneOrder != null && buildingOrder != null && buildingOrder > milestoneOrder) {
                        problems.add("里程碑 " + milestone.id() + " 要求的设备 " + building.id()
                                + " 在其所处时代之后才解锁");
                    }
                }
            } else {
                problems.add("里程碑 " + milestone.id() + " 包含未知条件类型");
                return;
            }
            if (amount == null || amount <= 0) {
                problems.add("里程碑 " + milestone.id() + " 的条件数量必须大于 0");
            }
        }

        private static void ensureProducibleBy(
                List<String> problems,
                Map<String, Integer> orderById,
                Map<String, Integer> earliestProductionOrder,
                MilestoneDef milestone,
                String resourceId,
                Long amount
        ) {
            if (amount == null || amount <= 0) {
                return;
            }
            Integer availableOrder = earliestProductionOrder.get(resourceId);
            Integer milestoneOrder = orderById.get(milestone.requiredAge());
            if (availableOrder == null) {
                problems.add("里程碑 " + milestone.id() + " 要求的资源 " + resourceId + " 没有任何产出途径");
            } else if (milestoneOrder != null && availableOrder > milestoneOrder) {
                problems.add("里程碑 " + milestone.id() + " 要求的资源 " + resourceId
                        + " 在其所处时代之后才可生产");
            }
        }

        private static void requireAge(
                List<String> problems,
                Map<String, Integer> orderById,
                String owner,
                String requiredAge
        ) {
            if (requiredAge == null || !orderById.containsKey(requiredAge)) {
                problems.add(owner + " 引用了未知时代：" + requiredAge);
            }
        }

        private static void requireText(List<String> problems, String owner, String... values) {
            for (String value : values) {
                if (value == null || value.isBlank()) {
                    problems.add(owner + " 存在空的名称、图标或说明");
                    return;
                }
            }
        }

        private static void validateAmounts(
                List<String> problems,
                Map<String, ResourceDef> resources,
                String owner,
                String field,
                Map<String, Integer> amounts,
                boolean allowEmpty
        ) {
            if (amounts == null) {
                problems.add(owner + " 的 " + field + " 不能为空");
                return;
            }
            if (!allowEmpty && amounts.isEmpty()) {
                problems.add(owner + " 的 " + field + " 至少需要一项");
            }
            Set<String> seen = new LinkedHashSet<>();
            amounts.forEach((resourceId, amount) -> {
                if (!seen.add(resourceId)) {
                    problems.add(owner + " 的 " + field + " 包含重复资源：" + resourceId);
                }
                if (!resources.containsKey(resourceId)) {
                    problems.add(owner + " 的 " + field + " 引用了未知资源：" + resourceId);
                }
                if (amount == null || amount <= 0) {
                    problems.add(owner + " 的 " + field + " 中 " + resourceId + " 的数量必须大于 0");
                }
            });
        }
    }
}
