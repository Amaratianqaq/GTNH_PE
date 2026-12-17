package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.ToolRequirement;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.9：六种铁制工具（锤/锉/锯/螺丝刀/扳手/剪）与工具条件的铁板、铁棒、基础零件。
 */
class IronToolGroupTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);
    private static final List<String> IRON_TOOL_IDS = List.of(
            "iron_hammer", "iron_file", "iron_saw", "iron_screwdriver", "iron_wrench", "iron_shears");

    @Test
    void allSixIronToolsAreCraftedAtTheBronzeAgeWorkbench() {
        GameState state = TestGameStates.withAge(engine.newState(), "bronze");
        state = TestGameStates.stock(state, "planks", 4, "sticks", 11, "iron_ingot", 10);
        state = engine.build(state, "workbench");

        String[][] crafts = {
                {"iron_hammer", "2500"},
                {"iron_file", "1800"},
                {"iron_saw", "2200"},
                {"iron_screwdriver", "1500"},
                {"iron_wrench", "2200"},
                {"iron_shears", "2000"},
        };
        for (String[] craft : crafts) {
            state = engine.selectCrafting(state, craft[0]);
            AdvanceOutcome outcome = engine.advance(state, Long.parseLong(craft[1]));
            assertEquals(1L, outcome.gains().get(craft[0]));
            state = outcome.state();
        }

        for (String toolId : IRON_TOOL_IDS) {
            assertEquals(128L, state.toolDurability().get(toolId));
            assertEquals(3, catalog.findTool(toolId).orElseThrow().tier());
            assertTrue(catalog.findTool(toolId).orElseThrow().repairCost().containsKey("iron_ingot"));
        }
        assertEquals(0L, state.resources().getOrDefault("iron_ingot", 0L));
        assertEquals(0L, state.resources().getOrDefault("sticks", 0L));
        assertEquals(0L, state.resources().getOrDefault("planks", 0L));

        for (String family : List.of("hammer", "file", "saw", "screwdriver", "wrench", "shears")) {
            assertTrue(catalog.craftingRecipes().stream()
                            .flatMap(recipe -> recipe.toolRequirements().stream())
                            .anyMatch(requirement -> requirement.family().equals(family)
                                    && requirement.minTier() == 3),
                    "工具类别 " + family + " 至少应作为一个配方条件出现");
        }
    }

    @Test
    void ironToolsGatePlatesRodsAndBasicPartRecipes() {
        Map<String, List<String>> expectedFamilies = Map.of(
                "hammer_iron_plate", List.of("hammer"),
                "file_iron_rod", List.of("file"),
                "saw_iron_gear", List.of("saw", "file"),
                "screw_iron_screw", List.of("screwdriver", "file"),
                "wrench_iron_frame", List.of("wrench", "hammer"),
                "shear_iron_wire", List.of("shears"));
        for (Map.Entry<String, List<String>> entry : expectedFamilies.entrySet()) {
            CraftingRecipeDef recipe = catalog.findCraftingRecipe(entry.getKey()).orElseThrow();
            assertEquals("workbench", recipe.stationId());
            assertEquals("bronze", recipe.requiredAge());
            assertEquals(Set.copyOf(entry.getValue()), recipe.toolRequirements().stream()
                    .map(ToolRequirement::family).collect(Collectors.toSet()));
            assertTrue(recipe.toolRequirements().stream().allMatch(requirement -> requirement.minTier() == 3));
        }
        assertEquals(Map.of("iron_ingot", 1), catalog.findCraftingRecipe("hammer_iron_plate").orElseThrow().inputs());
        assertEquals(Map.of("iron_plate", 1), catalog.findCraftingRecipe("hammer_iron_plate").orElseThrow().outputs());
        assertEquals(Map.of("iron_rod", 2), catalog.findCraftingRecipe("file_iron_rod").orElseThrow().outputs());
        assertEquals(Map.of("iron_gear", 1), catalog.findCraftingRecipe("saw_iron_gear").orElseThrow().outputs());
        assertEquals(Map.of("iron_screw", 2), catalog.findCraftingRecipe("screw_iron_screw").orElseThrow().outputs());
        assertEquals(Map.of("iron_frame", 1), catalog.findCraftingRecipe("wrench_iron_frame").orElseThrow().outputs());
        assertEquals(Map.of("iron_wire", 2), catalog.findCraftingRecipe("shear_iron_wire").orElseThrow().outputs());
    }

    @Test
    void missingOrBrokenIronToolsWaitWithoutConsumingInputs() {
        GameState state = TestGameStates.withAge(engine.newState(), "bronze");
        state = TestGameStates.stock(state, "planks", 4, "sticks", 4, "iron_plate", 2);
        state = engine.build(state, "workbench");
        state = engine.selectCrafting(state, "saw_iron_gear");

        AdvanceOutcome missingBoth = engine.advance(state, 4_000);
        assertTrue(missingBoth.gains().isEmpty());
        assertEquals(2L, missingBoth.state().resources().get("iron_plate"));
        assertEquals(0, missingBoth.state().craftingProgressMillis());

        GameState onlyFile = TestGameStates.withTool(missingBoth.state(), "iron_file", 128);
        AdvanceOutcome missingSaw = engine.advance(onlyFile, 4_000);
        assertTrue(missingSaw.gains().isEmpty());
        assertEquals(2L, missingSaw.state().resources().get("iron_plate"));
        assertEquals(128L, missingSaw.state().toolDurability().get("iron_file"));
        assertEquals(0, missingSaw.state().craftingProgressMillis());

        GameState both = TestGameStates.withTool(missingSaw.state(), "iron_saw", 128);
        AdvanceOutcome made = engine.advance(both, 4_000);
        assertEquals(1L, made.gains().get("iron_gear"));
        assertEquals(1L, made.state().resources().get("iron_gear"));
        assertEquals(1L, made.state().resources().get("iron_plate"));
        assertEquals(127L, made.state().toolDurability().get("iron_saw"));
        assertEquals(127L, made.state().toolDurability().get("iron_file"));

        GameState brokenSaw = TestGameStates.withTool(made.state(), "iron_saw", 0);
        AdvanceOutcome broken = engine.advance(brokenSaw, 4_000);
        assertTrue(broken.gains().isEmpty());
        assertEquals(1L, broken.state().resources().get("iron_plate"));
        assertEquals(127L, broken.state().toolDurability().get("iron_file"));
        assertFalse(broken.gains().containsKey("iron_gear"));
    }
}
