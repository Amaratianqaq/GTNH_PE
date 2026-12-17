package com.gearbound.core.save;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.CraftingStationDef;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.MilestoneDef;
import com.gearbound.core.content.QuestDef;
import com.gearbound.core.content.RecipeDef;
import com.gearbound.core.content.ToolDef;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 读档时的最后一道门：把状态和当前内容目录交叉检查，避免未知 ID 或不可能的进度进入引擎。
 */
public final class SaveStateValidator {

    private SaveStateValidator() {
    }

    public static void validate(GameState state, ContentCatalog catalog) {
        if (state == null) {
            throw new SaveValidationException(List.of("state 不能为空"));
        }
        List<String> problems = new ArrayList<>();
        boolean ageValid = catalog.ages().stream().anyMatch(age -> age.id().equals(state.ageId()));
        if (!ageValid) {
            problems.add("未知时代：" + state.ageId());
        }

        validateStock(problems, state.resources(), catalog, "库存");
        validateStock(problems, state.lifetimeProduced(), catalog, "累计产出");
        state.resources().forEach((resourceId, amount) -> {
            if (catalog.findResource(resourceId).isPresent()
                    && amount > state.lifetimeProduced().getOrDefault(resourceId, 0L)) {
                problems.add("库存中的 " + resourceId + " 超过了累计产出");
            }
        });
        for (Map.Entry<String, Long> entry : state.toolDurability().entrySet()) {
            ToolDef tool = catalog.findTool(entry.getKey()).orElse(null);
            if (tool == null) {
                problems.add("工具耐久包含未知工具：" + entry.getKey());
            } else if (entry.getValue() == null || entry.getValue() < 0
                    || entry.getValue() > tool.maxDurability()) {
                problems.add("工具 " + entry.getKey() + " 的耐久越界：" + entry.getValue()
                        + "（上限 " + tool.maxDurability() + "）");
            }
        }

        if (state.activeActionId() != null) {
            GatherActionDef action = catalog.findAction(state.activeActionId()).orElse(null);
            if (action == null) {
                problems.add("未知行动：" + state.activeActionId());
            } else {
                if (ageValid && !catalog.isUnlocked(action.requiredAge(), state.ageId())) {
                    problems.add("行动 " + action.id() + " 在当前时代尚未解锁");
                }
                if (state.actionProgressMillis() >= action.durationMillis()) {
                    problems.add("行动 " + action.id() + " 的进度不小于其周期");
                }
            }
        }

        if (state.activeCraftingId() != null) {
            CraftingRecipeDef recipe = catalog.findCraftingRecipe(state.activeCraftingId()).orElse(null);
            if (recipe == null) {
                problems.add("未知制作配方：" + state.activeCraftingId());
            } else {
                if (ageValid && !catalog.isUnlocked(recipe.requiredAge(), state.ageId())) {
                    problems.add("制作配方 " + recipe.id() + " 在当前时代尚未解锁");
                }
                CraftingStationDef station = catalog.findCraftingStation(recipe.stationId()).orElse(null);
                if (station == null) {
                    problems.add("制作配方 " + recipe.id() + " 引用了未知制作站：" + recipe.stationId());
                } else {
                    if (ageValid && !catalog.isUnlocked(station.requiredAge(), state.ageId())) {
                        problems.add("制作站 " + station.id() + " 在当前时代尚未解锁");
                    }
                    if (station.requiredBuildingId() != null && state.machines().stream()
                            .noneMatch(machine -> machine.buildingId().equals(station.requiredBuildingId()))) {
                        problems.add("制作配方 " + recipe.id() + " 所需的建筑尚未建成："
                                + station.requiredBuildingId());
                    }
                }
                if (state.craftingProgressMillis() >= recipe.durationMillis()) {
                    problems.add("制作配方 " + recipe.id() + " 的进度不小于其周期");
                }
            }
        }

        Map<String, Integer> buildingCounts = new HashMap<>();
        Set<String> machineIds = new HashSet<>();
        for (MachineState machine : state.machines()) {
            if (machine.id() == null || machine.id().isBlank()) {
                problems.add("存在 id 为空的设备实例");
                continue;
            }
            if (!machineIds.add(machine.id())) {
                problems.add("设备实例 id 重复：" + machine.id());
            }
            var buildingOpt = catalog.findBuilding(machine.buildingId());
            if (buildingOpt.isEmpty()) {
                problems.add("设备 " + machine.id() + " 引用了未知设备类型：" + machine.buildingId());
                continue;
            }
            var building = buildingOpt.get();
            int count = buildingCounts.merge(building.id(), 1, Integer::sum);
            if (machine.recipeId() == null) {
                if (machine.active() || machine.progressMillis() != 0) {
                    problems.add("没有配方的设备 " + machine.id() + " 不能处于运行状态或有进度");
                }
            } else {
                RecipeDef recipe = catalog.findRecipe(machine.recipeId()).orElse(null);
                if (recipe == null) {
                    problems.add("设备 " + machine.id() + " 引用了未知配方：" + machine.recipeId());
                } else {
                    if (!recipe.buildingId().equals(building.id())) {
                        problems.add("设备 " + machine.id() + " 使用了不属于该设备的配方 " + recipe.id());
                    }
                    if (ageValid && !catalog.isUnlocked(recipe.requiredAge(), state.ageId())) {
                        problems.add("设备 " + machine.id() + " 的配方 " + recipe.id() + " 在当前时代尚未解锁");
                    }
                    if (machine.progressMillis() >= recipe.durationMillis()) {
                        problems.add("设备 " + machine.id() + " 的进度不小于配方周期");
                    }
                    if (!machine.active() && machine.progressMillis() != 0) {
                        problems.add("设备 " + machine.id() + " 未处于运行周期却有进度");
                    }
                }
            }
            if (count > building.maxCount()) {
                problems.add("设备 " + building.id() + " 数量超过上限 " + building.maxCount());
            }
        }

        for (String milestoneId : state.claimedMilestones()) {
            MilestoneDef milestone = catalog.findMilestone(milestoneId).orElse(null);
            if (milestone == null) {
                problems.add("未知里程碑：" + milestoneId);
                continue;
            }
            if (!ageValid) {
                continue;
            }
            if (milestone.advancesToAge() != null) {
                if (catalog.age(state.ageId()).order() < catalog.age(milestone.advancesToAge()).order()) {
                    problems.add("已领取的里程碑 " + milestoneId + " 与当前时代不一致");
                }
            } else if (!catalog.isUnlocked(milestone.requiredAge(), state.ageId())) {
                problems.add("已领取的里程碑 " + milestoneId + " 在当前时代尚未解锁");
            }
        }

        for (String questId : state.claimedQuests()) {
            QuestDef quest = catalog.findQuest(questId).orElse(null);
            if (quest == null) {
                problems.add("未知任务：" + questId);
                continue;
            }
            if (ageValid && !catalog.isUnlocked(quest.requiredAge(), state.ageId())) {
                problems.add("已领取的任务 " + questId + " 在当前时代尚未解锁");
            }
        }

        if (!problems.isEmpty()) {
            throw new SaveValidationException(problems);
        }
    }

    private static void validateStock(
            List<String> problems,
            Map<String, Long> stock,
            ContentCatalog catalog,
            String label
    ) {
        stock.forEach((resourceId, amount) -> {
            if (catalog.findResource(resourceId).isEmpty()) {
                problems.add(label + "包含未知资源：" + resourceId);
            }
            if (amount == null || amount < 0 || amount > GameState.MAX_STOCK) {
                problems.add(label + "中 " + resourceId + " 的数量越界");
            }
        });
    }
}
