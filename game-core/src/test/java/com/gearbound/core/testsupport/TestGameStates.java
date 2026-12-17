package com.gearbound.core.testsupport;

import com.gearbound.core.model.GameState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 只用于规则测试的状态准备工具；正式游戏中资源只能通过采集、配方和建筑消耗变化。
 */
public final class TestGameStates {

    private TestGameStates() {
    }

    public static GameState stock(GameState state, Object... pairs) {
        Map<String, Long> resources = new LinkedHashMap<>(state.resources());
        Map<String, Long> lifetime = new LinkedHashMap<>(state.lifetimeProduced());
        for (int i = 0; i < pairs.length; i += 2) {
            String id = (String) pairs[i];
            long amount = ((Number) pairs[i + 1]).longValue();
            resources.merge(id, amount, TestGameStates::cappedAdd);
            lifetime.merge(id, amount, TestGameStates::cappedAdd);
        }
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                resources, lifetime, state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    public static GameState withAge(GameState state, String ageId) {
        return new GameState(ageId, state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    public static GameState withLifetime(GameState state, String resourceId, long amount) {
        Map<String, Long> lifetime = new LinkedHashMap<>(state.lifetimeProduced());
        lifetime.merge(resourceId, amount, TestGameStates::cappedAdd);
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                state.resources(), lifetime, state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), state.toolDurability(),
                state.claimedQuests());
    }

    public static GameState withCrafting(GameState state, String recipeId, long progressMillis) {
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), state.machines(), state.claimedMilestones(),
                recipeId, progressMillis, state.toolDurability(), state.claimedQuests());
    }

    public static GameState withTool(GameState state, String toolId, long durability) {
        Map<String, Long> tools = new LinkedHashMap<>(state.toolDurability());
        tools.put(toolId, durability);
        return new GameState(state.ageId(), state.activeActionId(), state.actionProgressMillis(),
                state.resources(), state.lifetimeProduced(), state.machines(), state.claimedMilestones(),
                state.activeCraftingId(), state.craftingProgressMillis(), tools, state.claimedQuests());
    }

    private static long cappedAdd(long left, long right) {
        return Math.min(GameState.MAX_STOCK, left + right);
    }
}
