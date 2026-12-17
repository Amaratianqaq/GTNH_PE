package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.StructureBlueprintDef;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.8b：3×3 基准冶炼炉蓝图元数据，以及黏土铸件模/青铜头部铸件。
 * 真实多方块摆放校验仍留给 W1.8。
 */
class SmelteryBlueprintTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void smelteryBlueprintDeclaresAllPortsAndIsReferencedByTheSmelteryBuilding() {
        StructureBlueprintDef blueprint = catalog.findStructureBlueprint("smeltery_blueprint").orElseThrow();
        assertEquals(3, blueprint.width());
        assertEquals(3, blueprint.height());
        assertEquals(List.of("B B C", "L . D", "T B B"), blueprint.rows());
        assertEquals(Map.of(
                "B", "tag:smeltery_brick",
                "C", "tag:smeltery_controller",
                "L", "tag:lava_tank",
                "D", "tag:smeltery_drain",
                "T", "tag:casting_table",
                ".", "air"), blueprint.legend());
        assertEquals(2, blueprint.controllerX());
        assertEquals(0, blueprint.controllerY());
        assertTrue(blueprint.allowRotation());
        assertFalse(blueprint.allowWallSharing());
        assertEquals("air", blueprint.legend().get(blueprint.rows().get(1).split("\\s+")[1]));
        assertEquals("smeltery_blueprint", catalog.findBuilding("smeltery").orElseThrow().blueprintId());
        assertEquals(2, catalog.structureBlueprints().size());
    }

    @Test
    void clayPartMoldsAreCraftedAtWorkbenchThenConsumedToCastBronzeHeads() {
        GameState moldState = TestGameStates.stock(engine.newState(),
                "planks", 4, "sticks", 4, "clay", 4);
        moldState = engine.build(moldState, "workbench");
        moldState = engine.selectCrafting(moldState, "form_clay_axe_mold");
        AdvanceOutcome axeMold = engine.advance(moldState, 1_200);
        assertEquals(1L, axeMold.gains().get("clay_mold_axe_head"));
        assertEquals(2L, axeMold.state().resources().get("clay"));

        moldState = engine.selectCrafting(axeMold.state(), "form_clay_pickaxe_mold");
        AdvanceOutcome pickaxeMold = engine.advance(moldState, 1_200);
        assertEquals(1L, pickaxeMold.gains().get("clay_mold_pickaxe_head"));
        assertEquals(0L, pickaxeMold.state().resources().getOrDefault("clay", 0L));
        assertEquals(1L, pickaxeMold.state().resources().get("clay_mold_axe_head"));

        GameState state = TestGameStates.stock(engine.newState(),
                "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        state = engine.build(state, "smeltery");
        state = TestGameStates.stock(state, "molten_bronze", 4,
                "clay_mold_axe_head", 1, "clay_mold_pickaxe_head", 1);
        state = engine.setMachineRecipe(state, "smeltery#1", "cast_bronze_axe_head");
        AdvanceOutcome axe = engine.advance(state, 1_800);
        assertEquals(1L, axe.gains().get("bronze_axe_head"));
        assertEquals(2L, axe.state().resources().get("molten_bronze"));
        assertEquals(0L, axe.state().resources().getOrDefault("clay_mold_axe_head", 0L));
        assertEquals(1L, axe.state().resources().get("clay_mold_pickaxe_head"));

        state = engine.setMachineRecipe(axe.state(), "smeltery#1", "cast_bronze_pickaxe_head");
        AdvanceOutcome pickaxe = engine.advance(state, 1_800);
        assertEquals(1L, pickaxe.gains().get("bronze_pickaxe_head"));
        assertEquals(1L, pickaxe.state().resources().get("bronze_pickaxe_head"));
        assertEquals(1L, pickaxe.state().resources().get("bronze_axe_head"));
        assertEquals(0L, pickaxe.state().resources().getOrDefault("molten_bronze", 0L));
        assertEquals(0L, pickaxe.state().resources().getOrDefault("clay_mold_pickaxe_head", 0L));
        assertTrue(catalog.findRecipe("cast_bronze_axe_head").isPresent());
        assertEquals(7, catalog.recipesForBuilding("smeltery").size());
    }
}
