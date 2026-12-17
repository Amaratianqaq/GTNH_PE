package com.gearbound.core.engine;

import com.gearbound.core.content.BuildingDef;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.CraftingStationDef;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.SteamAgeContentPack;
import com.gearbound.core.content.ToolDef;
import com.gearbound.core.content.ToolRequirement;
import com.gearbound.core.model.GameState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolDurabilityEngineTest {

    private final ContentCatalog catalog = toolCatalog();
    private final GameEngine engine = new GameEngine(catalog);

    private static ContentCatalog toolCatalog() {
        ContentCatalog.Builder builder = ContentCatalog.builder("steam+tools/test");
        builder.add(new SteamAgeContentPack());
        builder.tool(new ToolDef("test_flint_axe", "燧石斧", "🪓", "测试斧。", "axe", 1, 2, Map.of("wood", 1)));
        builder.tool(new ToolDef("iron_axe", "铁斧", "🪓", "更高级的测试斧。", "axe", 2, 2));
        builder.tool(new ToolDef("flint_hammer", "燧石锤", "🔨", "测试锤。", "hammer", 1, 2));
        builder.building(new BuildingDef("test_workbench", "工作台", "🧰",
                "测试用制作站建筑。", "frontier", 1, Map.of("wood", 1)));
        builder.craftingStation(new CraftingStationDef("bench_station", "工作台制作", "🧰",
                "需要工作台。", "frontier", "test_workbench"));
        builder.craftingRecipe(new CraftingRecipeDef("hammer_work", "bench_station", "锤加工",
                "需要锤的测试配方。", "frontier", 2_000,
                Map.of("wood", 1), Map.of("stone", 1), List.of(new ToolRequirement("hammer", 1))));
        builder.action(new GatherActionDef("chop_with_axe", "用斧伐木", "🪓",
                "需要任意可用斧，每个周期消耗 1 点耐久。", "frontier", 1_000,
                Map.of("wood", 1), List.of(new ToolRequirement("axe", 1))));
        builder.action(new GatherActionDef("chop_with_hammer", "用锤敲木", "🔨",
                "与制作争夺同一把锤。", "frontier", 1_000,
                Map.of("wood", 1), List.of(new ToolRequirement("hammer", 1))));
        return builder.build();
    }

    @Test
    void gatheringWearsToolsAndStopsWhenAllMatchingToolsAreBroken() {
        GameState state = TestGameStates.withTool(engine.newState(), "test_flint_axe", 2);
        state = TestGameStates.withTool(state, "iron_axe", 2);
        state = engine.selectAction(state, "chop_with_axe");

        AdvanceOutcome first = engine.advance(state, 1_000);
        assertEquals(1L, first.gains().get("wood"));
        assertEquals(1L, first.state().toolDurability().get("test_flint_axe"));
        assertEquals(2L, first.state().toolDurability().get("iron_axe"));

        AdvanceOutcome second = engine.advance(first.state(), 1_000);
        assertEquals(0L, second.state().toolDurability().get("test_flint_axe"));
        assertEquals(2L, second.state().toolDurability().get("iron_axe"));

        AdvanceOutcome third = engine.advance(second.state(), 1_000);
        assertEquals(1L, third.state().toolDurability().get("iron_axe"));
        AdvanceOutcome fourth = engine.advance(third.state(), 1_000);
        assertEquals(0L, fourth.state().toolDurability().get("iron_axe"));
        assertEquals(4L, fourth.state().resources().get("wood"));

        AdvanceOutcome waiting = engine.advance(fourth.state(), 5_000);
        assertTrue(waiting.gains().isEmpty());
        assertEquals(4L, waiting.state().resources().get("wood"));
        assertEquals(0, waiting.state().actionProgressMillis());
        assertEquals("chop_with_axe", waiting.state().activeActionId());
        assertTrue(waiting.state().toolDurability().containsKey("test_flint_axe"));
        assertTrue(waiting.state().toolDurability().containsKey("iron_axe"));
        assertDoesNotThrow(() -> SaveStateValidator.validate(waiting.state(), catalog));
    }

    @Test
    void waitingGatherActionResumesAfterRepairAndFullRepairIsANoOp() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 3);
        state = engine.selectAction(state, "chop_with_axe");
        state = TestGameStates.withTool(state, "test_flint_axe", 0);

        AdvanceOutcome blocked = engine.advance(state, 5_000);
        assertTrue(blocked.gains().isEmpty());
        assertEquals(0, blocked.state().actionProgressMillis());
        assertEquals(3L, blocked.state().resources().get("wood"));

        GameState repaired = engine.repairTool(blocked.state(), "test_flint_axe");
        assertEquals(2L, repaired.toolDurability().get("test_flint_axe"));
        assertEquals(2L, repaired.resources().get("wood"));
        assertSame(repaired, engine.repairTool(repaired, "test_flint_axe"));

        AdvanceOutcome resumed = engine.advance(repaired, 1_000);
        assertEquals(1L, resumed.gains().get("wood"));
        assertEquals(1L, resumed.state().toolDurability().get("test_flint_axe"));
        assertEquals(3L, resumed.state().resources().get("wood"));
        assertEquals(0, resumed.state().actionProgressMillis());
    }

    @Test
    void repairRequiresOwnershipAndResources() {
        GameState owned = TestGameStates.withTool(engine.newState(), "test_flint_axe", 1);
        GameCommandException poor = assertThrows(GameCommandException.class,
                () -> engine.repairTool(owned, "test_flint_axe"));
        assertEquals(GameCommandException.Code.INSUFFICIENT_RESOURCES, poor.code());

        GameCommandException unowned = assertThrows(GameCommandException.class,
                () -> engine.repairTool(engine.newState(), "iron_axe"));
        assertEquals(GameCommandException.Code.NOT_FOUND, unowned.code());
        assertTrue(unowned.getMessage().contains("尚未拥有工具"));

        GameCommandException unknown = assertThrows(GameCommandException.class,
                () -> engine.repairTool(owned, "not_a_tool"));
        assertEquals(GameCommandException.Code.NOT_FOUND, unknown.code());
        assertTrue(unknown.getMessage().contains("工具不存在"));
    }

    @Test
    void repairingDuringACycleKeepsProgressAndDoesNotDoubleChargeWear() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 2);
        state = TestGameStates.withTool(state, "test_flint_axe", 2);
        state = engine.selectAction(state, "chop_with_axe");
        AdvanceOutcome partial = engine.advance(state, 400);
        assertEquals(1L, partial.state().toolDurability().get("test_flint_axe"));
        assertEquals(400, partial.state().actionProgressMillis());

        GameState repaired = engine.repairTool(partial.state(), "test_flint_axe");
        assertEquals(2L, repaired.toolDurability().get("test_flint_axe"));
        assertEquals(400, repaired.actionProgressMillis());
        assertEquals(1L, repaired.resources().get("wood"));

        AdvanceOutcome done = engine.advance(repaired, 600);
        assertEquals(1L, done.gains().get("wood"));
        assertEquals(2L, done.state().toolDurability().get("test_flint_axe"));
        assertEquals(2L, done.state().resources().get("wood"));

        AdvanceOutcome next = engine.advance(done.state(), 1_000);
        assertEquals(1L, next.state().toolDurability().get("test_flint_axe"));
        assertEquals(3L, next.state().resources().get("wood"));
    }

    @Test
    void switchingGatherActionForfeitsReservedDurabilityButNotAlreadyProducedOutputs() {
        GameState state = TestGameStates.withTool(engine.newState(), "test_flint_axe", 2);
        state = engine.selectAction(state, "chop_with_axe");
        AdvanceOutcome partial = engine.advance(state, 400);
        assertEquals(1L, partial.state().toolDurability().get("test_flint_axe"));
        assertEquals(400, partial.state().actionProgressMillis());
        assertTrue(partial.state().resources().isEmpty());

        GameState switched = engine.selectAction(partial.state(), "gather_stone");
        assertEquals("gather_stone", switched.activeActionId());
        assertEquals(0, switched.actionProgressMillis());
        assertEquals(1L, switched.toolDurability().get("test_flint_axe"));

        AdvanceOutcome stone = engine.advance(switched, 4_000);
        assertEquals(1L, stone.gains().get("stone"));
        assertFalse(stone.gains().containsKey("wood"));
        assertEquals(1L, stone.state().toolDurability().get("test_flint_axe"));
    }

    @Test
    void craftingUsesASharedToolBeforeTheGatherActionAtTheSameMoment() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 10, "stone", 10);
        state = engine.build(state, "test_workbench");
        state = TestGameStates.withTool(state, "flint_hammer", 1);
        state = engine.selectCrafting(state, "hammer_work");
        state = engine.selectAction(state, "chop_with_hammer");

        AdvanceOutcome outcome = engine.advance(state, 2_000);

        assertEquals(0L, outcome.state().toolDurability().get("flint_hammer"));
        assertEquals(8L, outcome.state().resources().get("wood"));
        assertEquals(11L, outcome.state().resources().get("stone"));
        assertFalse(outcome.gains().containsKey("wood"));
        assertEquals(1L, outcome.gains().get("stone"));
        assertEquals("chop_with_hammer", outcome.state().activeActionId());
        assertEquals(0, outcome.state().actionProgressMillis());
        assertEquals(0, outcome.state().craftingProgressMillis());
    }

    @Test
    void oneShotAndChunkedAdvanceRemainEqualWithGatherTools() {
        GameState state = TestGameStates.withTool(engine.newState(), "test_flint_axe", 2);
        state = TestGameStates.withTool(state, "iron_axe", 5);
        state = engine.selectAction(state, "chop_with_axe");

        AdvanceOutcome oneShot = engine.advance(state, 5_500);
        GameState chunked = state;
        Map<String, Long> chunkedGains = new LinkedHashMap<>();
        for (int i = 0; i < 55; i++) {
            AdvanceOutcome step = engine.advance(chunked, 100);
            chunked = step.state();
            step.gains().forEach((id, amount) -> chunkedGains.merge(id, amount, Long::sum));
        }

        assertEquals(oneShot.state(), chunked);
        assertEquals(oneShot.gains(), chunkedGains);
        assertEquals(0L, chunked.toolDurability().get("test_flint_axe"));
        assertEquals(1L, chunked.toolDurability().get("iron_axe"));
        assertEquals(5L, chunked.resources().get("wood"));
        assertEquals(500, chunked.actionProgressMillis());
    }
}
