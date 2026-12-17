package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.OreSiteDef;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.7 勘探与矿点：保底铜/锡露头、探测器解锁的小矿/矿脉行动，
 * 以及可被 W 轨地图生成直接复用的 OreSiteDef 定义。
 */
class ProspectingTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void aFreshGameCanAlwaysGatherCopperAndTinAndOresitesMatchTheirActions() {
        GameState state = engine.selectAction(engine.newState(), "gather_copper");
        AdvanceOutcome copper = engine.advance(state, 5_000);
        assertEquals(1L, copper.gains().get("copper_ore"));

        state = engine.selectAction(copper.state(), "gather_tin");
        AdvanceOutcome tin = engine.advance(state, 6_000);
        assertEquals(1L, tin.gains().get("tin_ore"));
        assertEquals(1L, tin.state().resources().get("copper_ore"));

        assertEquals(6, catalog.oreSites().size());
        assertEquals(Set.of("outcrop", "small_ore", "vein"),
                Set.copyOf(catalog.oreSites().stream().map(OreSiteDef::siteType).toList()));
        OreSiteDef copperOutcrop = catalog.findOreSite("copper_outcrop").orElseThrow();
        OreSiteDef tinOutcrop = catalog.findOreSite("tin_outcrop").orElseThrow();
        assertTrue(copperOutcrop.guaranteedInStartingArea());
        assertTrue(tinOutcrop.guaranteedInStartingArea());
        assertEquals(0L, catalog.oreSites().stream()
                .filter(OreSiteDef::guaranteedInStartingArea)
                .filter(site -> !site.siteType().equals("outcrop"))
                .count());

        for (OreSiteDef site : catalog.oreSites()) {
            var action = catalog.findAction(site.harvestActionId()).orElseThrow();
            assertEquals(Map.of(site.resourceId(), site.yieldPerHarvest()), action.outputs());
            assertEquals(site.harvestDurationMillis(), action.durationMillis());
            assertEquals(site.toolRequirements(), action.toolRequirements());
            assertEquals(site.requiredAge(), action.requiredAge());
        }
    }

    @Test
    void detectorGatedProspectingWaitsThenProducesMoreOreFasterThanOutcrops() {
        GameState waiting = engine.selectAction(engine.newState(), "prospect_copper");
        AdvanceOutcome blocked = engine.advance(waiting, 3_500);
        assertTrue(blocked.gains().isEmpty());
        assertEquals(0, blocked.state().actionProgressMillis());
        assertTrue(blocked.state().toolDurability().isEmpty());

        GameState withDetector = TestGameStates.withTool(blocked.state(), "mineral_detector", 48);
        AdvanceOutcome copper = engine.advance(withDetector, 3_500);
        assertEquals(2L, copper.gains().get("copper_ore"));
        assertEquals(47L, copper.state().toolDurability().get("mineral_detector"));
        assertEquals(0, copper.state().actionProgressMillis());

        GameState tinAction = engine.selectAction(copper.state(), "prospect_tin");
        AdvanceOutcome tin = engine.advance(tinAction, 4_000);
        assertEquals(2L, tin.gains().get("tin_ore"));
        assertEquals(46L, tin.state().toolDurability().get("mineral_detector"));

        long manualCopper = catalog.findAction("gather_copper").orElseThrow().durationMillis();
        long detectorCopper = catalog.findAction("prospect_copper").orElseThrow().durationMillis();
        long manualTin = catalog.findAction("gather_tin").orElseThrow().durationMillis();
        long detectorTin = catalog.findAction("prospect_tin").orElseThrow().durationMillis();
        assertTrue(detectorCopper < manualCopper);
        assertTrue(detectorTin < manualTin);
        assertTrue(2.0 / detectorCopper > 1.0 / manualCopper);
        assertTrue(2.0 / detectorTin > 1.0 / manualTin);
    }

    @Test
    void richVeinActionsRequireBothDetectorAndPickaxeDurability() {
        GameState detectorOnly = TestGameStates.withTool(engine.newState(), "mineral_detector", 48);
        detectorOnly = engine.selectAction(detectorOnly, "vein_copper");
        AdvanceOutcome blocked = engine.advance(detectorOnly, 3_200);
        assertTrue(blocked.gains().isEmpty());
        assertEquals(48L, blocked.state().toolDurability().get("mineral_detector"));
        assertEquals(0, blocked.state().actionProgressMillis());

        GameState both = TestGameStates.withTool(blocked.state(), "wood_pickaxe", 30);
        AdvanceOutcome copper = engine.advance(both, 3_200);
        assertEquals(4L, copper.gains().get("copper_ore"));
        assertEquals(47L, copper.state().toolDurability().get("mineral_detector"));
        assertEquals(29L, copper.state().toolDurability().get("wood_pickaxe"));

        GameState tinAction = engine.selectAction(copper.state(), "vein_tin");
        AdvanceOutcome tin = engine.advance(tinAction, 3_800);
        assertEquals(3L, tin.gains().get("tin_ore"));
        assertEquals(46L, tin.state().toolDurability().get("mineral_detector"));
        assertEquals(28L, tin.state().toolDurability().get("wood_pickaxe"));
    }

    @Test
    void mineralDetectorCanBeCraftedAtTheWorkbenchAndRepairedWithCopperAndFlint() {
        GameState state = TestGameStates.stock(engine.newState(),
                "planks", 5, "sticks", 5, "flint", 1, "copper_ingot", 1);
        state = engine.build(state, "workbench");
        state = engine.selectCrafting(state, "mineral_detector");

        AdvanceOutcome crafted = engine.advance(state, 3_000);
        assertEquals(1L, crafted.gains().get("mineral_detector"));
        assertEquals(48L, crafted.state().toolDurability().get("mineral_detector"));
        assertTrue(crafted.state().resources().isEmpty());

        GameState damaged = TestGameStates.withTool(crafted.state(), "mineral_detector", 10);
        GameState stocked = TestGameStates.stock(damaged, "copper_ingot", 1, "flint", 1);
        GameState repaired = engine.repairTool(stocked, "mineral_detector");
        assertEquals(48L, repaired.toolDurability().get("mineral_detector"));
        assertEquals(0L, repaired.resources().getOrDefault("copper_ingot", 0L));
        assertEquals(0L, repaired.resources().getOrDefault("flint", 0L));
    }
}
