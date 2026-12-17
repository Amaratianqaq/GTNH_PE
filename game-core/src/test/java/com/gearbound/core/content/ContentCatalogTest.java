package com.gearbound.core.content;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCatalogTest {

    @Test
    void builtInPackCoversFrontierToSteam() {
        ContentCatalog catalog = ContentCatalog.steamAge();

        assertEquals(List.of("frontier", "bronze", "steam"),
                catalog.ages().stream().map(AgeDef::id).toList());
        assertEquals(19, catalog.actions().size());
        assertEquals(12, catalog.buildings().size());
        assertEquals(28, catalog.recipes().size());
        assertEquals(45, catalog.resources().size());
        assertEquals(3, catalog.milestones().size());
        assertEquals(11, catalog.tools().size());
        assertEquals(2, catalog.craftingStations().size());
        assertEquals(26, catalog.craftingRecipes().size());
        assertEquals(2, catalog.structureBlueprints().size());
        assertEquals(6, catalog.oreSites().size());
        assertEquals(11, catalog.quests().size());
        assertEquals(6, catalog.quests().stream().filter(QuestDef::main).count());
        assertEquals(5, catalog.quests().stream().filter(quest -> !quest.main()).count());
        assertEquals("frontier", catalog.initialAgeId());
        assertEquals("bronze", catalog.ages().get(1).id());
        assertTrue(catalog.isUnlocked("frontier", "steam"));
        assertTrue(!catalog.isUnlocked("steam", "bronze"));
    }

    @Test
    void builderReportsBrokenReferencesWithContext() {
        ContentCatalog.Builder builder = ContentCatalog.builder("broken");
        builder.add(new SteamAgeContentPack());
        builder.recipe(new RecipeDef("bad_recipe", "kiln", "坏配方", "测试错误汇总。", "frontier", 0,
                Map.of("missing_input", 1), Map.of()));

        ContentValidationException error = assertThrows(ContentValidationException.class, builder::build);

        assertTrue(error.getMessage().contains("durationMillis 必须大于 0"));
        assertTrue(error.getMessage().contains("未知资源：missing_input"));
        assertTrue(error.getMessage().contains("outputs 至少需要一项"));
    }

    @Test
    void duplicateIdsAreRejected() {
        ContentCatalog.Builder builder = ContentCatalog.builder("duplicate");
        builder.add(new SteamAgeContentPack());
        builder.resource(new ResourceDef("wood", "重复原木", "🪵", "raw", "重复定义"));

        ContentValidationException error = assertThrows(ContentValidationException.class, builder::build);

        assertTrue(error.getMessage().contains("资源 id 重复：wood"));
    }
}
