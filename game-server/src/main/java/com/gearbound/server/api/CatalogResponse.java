package com.gearbound.server.api;

import com.gearbound.core.content.AgeDef;
import com.gearbound.core.content.BuildingDef;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.CraftingRecipeDef;
import com.gearbound.core.content.CraftingStationDef;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.MilestoneDef;
import com.gearbound.core.content.OreSiteDef;
import com.gearbound.core.content.QuestDef;
import com.gearbound.core.content.RecipeDef;
import com.gearbound.core.content.ResourceDef;
import com.gearbound.core.content.StructureBlueprintDef;
import com.gearbound.core.content.ToolDef;
import com.gearbound.server.config.GameProperties;
import com.gearbound.server.persistence.SaveGame;

import java.util.List;

/**
 * 前端渲染所需的全部内容定义。界面只按照这些数据渲染，不为某个时代写死布局。
 */
public record CatalogResponse(
        String contentVersion,
        int saveSchemaVersion,
        long tickMillis,
        long offlineCapSeconds,
        long offlineReportThresholdSeconds,
        String initialAgeId,
        List<AgeDef> ages,
        List<ResourceDef> resources,
        List<GatherActionDef> actions,
        List<BuildingDef> buildings,
        List<RecipeDef> recipes,
        List<MilestoneDef> milestones,
        List<ToolDef> tools,
        List<CraftingStationDef> craftingStations,
        List<CraftingRecipeDef> craftingRecipes,
        List<StructureBlueprintDef> structureBlueprints,
        List<OreSiteDef> oreSites,
        List<QuestDef> quests
) {

    public static CatalogResponse from(ContentCatalog catalog, GameProperties properties) {
        return new CatalogResponse(
                catalog.contentVersion(),
                SaveGame.CURRENT_SCHEMA_VERSION,
                properties.tickMillis(),
                properties.offlineCapSeconds(),
                properties.offlineReportThresholdSeconds(),
                catalog.initialAgeId(),
                catalog.ages(),
                catalog.resources(),
                catalog.actions(),
                catalog.buildings(),
                catalog.recipes(),
                catalog.milestones(),
                catalog.tools(),
                catalog.craftingStations(),
                catalog.craftingRecipes(),
                catalog.structureBlueprints(),
                catalog.oreSites(),
                catalog.quests()
        );
    }
}
