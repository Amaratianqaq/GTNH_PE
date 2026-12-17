package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 内置内容包的 S1.4 起手链：只通过起始手工行动、徒手制作与工作台配方，
 * 从空档走到工作台、第一把工具以及由工具解锁的更快配方/行动。
 */
class StoneAgeStarterTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    private GameState advance(GameState state, long millis) {
        return engine.advance(state, millis).state();
    }

    @Test
    void newGameStarterRouteReachesWorkbenchAndFirstToolWithinBudget() {
        GameState fresh = engine.newState();
        GameCommandException locked = assertThrows(GameCommandException.class,
                () -> engine.selectCrafting(fresh, "wood_axe"));
        assertEquals(GameCommandException.Code.LOCKED, locked.code());
        assertTrue(locked.getMessage().contains("工作台"));

        GameState state = engine.selectAction(fresh, "gather_wood");
        state = advance(state, 9_000);
        assertEquals(3L, state.resources().get("wood"));
        assertEquals(0, state.actionProgressMillis());

        state = engine.selectCrafting(state, "split_planks");
        state = advance(state, 3_000);
        assertEquals(6L, state.resources().get("planks"));
        assertEquals(1L, state.resources().get("wood"));

        state = engine.selectCrafting(state, "whittle_sticks");
        state = advance(state, 1_600);
        assertEquals(4L, state.resources().get("planks"));
        assertEquals(4L, state.resources().get("sticks"));
        assertEquals(1L, state.resources().get("wood"));

        state = engine.build(state, "workbench");
        long workbenchTime = 9_000 + 3_000 + 1_600;
        assertEquals(1L, engine.countBuildings(state, "workbench"));
        assertEquals(0L, state.resources().getOrDefault("planks", 0L));
        assertEquals(0L, state.resources().getOrDefault("sticks", 0L));
        assertTrue(workbenchTime <= 120_000, "工作台应在两分钟预算内到达");

        state = engine.selectCrafting(state, "split_planks");
        state = advance(state, 1_000);
        assertEquals(2L, state.resources().get("planks"));
        assertEquals(0L, state.resources().getOrDefault("wood", 0L));

        state = engine.selectCrafting(state, "whittle_sticks");
        state = advance(state, 800);
        assertEquals(1L, state.resources().get("planks"));
        assertEquals(2L, state.resources().get("sticks"));
        assertEquals(1L, state.resources().get("wood"));

        state = engine.selectCrafting(state, "split_planks");
        state = advance(state, 1_000);
        assertEquals(3L, state.resources().get("planks"));

        state = engine.selectCrafting(state, "wood_axe");
        state = advance(state, 2_000);
        long totalTime = workbenchTime + 1_000 + 800 + 1_000 + 2_000;

        assertEquals(30L, state.toolDurability().get("wood_axe"));
        assertEquals(1L, state.resources().get("wood"));
        assertEquals(1L, state.resources().get("planks"));
        assertEquals(0L, state.resources().getOrDefault("sticks", 0L));
        assertEquals("wood_axe", state.activeCraftingId());
        assertEquals(0, state.craftingProgressMillis());
        assertEquals("gather_wood", state.activeActionId());
        assertEquals(400, state.actionProgressMillis());
        assertEquals(18_400L, totalTime);
        assertTrue(totalTime <= 360_000, "第一把工具应在六分钟预算内到达");
        GameState completedStarter = state;
        assertDoesNotThrow(() -> SaveStateValidator.validate(completedStarter, catalog));

        GameState withBetterPlanks = engine.selectCrafting(state, "axe_split_planks");
        AdvanceOutcome plankOutcome = engine.advance(withBetterPlanks, 700);
        assertEquals(4L, plankOutcome.gains().get("planks"));
        assertEquals(29L, plankOutcome.state().toolDurability().get("wood_axe"));
        assertEquals(5L, plankOutcome.state().resources().get("planks"));
        assertEquals(0L, plankOutcome.state().resources().getOrDefault("wood", 0L));

        GameState withAction = engine.selectAction(plankOutcome.state(), "chop_with_wood_axe");
        AdvanceOutcome actionOutcome = engine.advance(withAction, 2_000);
        assertEquals(2L, actionOutcome.gains().get("wood"));
        assertEquals(28L, actionOutcome.state().toolDurability().get("wood_axe"));
        assertEquals(2L, actionOutcome.state().resources().get("wood"));

        GameState repaired = engine.repairTool(actionOutcome.state(), "wood_axe");
        assertEquals(30L, repaired.toolDurability().get("wood_axe"));
        assertEquals(4L, repaired.resources().get("planks"));
        assertEquals(2L, repaired.resources().get("wood"));
    }

    @Test
    void flintPathUsesThreeGravelPerFlintAndUnlocksTheFlintAxe() {
        GameState state = engine.selectAction(engine.newState(), "gather_gravel");
        state = advance(state, 15_000);
        assertEquals(6L, state.resources().get("gravel"));

        state = engine.selectCrafting(state, "knap_flint");
        AdvanceOutcome knapped = engine.advance(state, 2_400);
        assertEquals(2L, knapped.gains().get("flint"));
        assertEquals(0L, knapped.state().resources().getOrDefault("gravel", 0L));
        assertEquals(2L, knapped.state().resources().get("flint"));

        state = TestGameStates.stock(knapped.state(), "planks", 6, "sticks", 6);
        state = engine.build(state, "workbench");
        assertEquals(2L, state.resources().get("planks"));
        assertEquals(2L, state.resources().get("sticks"));
        state = engine.selectCrafting(state, "flint_axe");
        AdvanceOutcome craftedAxe = engine.advance(state, 2_500);

        assertEquals(64L, craftedAxe.state().toolDurability().get("flint_axe"));
        assertEquals(1L, craftedAxe.gains().get("flint_axe"));
        assertEquals(0L, craftedAxe.state().resources().getOrDefault("flint", 0L));
        assertEquals(0L, craftedAxe.state().resources().getOrDefault("planks", 0L));
        assertEquals(0L, craftedAxe.state().resources().getOrDefault("sticks", 0L));
        assertDoesNotThrow(() -> SaveStateValidator.validate(craftedAxe.state(), catalog));

        GameState chopping = engine.selectAction(craftedAxe.state(), "fell_with_flint_axe");
        AdvanceOutcome wood = engine.advance(chopping, 1_800);
        assertEquals(3L, wood.gains().get("wood"));
        assertEquals(63L, wood.state().toolDurability().get("flint_axe"));
    }

    @Test
    void axeRequiredRecipeAndGatherActionWaitUntilAnAxeIsAvailable() {
        GameState recipeState = TestGameStates.stock(engine.newState(), "wood", 2, "planks", 4, "sticks", 4);
        recipeState = engine.build(recipeState, "workbench");
        recipeState = engine.selectCrafting(recipeState, "axe_split_planks");

        AdvanceOutcome noAxe = engine.advance(recipeState, 700);
        assertTrue(noAxe.gains().isEmpty());
        assertEquals(0, noAxe.state().craftingProgressMillis());
        assertEquals(2L, noAxe.state().resources().get("wood"));
        assertEquals(0L, noAxe.state().resources().getOrDefault("planks", 0L));

        GameState withAxe = TestGameStates.withTool(noAxe.state(), "wood_axe", 30);
        AdvanceOutcome split = engine.advance(withAxe, 700);
        assertEquals(4L, split.gains().get("planks"));
        assertEquals(29L, split.state().toolDurability().get("wood_axe"));
        assertEquals(1L, split.state().resources().get("wood"));
        assertEquals(0, split.state().craftingProgressMillis());

        GameState actionState = engine.selectAction(engine.newState(), "chop_with_wood_axe");
        AdvanceOutcome actionBlocked = engine.advance(actionState, 2_000);
        assertTrue(actionBlocked.gains().isEmpty());
        assertEquals(0, actionBlocked.state().actionProgressMillis());

        GameState actionWithAxe = TestGameStates.withTool(actionBlocked.state(), "wood_axe", 30);
        AdvanceOutcome chopped = engine.advance(actionWithAxe, 2_000);
        assertEquals(2L, chopped.gains().get("wood"));
        assertEquals(29L, chopped.state().toolDurability().get("wood_axe"));
        assertEquals(2L, chopped.state().resources().get("wood"));
        assertFalse(chopped.gains().isEmpty());
    }
}
