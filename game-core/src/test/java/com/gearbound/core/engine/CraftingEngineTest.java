package com.gearbound.core.engine;

import com.gearbound.core.content.BuildingDef;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.CraftingStationDef;
import com.gearbound.core.content.SteamAgeContentPack;
import com.gearbound.core.content.ToolDef;
import com.gearbound.core.content.ToolRequirement;
import com.gearbound.core.model.GameState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.save.SaveValidationException;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingEngineTest {

    private final ContentCatalog catalog = craftingCatalog();
    private final GameEngine engine = new GameEngine(catalog);

    private static ContentCatalog craftingCatalog() {
        ContentCatalog.Builder builder = ContentCatalog.builder("steam+crafting/test");
        builder.add(new SteamAgeContentPack());
        builder.tool(new ToolDef("flint_hammer", "燧石锤", "🔨", "测试用锤。", "hammer", 1, 2));
        builder.tool(new ToolDef("stone_hammer", "石锤", "🔨", "与燧石锤同级但耐久更低。", "hammer", 1, 1));
        builder.tool(new ToolDef("test_iron_hammer", "铁锤", "🔨", "更高级的测试用锤。", "hammer", 2, 5));
        builder.tool(new ToolDef("flint_file", "燧石锉", "🪚", "测试用锉。", "file", 1, 2));
        builder.building(new BuildingDef("test_workbench", "工作台", "🧰",
                "测试用制作站建筑。", "frontier", 1, Map.of("wood", 1)));
        builder.craftingStation(new CraftingStationDef("test_hands", "徒手制作", "✋",
                "无需建筑。", "frontier", null));
        builder.craftingStation(new CraftingStationDef("bench_station", "工作台制作", "🧰",
                "需要工作台。", "frontier", "test_workbench"));
        builder.craftingRecipe(new CraftingRecipeDef("hand_trade", "test_hands", "徒手换石",
                "一块原木换一块石头和一份铜矿石。", "frontier", 1_000,
                Map.of("wood", 1), Map.of("stone", 1, "copper_ore", 1)));
        builder.craftingRecipe(new CraftingRecipeDef("hammer_work", "bench_station", "锤加工",
                "需要任意可用锤。", "frontier", 2_000,
                Map.of("wood", 1), Map.of("stone", 1), List.of(new ToolRequirement("hammer", 1))));
        builder.craftingRecipe(new CraftingRecipeDef("heavy_work", "bench_station", "铁锤加工",
                "需要二级锤。", "frontier", 2_000,
                Map.of("wood", 1), Map.of("stone", 2), List.of(new ToolRequirement("hammer", 2))));
        builder.craftingRecipe(new CraftingRecipeDef("two_tools", "bench_station", "双工具加工",
                "同时需要锤和锉。", "frontier", 1_000,
                Map.of("wood", 2), Map.of("stone", 1),
                List.of(new ToolRequirement("hammer", 1), new ToolRequirement("file", 1))));
        builder.craftingRecipe(new CraftingRecipeDef("make_flint_hammer", "bench_station", "制作燧石锤",
                "工具产出测试：资源入库同时获得满耐久工具。", "frontier", 2_000,
                Map.of("wood", 1), Map.of("stone", 1), List.of(), List.of("flint_hammer")));
        return builder.build();
    }

    @Test
    void handCraftRepeatsAndProducesMultipleOutputs() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 5);
        state = engine.selectCrafting(state, "hand_trade");
        assertSame(state, engine.selectCrafting(state, "hand_trade"));
        assertEquals("hand_trade", state.activeCraftingId());

        AdvanceOutcome first = engine.advance(state, 1_000);
        assertEquals(4L, first.state().resources().get("wood"));
        assertEquals(1L, first.state().resources().get("stone"));
        assertEquals(1L, first.state().resources().get("copper_ore"));
        assertEquals(1L, first.gains().get("stone"));
        assertEquals(1L, first.gains().get("copper_ore"));
        assertEquals(0, first.state().craftingProgressMillis());
        assertEquals("hand_trade", first.state().activeCraftingId());

        AdvanceOutcome partial = engine.advance(first.state(), 400);
        assertEquals(3L, partial.state().resources().get("wood"));
        assertEquals(400, partial.state().craftingProgressMillis());
        assertEquals(1L, partial.state().resources().get("stone"));
        assertTrue(partial.gains().isEmpty());

        AdvanceOutcome complete = engine.advance(partial.state(), 600);
        assertEquals(3L, complete.state().resources().get("wood"));
        assertEquals(2L, complete.state().resources().get("stone"));
        assertEquals(2L, complete.state().resources().get("copper_ore"));
        assertEquals(0, complete.state().craftingProgressMillis());
    }

    @Test
    void toolChoiceUsesLowestSufficientTierThenLowestDurability() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 20, "stone", 20);
        state = engine.build(state, "test_workbench");
        state = TestGameStates.withTool(state, "flint_hammer", 2);
        state = TestGameStates.withTool(state, "stone_hammer", 1);
        state = TestGameStates.withTool(state, "test_iron_hammer", 5);
        state = engine.selectCrafting(state, "hammer_work");

        AdvanceOutcome first = engine.advance(state, 2_000);
        assertEquals(0L, first.state().toolDurability().get("stone_hammer"));
        assertEquals(2L, first.state().toolDurability().get("flint_hammer"));
        assertEquals(5L, first.state().toolDurability().get("test_iron_hammer"));
        assertTrue(first.state().toolDurability().containsKey("stone_hammer"),
                "损坏的工具仍应保留在持有集合中");

        AdvanceOutcome second = engine.advance(first.state(), 2_000);
        assertEquals(1L, second.state().toolDurability().get("flint_hammer"));
        AdvanceOutcome third = engine.advance(second.state(), 2_000);
        assertEquals(0L, third.state().toolDurability().get("flint_hammer"));
        AdvanceOutcome fourth = engine.advance(third.state(), 2_000);
        assertEquals(4L, fourth.state().toolDurability().get("test_iron_hammer"));
        assertEquals(1L, fourth.gains().get("stone"));
        assertEquals(24L, fourth.state().resources().get("stone"));

        GameState heavy = engine.selectCrafting(fourth.state(), "heavy_work");
        AdvanceOutcome heavyDone = engine.advance(heavy, 2_000);
        assertEquals(2L, heavyDone.gains().get("stone"));
        assertEquals(3L, heavyDone.state().toolDurability().get("test_iron_hammer"));
    }

    @Test
    void missingToolsOrInputsDoNotConsumeAnything() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 2);
        state = engine.build(state, "test_workbench");
        state = engine.selectCrafting(state, "hammer_work");

        AdvanceOutcome blocked = engine.advance(state, 5_000);
        assertTrue(blocked.gains().isEmpty());
        assertEquals(1L, blocked.state().resources().get("wood"));
        assertEquals(0, blocked.state().craftingProgressMillis());
        assertTrue(blocked.state().toolDurability().isEmpty());

        state = TestGameStates.withTool(blocked.state(), "flint_hammer", 1);
        AdvanceOutcome made = engine.advance(state, 2_000);
        assertEquals(1L, made.gains().get("stone"));
        assertEquals(0L, made.state().resources().getOrDefault("wood", 0L));
        assertEquals(0L, made.state().toolDurability().get("flint_hammer"));

        AdvanceOutcome again = engine.advance(made.state(), 5_000);
        assertTrue(again.gains().isEmpty());
        assertEquals(1L, again.state().resources().get("stone"));
        assertEquals(0L, again.state().toolDurability().get("flint_hammer"));
        assertEquals(0, again.state().craftingProgressMillis());
    }

    @Test
    void selectionRequiresAStationAndSwitchingOrStoppingForfeitsTheCurrentCycle() {
        GameState base = TestGameStates.stock(engine.newState(), "wood", 20);
        GameCommandException locked = assertThrows(GameCommandException.class,
                () -> engine.selectCrafting(base, "hammer_work"));
        assertEquals(GameCommandException.Code.LOCKED, locked.code());
        assertTrue(locked.getMessage().contains("工作台"));

        GameState built = engine.build(base, "test_workbench");
        GameState active = engine.selectCrafting(built, "hand_trade");
        AdvanceOutcome partial = engine.advance(active, 500);
        assertEquals(18L, partial.state().resources().get("wood"));
        assertEquals(500, partial.state().craftingProgressMillis());

        GameState switched = engine.selectCrafting(partial.state(), "hammer_work");
        assertEquals("hammer_work", switched.activeCraftingId());
        assertEquals(0, switched.craftingProgressMillis());
        assertEquals(18L, switched.resources().get("wood"));

        GameState stopped = engine.stopCrafting(switched);
        assertNull(stopped.activeCraftingId());
        assertEquals(0, stopped.craftingProgressMillis());
        assertSame(stopped, engine.stopCrafting(stopped));

        GameCommandException missing = assertThrows(GameCommandException.class,
                () -> engine.selectCrafting(stopped, "not_a_recipe"));
        assertEquals(GameCommandException.Code.NOT_FOUND, missing.code());
    }

    @Test
    void activeCraftingGetsPriorityOverMachinesForSharedInputs() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 10, "stone", 20);
        state = engine.build(state, "kiln");
        state = engine.selectCrafting(state, "hand_trade");

        AdvanceOutcome outcome = engine.advance(state, 1_000);

        assertEquals(1L, outcome.state().resources().get("wood"));
        assertEquals(9L, outcome.state().resources().get("stone"));
        assertFalse(outcome.state().resources().containsKey("charcoal"));
        assertFalse(outcome.state().machines().getFirst().active());
        assertEquals(0, outcome.state().craftingProgressMillis());
    }

    @Test
    void oneShotAndChunkedAdvanceRemainEqualWithCraftingAndTools() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 40, "stone", 30);
        state = engine.build(state, "test_workbench");
        state = engine.build(state, "kiln");
        state = TestGameStates.withTool(state, "flint_hammer", 2);
        state = TestGameStates.withTool(state, "test_iron_hammer", 5);
        state = engine.selectCrafting(state, "hammer_work");

        AdvanceOutcome oneShot = engine.advance(state, 7_000);
        GameState chunked = state;
        Map<String, Long> chunkedGains = new LinkedHashMap<>();
        for (int i = 0; i < 70; i++) {
            AdvanceOutcome step = engine.advance(chunked, 100);
            chunked = step.state();
            step.gains().forEach((id, amount) -> chunkedGains.merge(id, amount, Long::sum));
        }

        assertEquals(oneShot.state(), chunked);
        assertEquals(oneShot.gains(), chunkedGains);
        assertEquals(0L, chunked.toolDurability().get("flint_hammer"));
        assertTrue(chunked.toolDurability().get("test_iron_hammer") < 5L);
    }

    @Test
    void validatorChecksCraftingStateAndToolDurability() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 10);
        state = engine.build(state, "test_workbench");
        state = TestGameStates.withTool(state, "flint_hammer", 2);
        state = engine.selectCrafting(state, "hammer_work");
        AdvanceOutcome running = engine.advance(state, 500);

        GameState valid = running.state();
        assertDoesNotThrow(() -> SaveStateValidator.validate(valid, catalog));

        GameState badDurability = TestGameStates.withTool(valid, "flint_hammer", 99);
        SaveValidationException durabilityError = assertThrows(SaveValidationException.class,
                () -> SaveStateValidator.validate(badDurability, catalog));
        assertTrue(durabilityError.getMessage().contains("耐久越界"));

        GameState badProgress = TestGameStates.withCrafting(valid, "hammer_work", 2_000);
        SaveValidationException progressError = assertThrows(SaveValidationException.class,
                () -> SaveStateValidator.validate(badProgress, catalog));
        assertTrue(progressError.getMessage().contains("进度不小于其周期"));

        GameState unknownTool = TestGameStates.withTool(valid, "missing_tool", 1);
        SaveValidationException toolError = assertThrows(SaveValidationException.class,
                () -> SaveStateValidator.validate(unknownTool, catalog));
        assertTrue(toolError.getMessage().contains("未知工具"));
    }

    @Test
    void twoToolRequirementsMustBothBeAvailable() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 20);
        state = engine.build(state, "test_workbench");
        state = TestGameStates.withTool(state, "flint_hammer", 1);
        state = engine.selectCrafting(state, "two_tools");

        AdvanceOutcome blocked = engine.advance(state, 1_000);
        assertTrue(blocked.gains().isEmpty());
        assertEquals(1L, blocked.state().toolDurability().get("flint_hammer"));

        state = TestGameStates.withTool(blocked.state(), "flint_file", 1);
        AdvanceOutcome done = engine.advance(state, 1_000);
        assertEquals(1L, done.gains().get("stone"));
        assertEquals(0L, done.state().toolDurability().get("flint_hammer"));
        assertEquals(0L, done.state().toolDurability().get("flint_file"));
    }

    @Test
    void toolOutputRecipesGrantToolsAndOnlyCountRealDurabilityRecovery() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 5, "stone", 1);
        state = engine.build(state, "test_workbench");
        state = engine.selectCrafting(state, "make_flint_hammer");

        AdvanceOutcome first = engine.advance(state, 2_000);
        assertEquals(1L, first.gains().get("flint_hammer"));
        assertEquals(2L, first.state().toolDurability().get("flint_hammer"));
        assertEquals(1L, first.gains().get("stone"));
        assertEquals(3L, first.state().resources().get("wood"));

        GameState partial = TestGameStates.withTool(first.state(), "flint_hammer", 1);
        AdvanceOutcome second = engine.advance(partial, 2_000);
        assertEquals(1L, second.gains().get("flint_hammer"));
        assertEquals(2L, second.state().toolDurability().get("flint_hammer"));
        assertEquals(2L, second.state().resources().get("wood"));

        AdvanceOutcome third = engine.advance(second.state(), 2_000);
        assertFalse(third.gains().containsKey("flint_hammer"));
        assertEquals(2L, third.state().toolDurability().get("flint_hammer"));
        assertEquals(1L, third.state().resources().get("wood"));
        assertEquals(4L, third.state().resources().get("stone"));
    }
}
