package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.6 焦炉抽象设备：3×3 蓝图引用、原木联产木炭与杂酚油、煤炼焦煤、
 * 多台实例和用副产物扎制火把。真实多方块摆放校验留给 W1.8。
 */
class CokeOvenTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void woodCokingProducesCharcoalAndCreosoteAndStopsWithoutEnoughLogs() {
        GameState state = TestGameStates.stock(engine.newState(), "fire_brick", 8, "stone", 8, "wood", 3);
        state = engine.build(state, "coke_oven");
        assertEquals(1L, engine.countBuildings(state, "coke_oven"));
        assertEquals("coke_wood", state.machines().getFirst().recipeId());

        AdvanceOutcome shortByOne = engine.advance(state, 6_000);
        assertTrue(shortByOne.gains().isEmpty());
        assertEquals(3L, shortByOne.state().resources().get("wood"));
        assertEquals(0L, shortByOne.state().resources().getOrDefault("charcoal", 0L));
        assertEquals(0L, shortByOne.state().resources().getOrDefault("creosote", 0L));
        assertFalse(shortByOne.state().machines().getFirst().active());

        GameState fueled = TestGameStates.stock(shortByOne.state(), "wood", 1);
        AdvanceOutcome coked = engine.advance(fueled, 6_000);
        assertEquals(3L, coked.gains().get("charcoal"));
        assertEquals(1L, coked.gains().get("creosote"));
        assertEquals(3L, coked.state().resources().get("charcoal"));
        assertEquals(1L, coked.state().resources().get("creosote"));
        assertEquals(0L, coked.state().resources().getOrDefault("wood", 0L));
        assertEquals(3L, coked.state().lifetimeProduced().get("charcoal"));
        assertEquals(1L, coked.state().lifetimeProduced().get("creosote"));
        assertFalse(coked.state().machines().getFirst().active());

        AdvanceOutcome again = engine.advance(coked.state(), 6_000);
        assertTrue(again.gains().isEmpty());
        assertEquals(1L, again.state().resources().get("creosote"));
        assertEquals(3L, again.state().resources().get("charcoal"));
    }

    @Test
    void multipleOvensRunInOrderAndCoalTurnsIntoCoalCokeWithoutCreosote() {
        GameState state = TestGameStates.stock(engine.newState(), "fire_brick", 16, "stone", 16, "wood", 8);
        state = engine.build(state, "coke_oven");
        state = engine.build(state, "coke_oven");
        assertEquals(2L, engine.countBuildings(state, "coke_oven"));

        AdvanceOutcome coked = engine.advance(state, 6_000);
        assertEquals(6L, coked.gains().get("charcoal"));
        assertEquals(2L, coked.gains().get("creosote"));
        assertEquals(0L, coked.state().resources().getOrDefault("wood", 0L));
        assertTrue(coked.state().machines().stream().noneMatch(machine -> machine.active()));

        GameState withCoal = TestGameStates.stock(coked.state(), "coal", 4);
        withCoal = engine.setMachineRecipe(withCoal, "coke_oven#1", "coke_coal");
        withCoal = engine.setMachineRecipe(withCoal, "coke_oven#2", "coke_coal");
        AdvanceOutcome coalCoke = engine.advance(withCoal, 6_000);

        assertEquals(2L, coalCoke.gains().get("coke"));
        assertFalse(coalCoke.gains().containsKey("creosote"));
        assertEquals(2L, coalCoke.state().resources().get("coke"));
        assertEquals(0L, coalCoke.state().resources().getOrDefault("coal", 0L));
        assertEquals(2L, coalCoke.state().resources().get("creosote"));
    }

    @Test
    void torchRecipeUsesCreosoteSticksAndFiber() {
        GameState state = TestGameStates.stock(engine.newState(),
                "planks", 4, "sticks", 9, "creosote", 2, "fiber", 4);
        state = engine.build(state, "workbench");
        state = engine.selectCrafting(state, "torch");

        AdvanceOutcome crafted = engine.advance(state, 1_600);
        assertEquals(4L, crafted.gains().get("torch"));
        assertEquals(4L, crafted.state().resources().get("torch"));
        assertEquals(0L, crafted.state().resources().getOrDefault("creosote", 0L));
        assertEquals(3L, crafted.state().resources().get("sticks"));
        assertEquals(2L, crafted.state().resources().get("fiber"));
        assertEquals(4L, crafted.state().lifetimeProduced().get("torch"));

        AdvanceOutcome starved = engine.advance(crafted.state(), 800);
        assertTrue(starved.gains().isEmpty());
        assertEquals(4L, starved.state().resources().get("torch"));
        assertEquals(0, starved.state().craftingProgressMillis());
    }
}
