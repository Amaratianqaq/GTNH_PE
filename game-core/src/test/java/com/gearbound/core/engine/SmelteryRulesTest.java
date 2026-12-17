package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.8a：抽象冶炼炉入口上的熔化、合金、浇铸规则。
 * 熔岩是明确燃料输入，模具可以是消耗品或 reusableInputs，缺料/缺模具时不扣任何东西。
 */
class SmelteryRulesTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void copperAndTinMeltOneToOneAndAlloyIntoExactlyFourBronze() {
        assertEquals(Map.of("copper_ore", 1, "lava", 1),
                catalog.findRecipe("melt_copper_ore").orElseThrow().inputs());
        assertEquals(Map.of("molten_copper", 1),
                catalog.findRecipe("melt_copper_ore").orElseThrow().outputs());
        assertEquals(Map.of("molten_copper", 3, "molten_tin", 1, "lava", 1),
                catalog.findRecipe("alloy_bronze").orElseThrow().inputs());
        assertEquals(Map.of("molten_bronze", 4),
                catalog.findRecipe("alloy_bronze").orElseThrow().outputs());

        GameState state = TestGameStates.stock(engine.newState(), "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        state = engine.build(state, "smeltery");
        assertEquals(1L, engine.countBuildings(state, "smeltery"));
        assertEquals("melt_copper_ore", state.machines().getFirst().recipeId());
        state = TestGameStates.stock(state,
                "copper_ore", 3, "tin_ore", 1, "lava", 5, "stone_mold_ingot", 1);

        AdvanceOutcome copperMelt = engine.advance(state, 12_000);
        assertEquals(3L, copperMelt.gains().get("molten_copper"));
        assertEquals(0L, copperMelt.state().resources().getOrDefault("copper_ore", 0L));
        assertEquals(2L, copperMelt.state().resources().get("lava"));

        state = engine.setMachineRecipe(copperMelt.state(), "smeltery#1", "melt_tin_ore");
        AdvanceOutcome tinMelt = engine.advance(state, 4_000);
        assertEquals(1L, tinMelt.gains().get("molten_tin"));
        assertEquals(1L, tinMelt.state().resources().get("lava"));

        state = engine.setMachineRecipe(tinMelt.state(), "smeltery#1", "alloy_bronze");
        AdvanceOutcome alloy = engine.advance(state, 6_000);
        assertEquals(4L, alloy.gains().get("molten_bronze"));
        assertEquals(4L, alloy.state().resources().get("molten_bronze"));
        assertFalse(alloy.state().resources().containsKey("molten_copper"));
        assertFalse(alloy.state().resources().containsKey("molten_tin"));
        assertFalse(alloy.state().resources().containsKey("lava"));

        state = engine.setMachineRecipe(alloy.state(), "smeltery#1", "cast_bronze_stone");
        AdvanceOutcome cast = engine.advance(state, 2_500);
        assertEquals(4L, cast.gains().get("bronze_ingot"));
        assertEquals(4L, cast.state().resources().get("bronze_ingot"));
        assertEquals(1L, cast.state().resources().get("stone_mold_ingot"));
        assertEquals(0L, cast.state().resources().getOrDefault("molten_bronze", 0L));
    }

    @Test
    void clayMoldIsConsumedOnceAndStoneMoldIsReusable() {
        GameState state = TestGameStates.stock(engine.newState(), "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        state = engine.build(state, "smeltery");
        state = TestGameStates.stock(state, "molten_bronze", 8,
                "clay_mold_ingot", 1, "stone_mold_ingot", 1);
        state = engine.setMachineRecipe(state, "smeltery#1", "cast_bronze_clay");

        AdvanceOutcome clay = engine.advance(state, 2_500);
        assertEquals(4L, clay.gains().get("bronze_ingot"));
        assertEquals(4L, clay.state().resources().get("bronze_ingot"));
        assertEquals(4L, clay.state().resources().get("molten_bronze"));
        assertEquals(0L, clay.state().resources().getOrDefault("clay_mold_ingot", 0L));
        assertEquals(1L, clay.state().resources().get("stone_mold_ingot"));

        state = engine.setMachineRecipe(clay.state(), "smeltery#1", "cast_bronze_stone");
        AdvanceOutcome stone = engine.advance(state, 2_500);
        assertEquals(4L, stone.gains().get("bronze_ingot"));
        assertEquals(8L, stone.state().resources().get("bronze_ingot"));
        assertEquals(1L, stone.state().resources().get("stone_mold_ingot"));
        assertEquals(0L, stone.state().resources().getOrDefault("molten_bronze", 0L));

        AdvanceOutcome empty = engine.advance(stone.state(), 2_500);
        assertTrue(empty.gains().isEmpty());
        assertEquals(8L, empty.state().resources().get("bronze_ingot"));
        assertEquals(1L, empty.state().resources().get("stone_mold_ingot"));
    }

    @Test
    void missingLavaOrReusableMoldStopsTheWholeCycleWithoutConsumingInputs() {
        GameState state = TestGameStates.stock(engine.newState(), "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        state = engine.build(state, "smeltery");
        state = TestGameStates.stock(state, "molten_copper", 3, "molten_tin", 1);
        state = engine.setMachineRecipe(state, "smeltery#1", "alloy_bronze");

        AdvanceOutcome noLava = engine.advance(state, 6_000);
        assertTrue(noLava.gains().isEmpty());
        assertFalse(noLava.state().machines().getFirst().active());
        assertEquals(3L, noLava.state().resources().get("molten_copper"));
        assertEquals(1L, noLava.state().resources().get("molten_tin"));

        GameState fueled = TestGameStates.stock(noLava.state(), "lava", 1);
        AdvanceOutcome alloy = engine.advance(fueled, 6_000);
        assertEquals(4L, alloy.gains().get("molten_bronze"));
        assertEquals(0L, alloy.state().resources().getOrDefault("lava", 0L));

        GameState noMold = engine.setMachineRecipe(alloy.state(), "smeltery#1", "cast_bronze_stone");
        AdvanceOutcome blocked = engine.advance(noMold, 2_500);
        assertTrue(blocked.gains().isEmpty());
        assertFalse(blocked.state().machines().getFirst().active());
        assertEquals(4L, blocked.state().resources().get("molten_bronze"));

        GameState lowMetal = TestGameStates.stock(engine.newState(), "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        lowMetal = engine.build(lowMetal, "smeltery");
        lowMetal = TestGameStates.stock(lowMetal, "molten_bronze", 2, "clay_mold_ingot", 1);
        lowMetal = engine.setMachineRecipe(lowMetal, "smeltery#1", "cast_bronze_clay");
        AdvanceOutcome notEnoughMetal = engine.advance(lowMetal, 2_500);
        assertTrue(notEnoughMetal.gains().isEmpty());
        assertEquals(2L, notEnoughMetal.state().resources().get("molten_bronze"));
        assertEquals(1L, notEnoughMetal.state().resources().get("clay_mold_ingot"));

        GameState withMold = TestGameStates.stock(blocked.state(), "stone_mold_ingot", 1);
        AdvanceOutcome cast = engine.advance(withMold, 2_500);
        assertEquals(4L, cast.gains().get("bronze_ingot"));
        assertEquals(1L, cast.state().resources().get("stone_mold_ingot"));
    }

    @Test
    void lavaAndBothMoldsAreObtainableFromNormalContent() {
        GameState state = engine.selectAction(engine.newState(), "gather_lava");
        AdvanceOutcome lava = engine.advance(state, 8_000);
        assertEquals(1L, lava.gains().get("lava"));

        state = TestGameStates.stock(lava.state(), "planks", 4, "sticks", 4, "clay", 2, "stone", 3);
        state = engine.build(state, "workbench");
        state = engine.selectCrafting(state, "form_clay_mold");
        AdvanceOutcome clayMold = engine.advance(state, 1_200);
        assertEquals(1L, clayMold.gains().get("clay_mold_ingot"));
        assertEquals(0L, clayMold.state().resources().getOrDefault("clay", 0L));

        state = engine.selectCrafting(clayMold.state(), "carve_stone_mold");
        AdvanceOutcome stoneMold = engine.advance(state, 2_000);
        assertEquals(1L, stoneMold.gains().get("stone_mold_ingot"));
        assertEquals(1L, stoneMold.state().resources().get("stone_mold_ingot"));
        assertEquals(0L, stoneMold.state().resources().getOrDefault("stone", 0L));
        assertEquals(1L, stoneMold.state().resources().get("lava"));
    }
}
