package com.gearbound.core.engine;

import com.gearbound.core.content.BuildingDef;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.CraftingStationDef;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.MilestoneDef;
import com.gearbound.core.content.QuestDef;
import com.gearbound.core.content.RecipeDef;
import com.gearbound.core.content.Requirement;
import com.gearbound.core.content.ToolDef;
import com.gearbound.core.content.ToolRequirement;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 纯 Java、无时钟依赖的游戏规则引擎。
 *
 * <p>时间只以 elapsedMillis 进入，因此在线逐秒推进、离线一次结算和单元测试都走同一条路径。
 * 引擎不可变且无状态，所有修改都返回新的 GameState。</p>
 */
public final class GameEngine {

    private final ContentCatalog catalog;
    private final Map<String, GatherActionDef> actionsById;
    private final Map<String, RecipeDef> recipesById;
    private final Map<String, CraftingRecipeDef> craftingRecipesById;
    private final Map<String, CraftingStationDef> craftingStationsById;
    private final Map<String, ToolDef> toolsById;

    public GameEngine(ContentCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.actionsById = new LinkedHashMap<>();
        catalog.actions().forEach(action -> actionsById.put(action.id(), action));
        this.recipesById = new LinkedHashMap<>();
        catalog.recipes().forEach(recipe -> recipesById.put(recipe.id(), recipe));
        this.craftingRecipesById = new LinkedHashMap<>();
        catalog.craftingRecipes().forEach(recipe -> craftingRecipesById.put(recipe.id(), recipe));
        this.craftingStationsById = new LinkedHashMap<>();
        catalog.craftingStations().forEach(station -> craftingStationsById.put(station.id(), station));
        this.toolsById = new LinkedHashMap<>();
        catalog.tools().forEach(tool -> toolsById.put(tool.id(), tool));
    }

    public GameState newState() {
        return GameState.initial(catalog.initialAgeId());
    }

    public GameState selectAction(GameState state, String actionId) {
        GatherActionDef action = requireAction(actionId);
        requireUnlocked(action.requiredAge(), state.ageId(), "行动「" + action.name() + "」");
        if (Objects.equals(state.activeActionId(), actionId)) {
            return state;
        }
        return new GameState(state.ageId(), actionId, 0, state.resources(), state.lifetimeProduced(),
                state.machines(), state.claimedMilestones(), state.activeCraftingId(),
                state.craftingProgressMillis(), state.toolDurability(), state.claimedQuests());
    }

    /**
     * 选择一个制作站配方作为当前唯一制作任务。若更换配方，当前周期已扣除的投入不会退回。
     */
    public GameState selectCrafting(GameState state, String recipeId) {
        CraftingRecipeDef recipe = requireCraftingRecipe(recipeId);
        requireUnlocked(recipe.requiredAge(), state.ageId(), "制作配方「" + recipe.name() + "」");
        requireCraftingStationAvailable(state, recipe);
        if (Objects.equals(state.activeCraftingId(), recipeId)) {
            return state;
        }
        return withCrafting(state, recipeId, 0);
    }

    /**
     * 停止当前制作任务。若该周期已经扣除原料或工具耐久，它们不会退回。
     */
    public GameState stopCrafting(GameState state) {
        if (state.activeCraftingId() == null) {
            return state;
        }
        return withCrafting(state, null, 0);
    }

    /**
     * 把已拥有且未满耐久的工具一次修到满耐久，消耗 ToolDef.repairCost 中的资源。
     * 修理不占用制作任务槽，也不改变正在进行的采集/制作周期。
     */
    public GameState repairTool(GameState state, String toolId) {
        ToolDef tool = requireTool(toolId);
        Long durability = state.toolDurability().get(toolId);
        if (durability == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND,
                    "尚未拥有工具：" + toolId);
        }
        if (durability >= tool.maxDurability()) {
            return state;
        }
        List<String> shortages = shortages(state.resources(), tool.repairCost());
        if (!shortages.isEmpty()) {
            throw new GameCommandException(GameCommandException.Code.INSUFFICIENT_RESOURCES,
                    "修理「" + tool.name() + "」的材料不足：" + String.join("、", shortages));
        }
        Map<String, Long> resources = new LinkedHashMap<>(state.resources());
        consume(resources, tool.repairCost());
        Map<String, Long> tools = new LinkedHashMap<>(state.toolDurability());
        tools.put(toolId, (long) tool.maxDurability());
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                resources, state.lifetimeProduced(), state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), tools, state.claimedQuests());
    }

    public GameState build(GameState state, String buildingId) {
        BuildingDef building = requireBuilding(buildingId);
        requireUnlocked(building.requiredAge(), state.ageId(), "设备「" + building.name() + "」");
        if (countBuildings(state, buildingId) >= building.maxCount()) {
            throw new GameCommandException(GameCommandException.Code.LIMIT_REACHED,
                    "「" + building.name() + "」最多只能建造 " + building.maxCount() + " 台");
        }
        List<String> shortages = shortages(state.resources(), building.cost());
        if (!shortages.isEmpty()) {
            throw new GameCommandException(GameCommandException.Code.INSUFFICIENT_RESOURCES,
                    "建造「" + building.name() + "」的材料不足：" + String.join("、", shortages));
        }

        Map<String, Long> resources = new LinkedHashMap<>(state.resources());
        consume(resources, building.cost());
        List<MachineState> machines = new ArrayList<>(state.machines());
        String recipeId = availableRecipes(state, buildingId).stream().findFirst().map(RecipeDef::id).orElse(null);
        machines.add(new MachineState(nextInstanceId(state, buildingId), buildingId, recipeId, true, false, 0));
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                resources, state.lifetimeProduced(), machines, state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    public GameState setMachineRecipe(GameState state, String machineId, String recipeId) {
        MachineState machine = requireMachine(state, machineId);
        RecipeDef recipe = requireRecipe(recipeId);
        if (!recipe.buildingId().equals(machine.buildingId())) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND,
                    "配方「" + recipe.name() + "」不属于该设备");
        }
        requireUnlocked(recipe.requiredAge(), state.ageId(), "配方「" + recipe.name() + "」");
        if (Objects.equals(machine.recipeId(), recipeId)) {
            return state;
        }
        // 换配方会放弃当前周期已经扣除的输入，需在界面上明确提示。
        List<MachineState> machines = replaceMachine(state.machines(), machineId,
                new MachineState(machine.id(), machine.buildingId(), recipeId,
                        machine.enabled(), false, 0));
        return withMachines(state, machines);
    }

    public GameState setMachineEnabled(GameState state, String machineId, boolean enabled) {
        MachineState machine = requireMachine(state, machineId);
        if (machine.enabled() == enabled) {
            return state;
        }
        List<MachineState> machines = replaceMachine(state.machines(), machineId,
                new MachineState(machine.id(), machine.buildingId(), machine.recipeId(),
                        enabled, machine.active(), machine.progressMillis()));
        return withMachines(state, machines);
    }

    public GameState claimMilestone(GameState state, String milestoneId) {
        MilestoneDef milestone = catalog.findMilestone(milestoneId)
                .orElseThrow(() -> new GameCommandException(GameCommandException.Code.NOT_FOUND,
                        "里程碑不存在：" + milestoneId));
        if (state.claimedMilestones().contains(milestoneId)) {
            throw new GameCommandException(GameCommandException.Code.ALREADY_CLAIMED,
                    "里程碑「" + milestone.name() + "」已经领取");
        }
        requireUnlocked(milestone.requiredAge(), state.ageId(), "里程碑「" + milestone.name() + "」");
        List<String> unmet = unmetRequirements(state, milestone);
        if (!unmet.isEmpty()) {
            throw new GameCommandException(GameCommandException.Code.NOT_READY,
                    "里程碑「" + milestone.name() + "」尚未完成：" + String.join("、", unmet));
        }

        Set<String> claimed = new LinkedHashSet<>(state.claimedMilestones());
        claimed.add(milestoneId);
        String nextAge = state.ageId();
        if (milestone.advancesToAge() != null
                && catalog.age(milestone.advancesToAge()).order() > catalog.age(state.ageId()).order()) {
            nextAge = milestone.advancesToAge();
        }
        return new GameState(nextAge, state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), state.machines(), claimed,
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    public boolean isQuestAvailable(GameState state, QuestDef quest) {
        return catalog.isUnlocked(quest.requiredAge(), state.ageId());
    }

    public boolean isQuestComplete(GameState state, QuestDef quest) {
        return quest.requirements().stream().allMatch(requirement -> requirementMet(state, requirement));
    }

    /**
     * 右侧栏“下一步”使用：按 order 返回当前时代可见、尚未领取的第一条主线任务。
     */
    public Optional<QuestDef> nextMainQuest(GameState state) {
        return catalog.quests().stream()
                .filter(QuestDef::main)
                .filter(quest -> isQuestAvailable(state, quest))
                .filter(quest -> !state.claimedQuests().contains(quest.id()))
                .sorted(Comparator.comparingInt(QuestDef::order).thenComparing(QuestDef::id))
                .findFirst();
    }

    public GameState claimQuest(GameState state, String questId) {
        QuestDef quest = catalog.findQuest(questId)
                .orElseThrow(() -> new GameCommandException(GameCommandException.Code.NOT_FOUND,
                        "任务不存在：" + questId));
        if (state.claimedQuests().contains(questId)) {
            throw new GameCommandException(GameCommandException.Code.ALREADY_CLAIMED,
                    "任务「" + quest.name() + "」已经领取");
        }
        requireUnlocked(quest.requiredAge(), state.ageId(), "任务「" + quest.name() + "」");
        List<String> unmet = unmetRequirements(state, quest);
        if (!unmet.isEmpty()) {
            throw new GameCommandException(GameCommandException.Code.NOT_READY,
                    "任务「" + quest.name() + "」尚未完成：" + String.join("、", unmet));
        }

        Set<String> claimed = new LinkedHashSet<>(state.claimedQuests());
        claimed.add(questId);
        Map<String, Long> resources = new LinkedHashMap<>(state.resources());
        Map<String, Long> lifetime = new LinkedHashMap<>(state.lifetimeProduced());
        if (quest.rewards() != null) {
            quest.rewards().forEach((resourceId, amount) -> {
                addCapped(resources, resourceId, amount.longValue());
                addCapped(lifetime, resourceId, amount.longValue());
            });
        }
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                resources, lifetime, state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(), claimed);
    }

    /**
     * 推进模拟时间。相同初始状态下，一次推进 T 毫秒与任意分块累计推进 T 毫秒结果一致。
     * 同一时刻的工具/共享原料优先级为：制作任务 → 当前采集行动的工具 → 自动设备。
     */
    public AdvanceOutcome advance(GameState state, long elapsedMillis) {
        Objects.requireNonNull(state, "state");
        if (elapsedMillis < 0) {
            throw new IllegalArgumentException("elapsedMillis 不能为负");
        }
        if (elapsedMillis == 0) {
            return new AdvanceOutcome(state, Map.of());
        }

        GatherActionDef action = state.activeActionId() == null ? null : actionsById.get(state.activeActionId());
        if (state.activeActionId() != null && action == null) {
            throw new IllegalStateException("状态引用了未知行动：" + state.activeActionId());
        }
        CraftingRecipeDef crafting = state.activeCraftingId() == null
                ? null : craftingRecipesById.get(state.activeCraftingId());
        if (state.activeCraftingId() != null && crafting == null) {
            throw new IllegalStateException("状态引用了未知制作配方：" + state.activeCraftingId());
        }
        long craftingProgress = state.craftingProgressMillis();
        if (crafting != null) {
            if (craftingProgress >= crafting.durationMillis()) {
                throw new IllegalStateException("制作进度不小于当前周期：" + crafting.id());
            }
            CraftingStationDef station = requireCraftingStation(crafting.stationId());
            if (!isCraftingStationAvailable(state, station)) {
                throw new IllegalStateException("当前制作配方所需的制作站不可用：" + station.id());
            }
        }

        Map<String, Long> stock = new LinkedHashMap<>(state.resources());
        Map<String, Long> lifetime = new LinkedHashMap<>(state.lifetimeProduced());
        Map<String, Long> gained = new LinkedHashMap<>();
        Map<String, Long> tools = new LinkedHashMap<>(state.toolDurability());
        List<MachineWork> machines = new ArrayList<>(state.machines().size());
        for (MachineState machine : state.machines()) {
            machines.add(new MachineWork(machine, recipesById));
        }

        long actionProgress = state.actionProgressMillis();
        long remaining = elapsedMillis;

        while (remaining > 0) {
            boolean craftingCycleActive = craftingProgress > 0;
            if (crafting != null && craftingProgress == 0) {
                craftingCycleActive = startCraftingIfPossible(crafting, stock, tools);
            }
            boolean actionCycleActive = actionProgress > 0;
            if (action != null && actionProgress == 0) {
                actionCycleActive = startGatherActionIfPossible(action, tools);
            }
            startEligibleMachines(machines, stock);
            long untilNext = Long.MAX_VALUE;
            if (action != null && actionCycleActive) {
                long left = action.durationMillis() - actionProgress;
                if (left <= 0) {
                    throw new IllegalStateException("行动进度超过当前周期：" + action.id());
                }
                untilNext = Math.min(untilNext, left);
            }
            if (crafting != null && craftingCycleActive) {
                long left = crafting.durationMillis() - craftingProgress;
                if (left <= 0) {
                    throw new IllegalStateException("制作进度超过当前周期：" + crafting.id());
                }
                untilNext = Math.min(untilNext, left);
            }
            for (MachineWork machine : machines) {
                if (machine.enabled && machine.active) {
                    long left = machine.duration - machine.progress;
                    if (left <= 0) {
                        throw new IllegalStateException("设备进度超过当前周期：" + machine.id);
                    }
                    untilNext = Math.min(untilNext, left);
                }
            }
            if (untilNext == Long.MAX_VALUE) {
                break;
            }

            long delta = Math.min(untilNext, remaining);
            if (action != null && actionCycleActive) {
                actionProgress += delta;
            }
            if (crafting != null && craftingCycleActive) {
                craftingProgress += delta;
            }
            for (MachineWork machine : machines) {
                if (machine.enabled && machine.active) {
                    machine.progress += delta;
                }
            }
            remaining -= delta;

            if (delta < untilNext) {
                break;
            }
            if (action != null && actionCycleActive && actionProgress == action.durationMillis()) {
                produce(action.outputs(), stock, lifetime, gained);
                actionProgress = 0;
            }
            if (crafting != null && craftingProgress == crafting.durationMillis()) {
                produce(crafting.outputs(), stock, lifetime, gained);
                grantToolOutputs(crafting, tools, gained);
                craftingProgress = 0;
            }
            for (MachineWork machine : machines) {
                if (machine.enabled && machine.active && machine.progress == machine.duration) {
                    produce(machine.recipe.outputs(), stock, lifetime, gained);
                    machine.active = false;
                    machine.progress = 0;
                }
            }
        }

        List<MachineState> machineStates = machines.stream().map(MachineWork::toState).toList();
        GameState nextState = new GameState(state.ageId(), state.activeActionId(), actionProgress,
                stock, lifetime, machineStates, state.claimedMilestones(),
                state.activeCraftingId(), craftingProgress, tools, state.claimedQuests());
        return new AdvanceOutcome(nextState, gained);
    }

    public long countBuildings(GameState state, String buildingId) {
        return state.machines().stream().filter(machine -> machine.buildingId().equals(buildingId)).count();
    }

    public List<RecipeDef> availableRecipes(GameState state, String buildingId) {
        return catalog.recipesForBuilding(buildingId).stream()
                .filter(recipe -> catalog.isUnlocked(recipe.requiredAge(), state.ageId()))
                .toList();
    }

    public List<CraftingRecipeDef> availableCraftingRecipes(GameState state, String stationId) {
        return catalog.craftingRecipesForStation(stationId).stream()
                .filter(recipe -> catalog.isUnlocked(recipe.requiredAge(), state.ageId()))
                .toList();
    }

    public boolean isMilestoneComplete(GameState state, MilestoneDef milestone) {
        return unmetRequirements(state, milestone).isEmpty();
    }

    public long currentRequirementValue(GameState state, Requirement requirement) {
        if (requirement instanceof Requirement.HaveResource value) {
            return state.resources().getOrDefault(value.resourceId(), 0L);
        }
        if (requirement instanceof Requirement.LifetimeProduced value) {
            return state.lifetimeProduced().getOrDefault(value.resourceId(), 0L);
        }
        if (requirement instanceof Requirement.BuildingCount value) {
            return countBuildings(state, value.buildingId());
        }
        throw new IllegalArgumentException("未知条件类型：" + requirement);
    }

    private boolean requirementMet(GameState state, Requirement requirement) {
        long target = switch (requirement) {
            case Requirement.HaveResource value -> value.amount();
            case Requirement.LifetimeProduced value -> value.amount();
            case Requirement.BuildingCount value -> value.amount();
        };
        return currentRequirementValue(state, requirement) >= target;
    }

    private List<String> unmetRequirements(GameState state, MilestoneDef milestone) {
        List<String> unmet = new ArrayList<>();
        for (Requirement requirement : milestone.requirements()) {
            if (!requirementMet(state, requirement)) {
                unmet.add(describeRequirement(state, requirement));
            }
        }
        return unmet;
    }

    private List<String> unmetRequirements(GameState state, QuestDef quest) {
        List<String> unmet = new ArrayList<>();
        for (Requirement requirement : quest.requirements()) {
            if (!requirementMet(state, requirement)) {
                unmet.add(describeRequirement(state, requirement));
            }
        }
        return unmet;
    }

    private String describeRequirement(GameState state, Requirement requirement) {
        long current = currentRequirementValue(state, requirement);
        if (requirement instanceof Requirement.HaveResource value) {
            return "持有" + resourceName(value.resourceId()) + " " + value.amount()
                    + "（当前 " + current + "）";
        }
        if (requirement instanceof Requirement.LifetimeProduced value) {
            return "累计产出" + resourceName(value.resourceId()) + " " + value.amount()
                    + "（当前 " + current + "）";
        }
        if (requirement instanceof Requirement.BuildingCount value) {
            String name = catalog.findBuilding(value.buildingId()).map(BuildingDef::name).orElse(value.buildingId());
            return "建成" + name + " " + value.amount() + "（当前 " + current + "）";
        }
        return requirement.toString();
    }

    private void startEligibleMachines(List<MachineWork> machines, Map<String, Long> stock) {
        // 按实例建成顺序贪心分配短缺原料，保证同一存档每次模拟结果相同。
        for (MachineWork machine : machines) {
            if (machine.enabled && !machine.active && machine.recipe != null
                    && canAfford(stock, machine.recipe.inputs())
                    && canAfford(stock, machine.recipe.reusableInputs())) {
                consume(stock, machine.recipe.inputs());
                machine.active = true;
                machine.progress = 0;
            }
        }
    }

    private boolean startGatherActionIfPossible(GatherActionDef action, Map<String, Long> tools) {
        List<ToolRequirement> requirements = action.toolRequirements();
        if (requirements == null || requirements.isEmpty()) {
            return true;
        }
        List<String> selectedTools = chooseToolIds(tools, requirements);
        if (selectedTools == null) {
            return false;
        }
        for (String toolId : selectedTools) {
            tools.put(toolId, tools.get(toolId) - 1L);
        }
        return true;
    }

    private boolean startCraftingIfPossible(
            CraftingRecipeDef recipe,
            Map<String, Long> stock,
            Map<String, Long> tools
    ) {
        if (!canAfford(stock, recipe.inputs())) {
            return false;
        }
        List<String> selectedTools = chooseToolIds(tools, recipe.toolRequirements());
        if (selectedTools == null) {
            return false;
        }
        consume(stock, recipe.inputs());
        for (String toolId : selectedTools) {
            tools.put(toolId, tools.get(toolId) - 1L);
        }
        return true;
    }

    /**
     * 每个工具要求独立选择一把可用工具：先最低足够等级，再最低当前耐久，最后按 ID 字典序。
     * 返回 null 表示至少有一条工具要求无法满足。
     */
    private List<String> chooseToolIds(Map<String, Long> tools, List<ToolRequirement> requirements) {
        List<String> chosen = new ArrayList<>(requirements.size());
        for (ToolRequirement requirement : requirements) {
            ToolDef best = null;
            long bestDurability = Long.MAX_VALUE;
            for (ToolDef tool : toolsById.values()) {
                if (!tool.family().equals(requirement.family()) || tool.tier() < requirement.minTier()) {
                    continue;
                }
                Long durability = tools.get(tool.id());
                if (durability == null || durability <= 0) {
                    continue;
                }
                boolean betterTier = best == null || tool.tier() < best.tier();
                boolean sameTier = best != null && tool.tier() == best.tier();
                if (betterTier || (sameTier && (durability < bestDurability
                        || (durability == bestDurability && tool.id().compareTo(best.id()) < 0)))) {
                    best = tool;
                    bestDurability = durability;
                }
            }
            if (best == null) {
                return null;
            }
            chosen.add(best.id());
        }
        return chosen;
    }

    private static void produce(
            Map<String, Integer> outputs,
            Map<String, Long> stock,
            Map<String, Long> lifetime,
            Map<String, Long> gained
    ) {
        outputs.forEach((resourceId, amount) -> {
            addCapped(stock, resourceId, amount.longValue());
            addCapped(lifetime, resourceId, amount.longValue());
            addCapped(gained, resourceId, amount.longValue());
        });
    }

    private void grantToolOutputs(
            CraftingRecipeDef crafting,
            Map<String, Long> tools,
            Map<String, Long> gained
    ) {
        for (String toolId : crafting.toolOutputs()) {
            ToolDef tool = toolsById.get(toolId);
            if (tool == null) {
                throw new IllegalStateException("制作配方产出了未知工具：" + toolId);
            }
            long maximum = tool.maxDurability();
            if (tools.getOrDefault(toolId, 0L) < maximum) {
                tools.put(toolId, maximum);
                addCapped(gained, toolId, 1L);
            }
        }
    }

    private static void addCapped(Map<String, Long> target, String resourceId, long amount) {
        long current = target.getOrDefault(resourceId, 0L);
        target.put(resourceId, Math.min(GameState.MAX_STOCK, current + amount));
    }

    private static boolean canAfford(Map<String, Long> stock, Map<String, Integer> cost) {
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            if (stock.getOrDefault(entry.getKey(), 0L) < entry.getValue().longValue()) {
                return false;
            }
        }
        return true;
    }

    private static void consume(Map<String, Long> stock, Map<String, Integer> cost) {
        cost.forEach((resourceId, amount) -> {
            long left = stock.getOrDefault(resourceId, 0L) - amount.longValue();
            if (left == 0) {
                stock.remove(resourceId);
            } else {
                stock.put(resourceId, left);
            }
        });
    }

    private List<String> shortages(Map<String, Long> stock, Map<String, Integer> cost) {
        List<String> result = new ArrayList<>();
        cost.forEach((resourceId, amount) -> {
            long missing = amount.longValue() - stock.getOrDefault(resourceId, 0L);
            if (missing > 0) {
                result.add(resourceName(resourceId) + "还差 " + missing);
            }
        });
        return result;
    }

    private String resourceName(String resourceId) {
        return catalog.findResource(resourceId).map(resource -> resource.name()).orElse(resourceId);
    }

    private void requireUnlocked(String requiredAge, String currentAge, String subject) {
        if (!catalog.isUnlocked(requiredAge, currentAge)) {
            throw new GameCommandException(GameCommandException.Code.LOCKED,
                    subject + "需要在「" + catalog.age(requiredAge).name() + "」解锁");
        }
    }

    private GatherActionDef requireAction(String actionId) {
        GatherActionDef action = actionId == null ? null : actionsById.get(actionId);
        if (action == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND, "行动不存在：" + actionId);
        }
        return action;
    }

    private BuildingDef requireBuilding(String buildingId) {
        return catalog.findBuilding(buildingId)
                .orElseThrow(() -> new GameCommandException(GameCommandException.Code.NOT_FOUND,
                        "设备不存在：" + buildingId));
    }

    private RecipeDef requireRecipe(String recipeId) {
        RecipeDef recipe = recipeId == null ? null : recipesById.get(recipeId);
        if (recipe == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND, "配方不存在：" + recipeId);
        }
        return recipe;
    }

    private CraftingRecipeDef requireCraftingRecipe(String recipeId) {
        CraftingRecipeDef recipe = recipeId == null ? null : craftingRecipesById.get(recipeId);
        if (recipe == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND,
                    "制作配方不存在：" + recipeId);
        }
        return recipe;
    }

    private ToolDef requireTool(String toolId) {
        ToolDef tool = toolId == null ? null : toolsById.get(toolId);
        if (tool == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND,
                    "工具不存在：" + toolId);
        }
        return tool;
    }

    private CraftingStationDef requireCraftingStation(String stationId) {
        CraftingStationDef station = stationId == null ? null : craftingStationsById.get(stationId);
        if (station == null) {
            throw new GameCommandException(GameCommandException.Code.NOT_FOUND,
                    "制作站不存在：" + stationId);
        }
        return station;
    }

    private void requireCraftingStationAvailable(GameState state, CraftingRecipeDef recipe) {
        CraftingStationDef station = requireCraftingStation(recipe.stationId());
        if (!catalog.isUnlocked(station.requiredAge(), state.ageId())) {
            throw new GameCommandException(GameCommandException.Code.LOCKED,
                    "制作站「" + station.name() + "」需要在「" + catalog.age(station.requiredAge()).name() + "」解锁");
        }
        String requiredBuildingId = station.requiredBuildingId();
        if (requiredBuildingId != null && countBuildings(state, requiredBuildingId) == 0) {
            String buildingName = catalog.findBuilding(requiredBuildingId)
                    .map(BuildingDef::name).orElse(requiredBuildingId);
            throw new GameCommandException(GameCommandException.Code.LOCKED,
                    "制作配方「" + recipe.name() + "」需要先建成「" + buildingName + "」");
        }
    }

    private boolean isCraftingStationAvailable(GameState state, CraftingStationDef station) {
        if (!catalog.isUnlocked(station.requiredAge(), state.ageId())) {
            return false;
        }
        String requiredBuildingId = station.requiredBuildingId();
        return requiredBuildingId == null || countBuildings(state, requiredBuildingId) > 0;
    }

    private MachineState requireMachine(GameState state, String machineId) {
        return state.machines().stream().filter(machine -> machine.id().equals(machineId)).findFirst()
                .orElseThrow(() -> new GameCommandException(GameCommandException.Code.NOT_FOUND,
                        "设备实例不存在：" + machineId));
    }

    private static List<MachineState> replaceMachine(List<MachineState> machines, String machineId,
                                                     MachineState replacement) {
        List<MachineState> result = new ArrayList<>(machines.size());
        for (MachineState machine : machines) {
            result.add(machine.id().equals(machineId) ? replacement : machine);
        }
        return result;
    }

    private static GameState withMachines(GameState state, List<MachineState> machines) {
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), machines, state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    private static GameState withCrafting(GameState state, String recipeId, long progressMillis) {
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), state.machines(), state.claimedMilestones(),
                recipeId, progressMillis, state.toolDurability(), state.claimedQuests());
    }

    private static String nextInstanceId(GameState state, String buildingId) {
        String prefix = buildingId + "#";
        int highest = 0;
        for (MachineState machine : state.machines()) {
            if (machine.id().startsWith(prefix)) {
                try {
                    highest = Math.max(highest, Integer.parseInt(machine.id().substring(prefix.length())));
                } catch (NumberFormatException ignored) {
                    // 非本引擎生成的实例 id 不参与编号计算。
                }
            }
        }
        return prefix + (highest + 1);
    }

    private static final class MachineWork {
        private final String id;
        private final String buildingId;
        private final String recipeId;
        private final boolean enabled;
        private final RecipeDef recipe;
        private final long duration;
        private boolean active;
        private long progress;

        private MachineWork(MachineState state, Map<String, RecipeDef> recipesById) {
            this.id = state.id();
            this.buildingId = state.buildingId();
            this.recipeId = state.recipeId();
            this.enabled = state.enabled();
            this.recipe = recipeId == null ? null : recipesById.get(recipeId);
            if (recipeId != null && recipe == null) {
                throw new IllegalStateException("状态引用了未知配方：" + recipeId);
            }
            if (state.active() && recipe == null) {
                throw new IllegalStateException("设备 " + id + " 正在运行，但没有配方");
            }
            this.duration = recipe == null ? 0 : recipe.durationMillis();
            this.active = state.active();
            this.progress = state.progressMillis();
        }

        private MachineState toState() {
            return new MachineState(id, buildingId, recipeId, enabled, active, progress);
        }
    }
}
