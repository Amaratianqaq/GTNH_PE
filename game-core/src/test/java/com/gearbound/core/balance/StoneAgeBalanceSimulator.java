package com.gearbound.core.balance;

import com.gearbound.core.content.BuildingDef;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.QuestDef;
import com.gearbound.core.content.RecipeDef;
import com.gearbound.core.content.ToolDef;
import com.gearbound.core.content.ToolRequirement;
import com.gearbound.core.engine.AdvanceOutcome;
import com.gearbound.core.engine.GameEngine;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * S1.12 的无界面“积极玩家”基准策略。
 *
 * <p>所有状态变化都通过同一个 GameEngine：采集用 selectAction，手工制作用 selectCrafting，
 * 设备用 build/setMachineRecipe/setMachineEnabled/advance，奖励用 claimQuest/claimMilestone。
 * 助手只负责决定“现在做什么”，不直接改库存、不伪造时间。这样报告里的时间线可由规则回归。</p>
 *
 * <p>策略是顺序脚本：先完成当前批次所需原料，再推进一个周期；设备批次推进时逐周期调用
 * advance。任务奖励按目录顺序在可达时领取（主线优先）。</p>
 */
public final class StoneAgeBalanceSimulator {

    /** 首轮调参的统一时长倍数，对应 gearbound.duration-scale-percent 的默认值。 */
    public static final int TUNED_DURATION_SCALE_PERCENT = 550;

    private final ContentCatalog catalog;
    private final GameEngine engine;
    private final Map<String, Long> events = new LinkedHashMap<>();
    private final Map<String, Long> machineBusy = new TreeMap<>();
    private final List<String> trace = new ArrayList<>();
    private GameState state = null;
    private long now = 0;
    private long manualBusyMillis = 0;
    private long craftingBusyMillis = 0;
    private long longestAdvanceMillis = 0;
    private long idleWaitMillis = 0;
    private long minOpenGoals = Long.MAX_VALUE;
    private long idlePausePerPhaseMillis = 0;

    public StoneAgeBalanceSimulator(ContentCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog);
        this.engine = new GameEngine(catalog);
    }

    public static void main(String[] args) {
        StoneAgeBalanceSimulator simulator = new StoneAgeBalanceSimulator(
                ContentCatalog.steamAge(TUNED_DURATION_SCALE_PERCENT));
        Result result = simulator.runActiveToBronze();
        System.out.println(result.toText());
    }

    public record Result(
            String strategy,
            long elapsedMillis,
            Map<String, Long> events,
            Map<String, Long> machineBusyMillis,
            long manualBusyMillis,
            long craftingBusyMillis,
            long longestAdvanceMillis,
            long idleWaitMillis,
            long minOpenGoals,
            long resourceCount,
            long questsClaimed,
            String ageId
    ) {
        public double minutes() {
            return elapsedMillis / 60_000.0;
        }

        public String toText() {
            StringBuilder text = new StringBuilder();
            text.append("strategy=").append(strategy).append('\n');
            text.append(String.format(java.util.Locale.ROOT, "elapsed=%.2f min (%d ms)%n", minutes(), elapsedMillis));
            text.append("age=").append(ageId).append(" resources=").append(resourceCount)
                    .append(" claimedQuests=").append(questsClaimed).append('\n');
            text.append("events:\n");
            events.forEach((id, at) -> text.append(String.format(java.util.Locale.ROOT,
                    "  %-22s %7.2f min (%d ms)%n", id, at / 60_000.0, at)));
            text.append("machineBusyMillis=").append(machineBusyMillis).append('\n');
            text.append("manualBusyMillis=").append(manualBusyMillis)
                    .append(" craftingBusyMillis=").append(craftingBusyMillis).append('\n');
            text.append("longestAdvanceMillis=").append(longestAdvanceMillis)
                    .append(" idleWaitMillis=").append(idleWaitMillis)
                    .append(" minOpenGoals=").append(minOpenGoals).append('\n');
            return text.toString();
        }
    }

    private interface EventCheck {
        boolean test();
    }

    private void startNewRun() {
        state = engine.newState();
        now = 0;
        manualBusyMillis = 0;
        craftingBusyMillis = 0;
        longestAdvanceMillis = 0;
        idleWaitMillis = 0;
        minOpenGoals = Long.MAX_VALUE;
        events.clear();
        machineBusy.clear();
        trace.clear();
        recordEvents();
        settle();
    }

    private void registerEvents() {
        // 事件只在首次满足时记录；时间来自真实的 advance 累计值。
    }

    private void recordEvents() {
        recordIf("workbench", () -> engine.countBuildings(state, "workbench") > 0);
        recordIf("wood_axe", () -> state.toolDurability().containsKey("wood_axe"));
        recordIf("flint_axe", () -> state.toolDurability().containsKey("flint_axe"));
        recordIf("flint_pickaxe", () -> state.toolDurability().containsKey("flint_pickaxe"));
        recordIf("furnace", () -> engine.countBuildings(state, "furnace") > 0);
        recordIf("mortar", () -> engine.countBuildings(state, "mortar") > 0);
        recordIf("coke_oven", () -> engine.countBuildings(state, "coke_oven") > 0);
        recordIf("torch", () -> state.lifetimeProduced().getOrDefault("torch", 0L) >= 2);
        recordIf("detector", () -> state.toolDurability().containsKey("mineral_detector"));
        recordIf("smeltery", () -> engine.countBuildings(state, "smeltery") > 0);
        recordIf("bronze_ingot", () -> state.lifetimeProduced().getOrDefault("bronze_ingot", 0L) >= 4);
        recordIf("bronze_age", () -> catalog.age(state.ageId()).order() >= catalog.age("bronze").order());
        recordIf("legacy_smelter", () -> engine.countBuildings(state, "smelter") > 0);
        recordIf("iron_ingot", () -> state.lifetimeProduced().getOrDefault("iron_ingot", 0L) >= 1);
        recordIf("iron_hammer", () -> state.toolDurability().containsKey("iron_hammer"));
        recordIf("iron_file", () -> state.toolDurability().containsKey("iron_file"));
        recordIf("iron_saw", () -> state.toolDurability().containsKey("iron_saw"));
        recordIf("iron_screwdriver", () -> state.toolDurability().containsKey("iron_screwdriver"));
        recordIf("iron_wrench", () -> state.toolDurability().containsKey("iron_wrench"));
        recordIf("iron_shears", () -> state.toolDurability().containsKey("iron_shears"));
        recordIf("iron_toolkit", () -> List.of("iron_hammer", "iron_file", "iron_saw",
                "iron_screwdriver", "iron_wrench", "iron_shears").stream().allMatch(state.toolDurability()::containsKey));
    }

    private void recordIf(String id, EventCheck check) {
        if (!events.containsKey(id) && check.test()) {
            events.put(id, now);
        }
    }

    private boolean toolAvailable(ToolRequirement requirement) {
        for (ToolDef tool : catalog.tools()) {
            if (tool.family().equals(requirement.family()) && tool.tier() >= requirement.minTier()
                    && state.toolDurability().getOrDefault(tool.id(), 0L) > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean toolsAvailable(List<ToolRequirement> requirements) {
        return requirements == null || requirements.stream().allMatch(this::toolAvailable);
    }

    private boolean canAfford(Map<String, Integer> amounts) {
        if (amounts == null) {
            return true;
        }
        return amounts.entrySet().stream()
                .allMatch(entry -> state.resources().getOrDefault(entry.getKey(), 0L) >= entry.getValue());
    }

    private GatherActionDef bestActionFor(String resourceId) {
        GatherActionDef best = null;
        double bestRate = -1;
        for (GatherActionDef action : catalog.actions()) {
            if (!catalog.isUnlocked(action.requiredAge(), state.ageId())) {
                continue;
            }
            if (!action.outputs().containsKey(resourceId)) {
                continue;
            }
            if (!toolsAvailable(action.toolRequirements())) {
                continue;
            }
            double rate = action.outputs().get(resourceId) * 1000.0 / action.durationMillis();
            if (rate > bestRate) {
                best = action;
                bestRate = rate;
            }
        }
        if (best == null) {
            throw new IllegalStateException("没有可用采集行动产出 " + resourceId + "（时代=" + state.ageId() + "）");
        }
        return best;
    }

    /** 采集或让它自动生产，直到库存达到 target；只走正常采集行动。 */
    private void ensureStock(String resourceId, long target) {
        int guard = 0;
        while (state.resources().getOrDefault(resourceId, 0L) < target) {
            if (++guard > 2000) {
                throw new IllegalStateException("ensureStock 没有进展：" + resourceId + " → " + target);
            }
            GatherActionDef action = bestActionFor(resourceId);
            if (!Objects.equals(state.activeActionId(), action.id())) {
                state = engine.selectAction(state, action.id());
                settle();
            }
            trace.add(now + "ms action " + action.id() + " -> " + resourceId + " target " + target
                    + " stock=" + state.resources().get(resourceId));
            AdvanceOutcome outcome = advance(action.durationMillis());
            manualBusyMillis += action.durationMillis();
            if (outcome.gains().getOrDefault(resourceId, 0L) <= 0) {
                throw new IllegalStateException("采集行动没有产出 " + resourceId + "：" + action.id()
                        + " at " + now + "ms, gains=" + outcome.gains());
            }
        }
    }

    private CraftingRecipeDef requireCraftingRecipe(String id) {
        return catalog.findCraftingRecipe(id)
                .orElseThrow(() -> new IllegalArgumentException("未知制作配方：" + id));
    }

    /** 运行一个手工制作配方 count 次；必须已有原料、制作站与工具。 */
    private void craft(String recipeId, int count) {
        CraftingRecipeDef recipe = requireCraftingRecipe(recipeId);
        for (int i = 0; i < count; i++) {
            trace.add(now + "ms craft " + recipeId + " #" + (i + 1) + " stock=" + state.resources()
                    + " claimed=" + state.claimedQuests());
            if (!canAfford(recipe.inputs())) {
                throw new IllegalStateException("制作 " + recipeId + " 原料不足：" + state.resources());
            }
            if (!toolsAvailable(recipe.toolRequirements())) {
                throw new IllegalStateException("制作 " + recipeId + " 缺少工具：" + recipe.toolRequirements());
            }
            state = engine.selectCrafting(state, recipeId);
            settle();
            AdvanceOutcome outcome = advance(recipe.durationMillis());
            craftingBusyMillis += recipe.durationMillis();
            if (outcome.gains().isEmpty()) {
                throw new IllegalStateException("制作 " + recipeId + " 没有产出，于 " + now + "ms");
            }
        }
        // 批次结束即停掉当前手工任务，避免下一次采集期间继续自动消耗下一批原料。
        state = engine.stopCrafting(state);
        settle();
    }

    private BuildingDef requireBuilding(String id) {
        return catalog.findBuilding(id).orElseThrow(() -> new IllegalArgumentException("未知设备：" + id));
    }

    private void build(String buildingId) {
        BuildingDef building = requireBuilding(buildingId);
        trace.add(now + "ms build " + buildingId + " stock=" + state.resources()
                + " claimed=" + state.claimedQuests());
        if (!canAfford(building.cost())) {
            throw new IllegalStateException("建造 " + buildingId + " 材料不足：" + state.resources());
        }
        state = engine.build(state, buildingId);
        trace.add(now + "ms after build machines=" + state.machines());
        // 新建设备会默认启用首个配方；先暂停，等策略明确选择配方后再运行。
        for (MachineState machine : state.machines()) {
            if (machine.enabled() && machine.recipeId() != null) {
                state = engine.setMachineEnabled(state, machine.id(), false);
            }
        }
        settle();
    }

    private RecipeDef requireMachineRecipe(String recipeId) {
        return catalog.findRecipe(recipeId).orElseThrow(() -> new IllegalArgumentException("未知设备配方：" + recipeId));
    }

    /** 只让一台设备运行指定配方的 count 个完整周期；批次结束后暂停，避免意外消耗后续原料。 */
    private void runMachine(String machineId, String recipeId, int count) {
        MachineState machine = state.machines().stream().filter(item -> item.id().equals(machineId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("设备实例不存在：" + machineId));
        RecipeDef recipe = requireMachineRecipe(recipeId);
        trace.add(now + "ms machine " + machineId + " " + recipeId + " x" + count + " stock=" + state.resources());
        if (machine.enabled()) {
            state = engine.setMachineEnabled(state, machineId, false);
        }
        if (!Objects.equals(machine.recipeId(), recipeId)) {
            state = engine.setMachineRecipe(state, machineId, recipeId);
        }
        state = engine.setMachineEnabled(state, machineId, true);
        settle();
        for (int i = 0; i < count; i++) {
            if (!canAfford(recipe.inputs()) || !canAfford(recipe.reusableInputs())) {
                throw new IllegalStateException("设备 " + machineId + " 运行 " + recipeId + " 原料不足："
                        + state.resources());
            }
            AdvanceOutcome outcome = advance(recipe.durationMillis());
            machineBusy.merge(machine.buildingId(), recipe.durationMillis(), Long::sum);
            if (outcome.gains().isEmpty()) {
                throw new IllegalStateException("设备 " + machineId + " 的 " + recipeId + " 没有产出，于 " + now + "ms");
            }
        }
        state = engine.setMachineEnabled(state, machineId, false);
        settle();
    }

    private void claimMilestone(String id) {
        state = engine.claimMilestone(state, id);
        settle();
    }

    private AdvanceOutcome advance(long millis) {
        longestAdvanceMillis = Math.max(longestAdvanceMillis, millis);
        AdvanceOutcome outcome = engine.advance(state, millis);
        state = outcome.state();
        now += millis;
        settle();
        return outcome;
    }

    /** 放置玩家在阶段之间离开一段时间；当前采集行动会按正常离线规则自动产出。 */
    private void idleBreak() {
        if (idlePausePerPhaseMillis <= 0) {
            return;
        }
        AdvanceOutcome outcome = engine.advance(state, idlePausePerPhaseMillis);
        state = outcome.state();
        now += idlePausePerPhaseMillis;
        idleWaitMillis += idlePausePerPhaseMillis;
        settle();
    }

    /** 自动领取当前可达的所有任务（主线优先）；任务没有时间成本，奖励是正常规则的一部分。 */
    private void settle() {
        boolean changed = true;
        while (changed) {
            changed = false;
            List<QuestDef> quests = new ArrayList<>(catalog.quests());
            quests.sort(Comparator.comparing((QuestDef quest) -> !quest.main()).thenComparingInt(QuestDef::order));
            for (QuestDef quest : quests) {
                if (engine.isQuestAvailable(state, quest) && !state.claimedQuests().contains(quest.id())
                        && engine.isQuestComplete(state, quest)) {
                    state = engine.claimQuest(state, quest.id());
                    changed = true;
                }
            }
        }
        long openQuests = catalog.quests().stream()
                .filter(quest -> catalog.isUnlocked(quest.requiredAge(), state.ageId()))
                .filter(quest -> !state.claimedQuests().contains(quest.id()))
                .count();
        long openMilestones = catalog.milestones().stream()
                .filter(milestone -> catalog.isUnlocked(milestone.requiredAge(), state.ageId()))
                .filter(milestone -> !state.claimedMilestones().contains(milestone.id()))
                .count();
        minOpenGoals = Math.min(minOpenGoals, openQuests + openMilestones);
        recordEvents();
    }

    public Result runActiveToBronze() {
        return runRoute(0);
    }

    /** 放置玩家：每个阶段之间离开 10 分钟，回来只做下一批关键决策。 */
    public Result runIdleToToolkit() {
        return runRoute(10 * 60_000L);
    }

    private Result runRoute(long idlePauseMillis) {
        startNewRun();
        idlePausePerPhaseMillis = idlePauseMillis;
        // 阶段 1：起手与工作台
        ensureStock("wood", 3);
        craft("split_planks", 2);
        craft("whittle_sticks", 2);
        build("workbench");

        // 阶段 2：木斧 → 燧石斧/镐
        idleBreak();
        craft("split_planks", 1);
        craft("wood_axe", 1);
        ensureStock("wood", 1);
        craft("axe_split_planks", 1);
        craft("whittle_sticks", 1);
        ensureStock("gravel", 6);
        craft("knap_flint", 2);
        craft("flint_axe", 1);
        craft("axe_split_planks", 1);
        craft("whittle_sticks", 1);
        ensureStock("gravel", 6);
        craft("knap_flint", 2);
        craft("flint_pickaxe", 1);

        // 阶段 3：熔炉与研钵
        idleBreak();
        ensureStock("stone", 8);
        ensureStock("clay", 3);
        build("furnace");
        ensureStock("stone", 2);
        ensureStock("gravel", 3);
        craft("knap_flint", 1);
        build("mortar");

        // 阶段 4：只先烧焦炉自用的 8 块焦炉砖 → 焦炉（冶炼炉的砖等到阶段 7 再烧）
        idleBreak();
        ensureStock("clay", 16);
        ensureStock("sand", 8);
        ensureStock("gravel", 8);
        ensureStock("wood", 8);
        runMachine("furnace#1", "furnace_fire_brick", 8);
        ensureStock("stone", 8);
        build("coke_oven");

        // 阶段 5：木炭/杂酚油与火把
        idleBreak();
        ensureStock("wood", 4);
        runMachine("coke_oven#1", "coke_wood", 1);
        ensureStock("fiber", 1);
        craft("whittle_sticks", 1);
        craft("torch", 1);

        // 阶段 6：矿物探测器与首次勘探
        idleBreak();
        ensureStock("gravel", 3);
        craft("knap_flint", 1);
        ensureStock("copper_ore", 2);
        ensureStock("wood", 1);
        runMachine("furnace#1", "furnace_copper", 1);
        craft("mineral_detector", 1);

        // 阶段 7：补 4 块焦炉砖与 8 块砖、铜锭、冶炼炉与浇铸
        idleBreak();
        ensureStock("clay", 8);
        ensureStock("sand", 4);
        ensureStock("gravel", 4);
        ensureStock("wood", 4);
        runMachine("furnace#1", "furnace_fire_brick", 4);
        ensureStock("clay", 8);
        ensureStock("sand", 4);
        ensureStock("wood", 4);
        runMachine("furnace#1", "furnace_brick", 4);
        ensureStock("copper_ore", 4);
        ensureStock("wood", 2);
        runMachine("furnace#1", "furnace_copper", 2);
        build("smeltery");
        ensureStock("copper_ore", 3);
        ensureStock("tin_ore", 1);
        ensureStock("lava", 5);
        ensureStock("clay", 2);
        craft("form_clay_mold", 1);
        runMachine("smeltery#1", "melt_copper_ore", 3);
        runMachine("smeltery#1", "melt_tin_ore", 1);
        runMachine("smeltery#1", "alloy_bronze", 1);
        runMachine("smeltery#1", "cast_bronze_clay", 1);
        claimMilestone("bronze_age");

        // 阶段 8：青铜时代铁制工具组（铁锭来自旧线粗炼炉，工具在工作台制作）
        idleBreak();
        ensureStock("wood", 4);
        runMachine("coke_oven#1", "coke_wood", 1);
        ensureStock("stone", 24);
        ensureStock("wood", 12);
        build("smelter");
        ensureStock("iron_ore", 20);
        while (state.resources().getOrDefault("charcoal", 0L) < 10) {
            ensureStock("wood", 4);
            runMachine("coke_oven#1", "coke_wood", 1);
        }
        ensureStock("wood", 1);
        craft("axe_split_planks", 1);
        craft("whittle_sticks", 4);
        runMachine("smelter#1", "smelt_iron", 10);
        craft("iron_hammer", 1);
        craft("iron_file", 1);
        craft("iron_saw", 1);
        craft("iron_screwdriver", 1);
        craft("iron_wrench", 1);
        craft("iron_shears", 1);
        return snapshot(idlePauseMillis == 0 ? "active-to-bronze-and-iron-toolkit"
                : "idle-to-bronze-and-iron-toolkit");
    }

    /**
     * 偏科玩家：完全不制作任何工具（木/燧石/探测器都不做），也不走焦炉/火把/研钵等
     * 支线，只用徒手采集 + 熔炉 + 冶炼炉冲青铜收束。用于证明漏掉工具/支线不会进入死局。
     */
    public Result runSpecialistNoToolsToBronze() {
        startNewRun();
        idlePausePerPhaseMillis = 0;
        // 只做最基础的起手与工作台（不制作木/燧石工具）。
        ensureStock("wood", 3);
        craft("split_planks", 2);
        craft("whittle_sticks", 2);
        build("workbench");

        // 熔炉 → 砖 8 + 焦炉砖 4 + 铜锭 2 → 冶炼炉（全程徒手采集）。
        ensureStock("stone", 8);
        ensureStock("clay", 3);
        build("furnace");
        ensureStock("clay", 8);
        ensureStock("sand", 4);
        ensureStock("wood", 4);
        runMachine("furnace#1", "furnace_brick", 4);
        ensureStock("clay", 8);
        ensureStock("sand", 4);
        ensureStock("gravel", 4);
        ensureStock("wood", 4);
        runMachine("furnace#1", "furnace_fire_brick", 4);
        ensureStock("copper_ore", 4);
        ensureStock("wood", 2);
        runMachine("furnace#1", "furnace_copper", 2);
        build("smeltery");
        ensureStock("copper_ore", 3);
        ensureStock("tin_ore", 1);
        ensureStock("lava", 5);
        ensureStock("clay", 2);
        craft("form_clay_mold", 1);
        runMachine("smeltery#1", "melt_copper_ore", 3);
        runMachine("smeltery#1", "melt_tin_ore", 1);
        runMachine("smeltery#1", "alloy_bronze", 1);
        runMachine("smeltery#1", "cast_bronze_clay", 1);
        claimMilestone("bronze_age");
        return snapshot("specialist-no-tools-to-bronze");
    }

    private Result snapshot(String strategy) {
        return new Result(strategy, now, Collections.unmodifiableMap(new LinkedHashMap<>(events)),
                Collections.unmodifiableMap(new LinkedHashMap<>(machineBusy)),
                manualBusyMillis, craftingBusyMillis, longestAdvanceMillis, idleWaitMillis, minOpenGoals,
                state.resources().values().stream().filter(v -> v > 0).count(),
                state.claimedQuests().size(), state.ageId());
    }

    public String traceText() {
        return String.join("\n", trace);
    }
}
