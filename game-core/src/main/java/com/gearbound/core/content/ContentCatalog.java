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
    private final List<ToolDef> tools;
    private final List<CraftingStationDef> craftingStations;
    private final List<CraftingRecipeDef> craftingRecipes;
    private final List<StructureBlueprintDef> structureBlueprints;
    private final List<OreSiteDef> oreSites;
    private final List<QuestDef> quests;
    private final Map<String, AgeDef> agesById;
    private final Map<String, ResourceDef> resourcesById;
    private final Map<String, GatherActionDef> actionsById;
    private final Map<String, BuildingDef> buildingsById;
    private final Map<String, RecipeDef> recipesById;
    private final Map<String, MilestoneDef> milestonesById;
    private final Map<String, ToolDef> toolsById;
    private final Map<String, CraftingStationDef> craftingStationsById;
    private final Map<String, CraftingRecipeDef> craftingRecipesById;
    private final Map<String, StructureBlueprintDef> structureBlueprintsById;
    private final Map<String, OreSiteDef> oreSitesById;
    private final Map<String, QuestDef> questsById;

    private ContentCatalog(
            String contentVersion,
            List<AgeDef> ages,
            List<ResourceDef> resources,
            List<GatherActionDef> actions,
            List<BuildingDef> buildings,
            List<RecipeDef> recipes,
            List<MilestoneDef> milestones,
            List<ToolDef> tools,
            List<CraftingStationDef> craftingStations,
            List<CraftingRecipeDef> craftingRecipes,
            List<StructureBlueprintDef> structureBlueprints,
            List<OreSiteDef> oreSites,
            List<QuestDef> quests
    ) {
        this.contentVersion = contentVersion;
        this.ages = List.copyOf(ages);
        this.resources = List.copyOf(resources);
        this.actions = List.copyOf(actions);
        this.buildings = List.copyOf(buildings);
        this.recipes = List.copyOf(recipes);
        this.milestones = List.copyOf(milestones);
        this.tools = List.copyOf(tools);
        this.craftingStations = List.copyOf(craftingStations);
        this.craftingRecipes = List.copyOf(craftingRecipes);
        this.structureBlueprints = List.copyOf(structureBlueprints);
        this.oreSites = List.copyOf(oreSites);
        this.quests = List.copyOf(quests);
        this.agesById = index(this.ages, AgeDef::id);
        this.resourcesById = index(this.resources, ResourceDef::id);
        this.actionsById = index(this.actions, GatherActionDef::id);
        this.buildingsById = index(this.buildings, BuildingDef::id);
        this.recipesById = index(this.recipes, RecipeDef::id);
        this.milestonesById = index(this.milestones, MilestoneDef::id);
        this.toolsById = index(this.tools, ToolDef::id);
        this.craftingStationsById = index(this.craftingStations, CraftingStationDef::id);
        this.craftingRecipesById = index(this.craftingRecipes, CraftingRecipeDef::id);
        this.structureBlueprintsById = index(this.structureBlueprints, StructureBlueprintDef::id);
        this.oreSitesById = index(this.oreSites, OreSiteDef::id);
        this.questsById = index(this.quests, QuestDef::id);
    }

    public static ContentCatalog steamAge() {
        return steamAge(100);
    }

    /**
     * S1.12 的统一节奏旋钮：在保持基础配方表/比例不变的前提下，等比缩放所有
     * 采集、设备配方、手工配方与矿点元数据的周期。100 为基准；服务器默认读
     * gearbound.duration-scale-percent（首轮调参为 550，即 ×5.5）。
     */
    public static ContentCatalog steamAge(int durationScalePercent) {
        Builder builder = builder(STEAM_AGE_VERSION);
        builder.durationScalePercent(durationScalePercent);
        return builder.add(new SteamAgeContentPack()).build();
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

    public List<ToolDef> tools() {
        return tools;
    }

    public List<CraftingStationDef> craftingStations() {
        return craftingStations;
    }

    public List<CraftingRecipeDef> craftingRecipes() {
        return craftingRecipes;
    }

    public List<StructureBlueprintDef> structureBlueprints() {
        return structureBlueprints;
    }

    public List<OreSiteDef> oreSites() {
        return oreSites;
    }

    public List<QuestDef> quests() {
        return quests;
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

    public Optional<ToolDef> findTool(String id) {
        return Optional.ofNullable(toolsById.get(id));
    }

    public Optional<CraftingStationDef> findCraftingStation(String id) {
        return Optional.ofNullable(craftingStationsById.get(id));
    }

    public Optional<CraftingRecipeDef> findCraftingRecipe(String id) {
        return Optional.ofNullable(craftingRecipesById.get(id));
    }

    public Optional<StructureBlueprintDef> findStructureBlueprint(String id) {
        return Optional.ofNullable(structureBlueprintsById.get(id));
    }

    public Optional<OreSiteDef> findOreSite(String id) {
        return Optional.ofNullable(oreSitesById.get(id));
    }

    public Optional<QuestDef> findQuest(String id) {
        return Optional.ofNullable(questsById.get(id));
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

    public List<CraftingRecipeDef> craftingRecipesForStation(String stationId) {
        return craftingRecipes.stream().filter(recipe -> recipe.stationId().equals(stationId)).toList();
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
        private final Map<String, ToolDef> tools = new LinkedHashMap<>();
        private final Map<String, CraftingStationDef> craftingStations = new LinkedHashMap<>();
        private final Map<String, CraftingRecipeDef> craftingRecipes = new LinkedHashMap<>();
        private final Map<String, StructureBlueprintDef> structureBlueprints = new LinkedHashMap<>();
        private final Map<String, OreSiteDef> oreSites = new LinkedHashMap<>();
        private final Map<String, QuestDef> quests = new LinkedHashMap<>();
        private int durationScalePercent = 100;

        private Builder(String contentVersion) {
            this.contentVersion = contentVersion;
        }

        public Builder add(ContentPack pack) {
            Objects.requireNonNull(pack, "pack 不能为空");
            pack.register(this);
            return this;
        }

        public Builder durationScalePercent(int percent) {
            if (percent <= 0) {
                problems.add("时长缩放百分比必须大于 0");
            } else {
                durationScalePercent = percent;
            }
            return this;
        }

        private long scaledDuration(long durationMillis) {
            if (durationScalePercent == 100) {
                return durationMillis;
            }
            return Math.max(1, Math.round(durationMillis * durationScalePercent / 100.0));
        }

        public Builder age(AgeDef value) {
            return put(ages, "时代", value == null ? null : value.id(), value);
        }

        public Builder resource(ResourceDef value) {
            return put(resources, "资源", value == null ? null : value.id(), value);
        }

        public Builder action(GatherActionDef value) {
            if (value != null && durationScalePercent != 100) {
                value = new GatherActionDef(value.id(), value.name(), value.icon(), value.description(),
                        value.requiredAge(), scaledDuration(value.durationMillis()), value.outputs(),
                        value.toolRequirements());
            }
            return put(actions, "行动", value == null ? null : value.id(), value);
        }

        public Builder building(BuildingDef value) {
            return put(buildings, "设备", value == null ? null : value.id(), value);
        }

        public Builder recipe(RecipeDef value) {
            if (value != null && durationScalePercent != 100) {
                value = new RecipeDef(value.id(), value.buildingId(), value.name(), value.description(),
                        value.requiredAge(), scaledDuration(value.durationMillis()), value.inputs(), value.outputs(),
                        value.reusableInputs());
            }
            return put(recipes, "配方", value == null ? null : value.id(), value);
        }

        public Builder milestone(MilestoneDef value) {
            return put(milestones, "里程碑", value == null ? null : value.id(), value);
        }

        public Builder tool(ToolDef value) {
            return put(tools, "工具", value == null ? null : value.id(), value);
        }

        public Builder craftingStation(CraftingStationDef value) {
            return put(craftingStations, "制作站", value == null ? null : value.id(), value);
        }

        public Builder craftingRecipe(CraftingRecipeDef value) {
            if (value != null && durationScalePercent != 100) {
                value = new CraftingRecipeDef(value.id(), value.stationId(), value.name(), value.description(),
                        value.requiredAge(), scaledDuration(value.durationMillis()), value.inputs(), value.outputs(),
                        value.toolRequirements(), value.toolOutputs());
            }
            return put(craftingRecipes, "制作配方", value == null ? null : value.id(), value);
        }

        public Builder structureBlueprint(StructureBlueprintDef value) {
            return put(structureBlueprints, "结构蓝图", value == null ? null : value.id(), value);
        }

        public Builder oreSite(OreSiteDef value) {
            if (value != null && durationScalePercent != 100) {
                value = new OreSiteDef(value.id(), value.name(), value.icon(), value.description(),
                        value.requiredAge(), value.resourceId(), value.siteType(), value.yieldPerHarvest(),
                        scaledDuration(value.harvestDurationMillis()), value.toolRequirements(),
                        value.guaranteedInStartingArea(), value.harvestActionId());
            }
            return put(oreSites, "矿点", value == null ? null : value.id(), value);
        }

        public Builder quest(QuestDef value) {
            return put(quests, "任务", value == null ? null : value.id(), value);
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

            for (ToolDef tool : tools.values()) {
                requireText(problems, "工具 " + tool.id(), tool.name(), tool.icon(), tool.description(), tool.family());
                if (tool.tier() <= 0) {
                    problems.add("工具 " + tool.id() + " 的 tier 必须大于 0");
                }
                if (tool.maxDurability() <= 0) {
                    problems.add("工具 " + tool.id() + " 的 maxDurability 必须大于 0");
                }
                validateAmounts(problems, resources, "工具 " + tool.id(), "repairCost", tool.repairCost(), true);
            }

            Map<String, Integer> earliestProductionOrder = new LinkedHashMap<>();
            for (GatherActionDef action : actions.values()) {
                requireText(problems, "行动 " + action.id(), action.name(), action.icon(), action.description());
                requireAge(problems, orderById, "行动 " + action.id(), action.requiredAge());
                if (action.durationMillis() <= 0) {
                    problems.add("行动 " + action.id() + " 的 durationMillis 必须大于 0");
                }
                validateAmounts(problems, resources, "行动 " + action.id(), "outputs", action.outputs(), false);
                validateToolRequirements(problems, tools, "行动 " + action.id(), action.toolRequirements());
                noteProduction(action.requiredAge(), action.outputs(), orderById, earliestProductionOrder);
            }

            for (CraftingStationDef station : craftingStations.values()) {
                requireText(problems, "制作站 " + station.id(), station.name(), station.icon(), station.description());
                requireAge(problems, orderById, "制作站 " + station.id(), station.requiredAge());
                if (station.requiredBuildingId() == null) {
                    continue;
                }
                BuildingDef requiredBuilding = buildings.get(station.requiredBuildingId());
                if (requiredBuilding == null) {
                    problems.add("制作站 " + station.id() + " 引用了未知建筑：" + station.requiredBuildingId());
                    continue;
                }
                Integer stationOrder = orderById.get(station.requiredAge());
                Integer buildingOrder = orderById.get(requiredBuilding.requiredAge());
                if (stationOrder != null && buildingOrder != null && buildingOrder > stationOrder) {
                    problems.add("制作站 " + station.id() + " 所需建筑 " + requiredBuilding.id()
                            + " 在其解锁时代之后才可建造");
                }
            }

            for (BuildingDef building : buildings.values()) {
                requireText(problems, "设备 " + building.id(), building.name(), building.icon(),
                        building.description());
                requireAge(problems, orderById, "设备 " + building.id(), building.requiredAge());
                if (building.maxCount() <= 0) {
                    problems.add("设备 " + building.id() + " 的 maxCount 必须大于 0");
                }
                validateAmounts(problems, resources, "设备 " + building.id(), "cost", building.cost(), true);
                if (building.blueprintId() != null && !structureBlueprints.containsKey(building.blueprintId())) {
                    problems.add("设备 " + building.id() + " 引用了未知结构蓝图：" + building.blueprintId());
                }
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
                validateAmounts(problems, resources, "配方 " + recipe.id(), "reusableInputs",
                        recipe.reusableInputs(), true);
                if (recipe.inputs() != null && recipe.reusableInputs() != null) {
                    for (String resourceId : recipe.reusableInputs().keySet()) {
                        if (recipe.inputs().containsKey(resourceId)) {
                            problems.add("配方 " + recipe.id()
                                    + " 的 reusableInputs 不能与 inputs 重叠：" + resourceId);
                        }
                    }
                }
                noteProduction(recipe.requiredAge(), recipe.outputs(), orderById, earliestProductionOrder);
            }

            for (StructureBlueprintDef blueprint : structureBlueprints.values()) {
                validateBlueprint(problems, orderById, blueprint);
            }

            for (OreSiteDef site : oreSites.values()) {
                validateOreSite(problems, orderById, resources, tools, actions, site);
            }

            for (CraftingRecipeDef recipe : craftingRecipes.values()) {
                requireText(problems, "制作配方 " + recipe.id(), recipe.name(), recipe.description());
                requireAge(problems, orderById, "制作配方 " + recipe.id(), recipe.requiredAge());
                CraftingStationDef station = craftingStations.get(recipe.stationId());
                if (station == null) {
                    problems.add("制作配方 " + recipe.id() + " 引用了未知制作站：" + recipe.stationId());
                } else if (orderById.getOrDefault(recipe.requiredAge(), -1)
                        < orderById.getOrDefault(station.requiredAge(), Integer.MAX_VALUE)) {
                    problems.add("制作配方 " + recipe.id() + " 的解锁时代早于其制作站 " + station.id());
                }
                if (recipe.durationMillis() <= 0) {
                    problems.add("制作配方 " + recipe.id() + " 的 durationMillis 必须大于 0");
                }
                validateAmounts(problems, resources, "制作配方 " + recipe.id(), "inputs", recipe.inputs(), false);
                validateAmounts(problems, resources, "制作配方 " + recipe.id(), "outputs", recipe.outputs(), true);
                validateToolOutputs(problems, tools, "制作配方 " + recipe.id(), recipe.toolOutputs());
                boolean hasResourceOutputs = recipe.outputs() != null && !recipe.outputs().isEmpty();
                boolean hasToolOutputs = recipe.toolOutputs() != null && !recipe.toolOutputs().isEmpty();
                if (!hasResourceOutputs && !hasToolOutputs) {
                    problems.add("制作配方 " + recipe.id() + " 的 outputs 与 toolOutputs 至少需要一项");
                }
                validateToolRequirements(problems, tools, "制作配方 " + recipe.id(), recipe.toolRequirements());
                noteProduction(recipe.requiredAge(), recipe.outputs(), orderById, earliestProductionOrder);
            }

            for (QuestDef quest : quests.values()) {
                validateQuest(problems, orderById, resources, buildings, earliestProductionOrder, quest);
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
                                "里程碑 " + milestone.id(), milestone.requiredAge(), requirement);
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
                    new ArrayList<>(milestones.values()),
                    new ArrayList<>(tools.values()),
                    new ArrayList<>(craftingStations.values()),
                    new ArrayList<>(craftingRecipes.values()),
                    new ArrayList<>(structureBlueprints.values()),
                    new ArrayList<>(oreSites.values()),
                    new ArrayList<>(quests.values())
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

        private static void validateToolRequirements(
                List<String> problems,
                Map<String, ToolDef> tools,
                String owner,
                List<ToolRequirement> requirements
        ) {
            if (requirements == null) {
                problems.add(owner + " 的 toolRequirements 不能为空");
                return;
            }
            Set<String> families = new LinkedHashSet<>();
            for (ToolRequirement requirement : requirements) {
                if (requirement == null) {
                    problems.add(owner + " 包含空工具要求");
                    continue;
                }
                String family = requirement.family();
                if (family == null || family.isBlank()) {
                    problems.add(owner + " 的工具要求 family 不能为空");
                    continue;
                }
                if (!families.add(family)) {
                    problems.add(owner + " 对工具类别 " + family + " 重复提出要求");
                }
                if (requirement.minTier() <= 0) {
                    problems.add(owner + " 对工具类别 " + family + " 的 minTier 必须大于 0");
                }
                boolean satisfiable = tools.values().stream()
                        .anyMatch(tool -> family.equals(tool.family()) && tool.tier() >= requirement.minTier());
                if (!satisfiable) {
                    problems.add(owner + " 的工具要求 " + family + "（至少 " + requirement.minTier()
                            + " 级）没有工具定义可满足");
                }
            }
        }

        private static void validateToolOutputs(
                List<String> problems,
                Map<String, ToolDef> tools,
                String owner,
                List<String> toolOutputs
        ) {
            if (toolOutputs == null) {
                problems.add(owner + " 的 toolOutputs 不能为空");
                return;
            }
            Set<String> seen = new LinkedHashSet<>();
            for (String toolId : toolOutputs) {
                if (toolId == null || toolId.isBlank()) {
                    problems.add(owner + " 的 toolOutputs 包含空工具 id");
                    continue;
                }
                if (!seen.add(toolId)) {
                    problems.add(owner + " 的 toolOutputs 重复工具：" + toolId);
                }
                if (!tools.containsKey(toolId)) {
                    problems.add(owner + " 的 toolOutputs 引用了未知工具：" + toolId);
                }
            }
        }

        private static void validateBlueprint(
                List<String> problems,
                Map<String, Integer> orderById,
                StructureBlueprintDef blueprint
        ) {
            requireText(problems, "结构蓝图 " + blueprint.id(), blueprint.name(), blueprint.icon(),
                    blueprint.description());
            requireAge(problems, orderById, "结构蓝图 " + blueprint.id(), blueprint.requiredAge());
            boolean dimensionsValid = blueprint.width() > 0 && blueprint.height() > 0;
            if (!dimensionsValid) {
                problems.add("结构蓝图 " + blueprint.id() + " 的 width 与 height 必须大于 0");
            }
            if (blueprint.legend() == null || blueprint.legend().isEmpty()) {
                problems.add("结构蓝图 " + blueprint.id() + " 的 legend 不能为空");
            } else {
                blueprint.legend().forEach((token, selector) -> {
                    if (token == null || token.isBlank() || selector == null || selector.isBlank()) {
                        problems.add("结构蓝图 " + blueprint.id() + " 的 legend 中 token 与选择器不能为空");
                    }
                });
            }
            if (dimensionsValid && (blueprint.controllerX() < 0 || blueprint.controllerX() >= blueprint.width()
                    || blueprint.controllerY() < 0 || blueprint.controllerY() >= blueprint.height())) {
                problems.add("结构蓝图 " + blueprint.id() + " 的控制器坐标超出蓝图范围");
            }
            if (blueprint.rows() == null) {
                problems.add("结构蓝图 " + blueprint.id() + " 的 rows 不能为空");
                return;
            }
            if (dimensionsValid && blueprint.rows().size() != blueprint.height()) {
                problems.add("结构蓝图 " + blueprint.id() + " 的 rows 行数应等于 height " + blueprint.height()
                        + "，实际为 " + blueprint.rows().size());
            }
            if (!dimensionsValid) {
                return;
            }
            int checkedRows = Math.min(blueprint.rows().size(), blueprint.height());
            for (int y = 0; y < checkedRows; y++) {
                String row = blueprint.rows().get(y);
                if (row == null || row.isBlank()) {
                    problems.add("结构蓝图 " + blueprint.id() + " 的第 " + (y + 1) + " 行不能为空");
                    continue;
                }
                String[] tokens = row.trim().split("\\s+");
                if (tokens.length != blueprint.width()) {
                    problems.add("结构蓝图 " + blueprint.id() + " 的第 " + (y + 1) + " 行应有 "
                            + blueprint.width() + " 个 token，实际为 " + tokens.length);
                }
                for (int x = 0; x < tokens.length; x++) {
                    if (blueprint.legend() == null || !blueprint.legend().containsKey(tokens[x])) {
                        problems.add("结构蓝图 " + blueprint.id() + " 的 (" + x + "," + y
                                + ") 引用了图例中不存在的 token：" + tokens[x]);
                    }
                }
            }
        }

        private static void validateOreSite(
                List<String> problems,
                Map<String, Integer> orderById,
                Map<String, ResourceDef> resources,
                Map<String, ToolDef> tools,
                Map<String, GatherActionDef> actions,
                OreSiteDef site
        ) {
            requireText(problems, "矿点 " + site.id(), site.name(), site.icon(), site.description());
            requireAge(problems, orderById, "矿点 " + site.id(), site.requiredAge());
            if (site.resourceId() == null || !resources.containsKey(site.resourceId())) {
                problems.add("矿点 " + site.id() + " 引用了未知资源：" + site.resourceId());
            }
            if (site.siteType() == null
                    || !Set.of("outcrop", "small_ore", "vein").contains(site.siteType())) {
                problems.add("矿点 " + site.id() + " 的 siteType 必须是 outcrop、small_ore 或 vein");
            }
            if (site.yieldPerHarvest() <= 0) {
                problems.add("矿点 " + site.id() + " 的 yieldPerHarvest 必须大于 0");
            }
            if (site.harvestDurationMillis() <= 0) {
                problems.add("矿点 " + site.id() + " 的 harvestDurationMillis 必须大于 0");
            }
            validateToolRequirements(problems, tools, "矿点 " + site.id(), site.toolRequirements());
            if (site.harvestActionId() == null || site.harvestActionId().isBlank()) {
                problems.add("矿点 " + site.id() + " 的 harvestActionId 不能为空");
                return;
            }
            GatherActionDef action = actions.get(site.harvestActionId());
            if (action == null) {
                problems.add("矿点 " + site.id() + " 引用了未知采集行动：" + site.harvestActionId());
                return;
            }
            if (!Objects.equals(site.requiredAge(), action.requiredAge())) {
                problems.add("矿点 " + site.id() + " 的解锁时代与采集行动 " + action.id() + " 不一致");
            }
            if (site.harvestDurationMillis() != action.durationMillis()) {
                problems.add("矿点 " + site.id() + " 的周期与采集行动 " + action.id() + " 不一致");
            }
            if (!Objects.equals(site.toolRequirements(), action.toolRequirements())) {
                problems.add("矿点 " + site.id() + " 的工具要求与采集行动 " + action.id() + " 不一致");
            }
            Map<String, Integer> expectedOutputs = site.resourceId() == null
                    ? null : Map.of(site.resourceId(), site.yieldPerHarvest());
            if (!Objects.equals(expectedOutputs, action.outputs())) {
                problems.add("矿点 " + site.id() + " 的产出与采集行动 " + action.id() + " 不一致");
            }
        }

        private static void validateQuest(
                List<String> problems,
                Map<String, Integer> orderById,
                Map<String, ResourceDef> resources,
                Map<String, BuildingDef> buildings,
                Map<String, Integer> earliestProductionOrder,
                QuestDef quest
        ) {
            String owner = "任务 " + quest.id();
            requireText(problems, owner, quest.name(), quest.icon(), quest.description());
            requireAge(problems, orderById, owner, quest.requiredAge());
            if (quest.order() < 0) {
                problems.add(owner + " 的 order 不能为负");
            }
            if (quest.requirements() == null || quest.requirements().isEmpty()) {
                problems.add(owner + " 至少需要一项条件");
            } else {
                for (Requirement requirement : quest.requirements()) {
                    validateRequirement(problems, resources, buildings, orderById, earliestProductionOrder,
                            owner, quest.requiredAge(), requirement);
                }
            }
            validateAmounts(problems, resources, owner, "rewards", quest.rewards(), true);
        }

        private static void validateRequirement(
                List<String> problems,
                Map<String, ResourceDef> resources,
                Map<String, BuildingDef> buildings,
                Map<String, Integer> orderById,
                Map<String, Integer> earliestProductionOrder,
                String owner,
                String requiredAge,
                Requirement requirement
        ) {
            if (requirement == null) {
                problems.add(owner + " 包含空条件");
                return;
            }
            Long amount;
            if (requirement instanceof Requirement.HaveResource value) {
                amount = value.amount();
                if (!resources.containsKey(value.resourceId())) {
                    problems.add(owner + " 引用了未知资源：" + value.resourceId());
                }
                ensureProducibleBy(problems, orderById, earliestProductionOrder, owner, requiredAge,
                        value.resourceId(), amount);
            } else if (requirement instanceof Requirement.LifetimeProduced value) {
                amount = value.amount();
                if (!resources.containsKey(value.resourceId())) {
                    problems.add(owner + " 引用了未知资源：" + value.resourceId());
                }
                ensureProducibleBy(problems, orderById, earliestProductionOrder, owner, requiredAge,
                        value.resourceId(), amount);
            } else if (requirement instanceof Requirement.BuildingCount value) {
                amount = value.amount();
                BuildingDef building = buildings.get(value.buildingId());
                if (building == null) {
                    problems.add(owner + " 引用了未知设备：" + value.buildingId());
                } else {
                    Integer milestoneOrder = orderById.get(requiredAge);
                    Integer buildingOrder = orderById.get(building.requiredAge());
                    if (milestoneOrder != null && buildingOrder != null && buildingOrder > milestoneOrder) {
                        problems.add(owner + " 要求的设备 " + building.id()
                                + " 在其所处时代之后才解锁");
                    }
                }
            } else {
                problems.add(owner + " 包含未知条件类型");
                return;
            }
            if (amount == null || amount <= 0) {
                problems.add(owner + " 的条件数量必须大于 0");
            }
        }

        private static void ensureProducibleBy(
                List<String> problems,
                Map<String, Integer> orderById,
                Map<String, Integer> earliestProductionOrder,
                String owner,
                String requiredAge,
                String resourceId,
                Long amount
        ) {
            if (amount == null || amount <= 0) {
                return;
            }
            Integer availableOrder = earliestProductionOrder.get(resourceId);
            Integer milestoneOrder = orderById.get(requiredAge);
            if (availableOrder == null) {
                problems.add(owner + " 要求的资源 " + resourceId + " 没有任何产出途径");
            } else if (milestoneOrder != null && availableOrder > milestoneOrder) {
                problems.add(owner + " 要求的资源 " + resourceId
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
