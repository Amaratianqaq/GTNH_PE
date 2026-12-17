package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.MilestoneDef;
import com.gearbound.core.content.Requirement;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.10：荒野手作主线收束改为“冶炼炉 + 4 块青铜锭”，旧线保留但不再计入。
 */
class BronzeClosureTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void bronzeMilestoneRequiresSmelteryAndFourLifetimeBronzeIngotsInsteadOfLegacyWorkshop() {
        MilestoneDef milestone = catalog.findMilestone("bronze_age").orElseThrow();
        assertEquals("铸出第一炉青铜", milestone.name());
        assertEquals("bronze", milestone.advancesToAge());
        assertEquals(List.of(
                new Requirement.BuildingCount("smeltery", 1),
                new Requirement.LifetimeProduced("bronze_ingot", 4)), milestone.requirements());

        GameCommandException fresh = assertThrows(GameCommandException.class,
                () -> engine.claimMilestone(engine.newState(), "bronze_age"));
        assertEquals(GameCommandException.Code.NOT_READY, fresh.code());
        assertTrue(fresh.getMessage().contains("冶炼炉"));
        assertTrue(fresh.getMessage().contains("青铜锭"));

        GameState oldLine = TestGameStates.stock(engine.newState(),
                "bronze_ingot", 8, "stone", 16, "wood", 8);
        oldLine = engine.build(oldLine, "workshop");
        assertFalse(engine.isMilestoneComplete(oldLine, milestone),
                "建起旧线青铜工坊不应再完成荒野手作收束");
        GameState oldLineState = oldLine;
        GameCommandException legacyBlocked = assertThrows(GameCommandException.class,
                () -> engine.claimMilestone(oldLineState, "bronze_age"));
        assertEquals(GameCommandException.Code.NOT_READY, legacyBlocked.code());
        assertTrue(legacyBlocked.getMessage().contains("冶炼炉"));
    }

    @Test
    void newSmelteryLineProducesFourIngotsAndReachesBronzeAge() {
        GameState state = TestGameStates.stock(engine.newState(),
                "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        state = engine.build(state, "smeltery");
        state = TestGameStates.stock(state,
                "copper_ore", 3, "tin_ore", 1, "lava", 5, "clay_mold_ingot", 1);

        state = engine.setMachineRecipe(state, "smeltery#1", "melt_copper_ore");
        state = engine.advance(state, 12_000).state();
        state = engine.setMachineRecipe(state, "smeltery#1", "melt_tin_ore");
        state = engine.advance(state, 4_000).state();
        state = engine.setMachineRecipe(state, "smeltery#1", "alloy_bronze");
        state = engine.advance(state, 6_000).state();
        state = engine.setMachineRecipe(state, "smeltery#1", "cast_bronze_clay");
        AdvanceOutcome cast = engine.advance(state, 2_500);
        state = cast.state();

        assertEquals(4L, state.lifetimeProduced().get("bronze_ingot"));
        assertTrue(engine.isMilestoneComplete(state, catalog.findMilestone("bronze_age").orElseThrow()));
        GameState bronze = engine.claimMilestone(state, "bronze_age");
        assertEquals("bronze", bronze.ageId());
        assertTrue(bronze.claimedMilestones().contains("bronze_age"));
        assertTrue(catalog.isUnlocked("bronze", bronze.ageId()));
    }

    @Test
    void oldLineBuildingsAreExplicitlyMarkedLegacyAndStillExistInTheCatalog() {
        for (String id : List.of("kiln", "smelter", "workshop")) {
            assertTrue(catalog.findBuilding(id).orElseThrow().legacy(), id + " 应标记为旧线");
        }
        assertFalse(catalog.findBuilding("furnace").orElseThrow().legacy());
        assertFalse(catalog.findBuilding("coke_oven").orElseThrow().legacy());
        assertFalse(catalog.findBuilding("smeltery").orElseThrow().legacy());
        assertEquals("frontier", catalog.findBuilding("workshop").orElseThrow().requiredAge());
        assertTrue(catalog.findRecipe("charcoal").isPresent());
        assertTrue(catalog.findRecipe("smelt_copper").isPresent());
        assertTrue(catalog.findRecipe("bronze_plate").isPresent());
    }
}
