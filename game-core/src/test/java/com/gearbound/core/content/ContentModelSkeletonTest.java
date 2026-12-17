package com.gearbound.core.content;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentModelSkeletonTest {

    @Test
    void aPackCanDeclareToolsStationsCraftingRecipesAndBlueprints() {
        ContentCatalog.Builder builder = ContentCatalog.builder("steam+skeleton/test");
        builder.add(new SteamAgeContentPack());
        builder.resource(new ResourceDef("test_gravel", "沙砾", "🪨", "raw", "测试用沙砾。"));
        builder.resource(new ResourceDef("test_flint", "燧石", "🔺", "raw", "测试用燧石。"));
        builder.tool(new ToolDef("test_wood_pickaxe", "木镐", "⛏️", "测试用木镐。", "pickaxe", 1, 30));
        builder.tool(new ToolDef("test_flint_pickaxe", "燧石镐", "⛏️", "测试用燧石镐。", "pickaxe", 2, 64));
        builder.building(new BuildingDef("test_workbench", "工作台", "🧰", "测试用制作站建筑。",
                "frontier", 1, Map.of("wood", 2)));
        builder.craftingStation(new CraftingStationDef("test_hands", "徒手制作", "✋",
                "不需要建筑的制作站。", "frontier", null));
        builder.craftingStation(new CraftingStationDef("test_workbench", "工作台制作", "🧰",
                "需要先建好工作台。", "frontier", "test_workbench"));
        builder.craftingRecipe(new CraftingRecipeDef("test_knap_flint", "test_hands", "打制燧石",
                "把沙砾打制成燧石。", "frontier", 1_200,
                Map.of("test_gravel", 1), Map.of("test_flint", 1)));
        builder.craftingRecipe(new CraftingRecipeDef("test_tool_recipe", "test_workbench", "测试配方",
                "需要燧石级镐的制作。", "frontier", 2_000,
                Map.of("wood", 1), Map.of("stone", 1), List.of(new ToolRequirement("pickaxe", 2))));
        builder.action(new GatherActionDef("test_tool_gather", "测试工具采集", "⛏️",
                "需要燧石级镐的采集行动。", "frontier", 1_500,
                Map.of("stone", 1), List.of(new ToolRequirement("pickaxe", 2))));
        builder.structureBlueprint(new StructureBlueprintDef("test_oven_blueprint", "测试焦炉蓝图", "🏭",
                "仅供内容模型测试。", "frontier", 3, 3,
                List.of("B B C", "B . B", "B B B"),
                Map.of("B", "tag:oven_brick", "C", "tag:oven_controller", ".", "air"),
                2, 0, true, true));
        builder.building(new BuildingDef("test_oven", "测试焦炉", "🏭", "引用蓝图元数据的测试设备。",
                "frontier", 1, Map.of("stone", 1), "test_oven_blueprint"));
        builder.milestone(new MilestoneDef("first_knapped_flint", "第一块燧石", "🔺",
                "由制作配方产出的燧石可用于里程碑。", "frontier", null,
                List.of(new Requirement.LifetimeProduced("test_flint", 1))));

        ContentCatalog catalog = builder.build();

        assertTrue(catalog.findTool("test_wood_pickaxe").isPresent());
        assertEquals("pickaxe", catalog.findTool("test_flint_pickaxe").orElseThrow().family());
        assertEquals("test_workbench", catalog.findCraftingStation("test_workbench").orElseThrow().requiredBuildingId());
        assertNull(catalog.findCraftingStation("test_hands").orElseThrow().requiredBuildingId());
        assertEquals(List.of("test_knap_flint"),
                catalog.craftingRecipesForStation("test_hands").stream().map(CraftingRecipeDef::id).toList());
        assertEquals(List.of(new ToolRequirement("pickaxe", 2)),
                catalog.findCraftingRecipe("test_tool_recipe").orElseThrow().toolRequirements());
        assertEquals(List.of(new ToolRequirement("pickaxe", 2)),
                catalog.findAction("test_tool_gather").orElseThrow().toolRequirements());
        assertEquals(3, catalog.findStructureBlueprint("test_oven_blueprint").orElseThrow().width());
        assertEquals("test_oven_blueprint", catalog.findBuilding("test_oven").orElseThrow().blueprintId());
        assertNull(catalog.findBuilding("kiln").orElseThrow().blueprintId());
        assertTrue(catalog.findMilestone("first_knapped_flint").isPresent(),
                "里程碑应能引用制作配方的产出");
    }

    @Test
    void builtInCatalogShipsTheStarterCraftingChain() {
        ContentCatalog catalog = ContentCatalog.steamAge();

        assertFalse(catalog.tools().isEmpty());
        assertTrue(catalog.findTool("wood_axe").isPresent());
        assertTrue(catalog.findTool("flint_pickaxe").isPresent());
        assertEquals("workbench", catalog.findCraftingStation("workbench").orElseThrow().requiredBuildingId());
        assertNull(catalog.findCraftingStation("hands").orElseThrow().requiredBuildingId());
        assertTrue(catalog.findCraftingRecipe("knap_flint").isPresent());
        assertTrue(catalog.findCraftingRecipe("flint_pickaxe").isPresent());
        assertTrue(catalog.findCraftingRecipe("torch").isPresent());
        assertTrue(catalog.findRecipe("coke_wood").isPresent());
        assertTrue(catalog.findRecipe("coke_coal").isPresent());
        StructureBlueprintDef blueprint = catalog.findStructureBlueprint("coke_oven_blueprint").orElseThrow();
        assertEquals(3, blueprint.width());
        assertEquals(3, blueprint.height());
        assertEquals(2, blueprint.controllerX());
        assertEquals(0, blueprint.controllerY());
        assertEquals(List.of("B B C", "B . B", "B B B"), blueprint.rows());
        assertEquals("tag:coke_oven_brick", blueprint.legend().get("B"));
        assertEquals("tag:coke_oven_controller", blueprint.legend().get("C"));
        assertEquals("air", blueprint.legend().get("."));
        assertTrue(blueprint.allowRotation());
        assertTrue(blueprint.allowWallSharing());
        assertEquals("coke_oven_blueprint", catalog.findBuilding("coke_oven").orElseThrow().blueprintId());
    }

    @Test
    void invalidSkeletonDefinitionsAreReportedTogether() {
        ContentCatalog.Builder builder = ContentCatalog.builder("broken-skeleton/test");
        builder.add(new SteamAgeContentPack());
        builder.tool(new ToolDef("bad_tool", "坏工具", "🔧", "测试错误。", "pickaxe", 0, 0));
        builder.tool(new ToolDef("bad_tool_cost", "坏修理成本工具", "🔧", "测试错误。",
                "pickaxe", 1, 1, Map.of("missing_repair", 1)));
        builder.action(new GatherActionDef("bad_tool_action", "坏工具行动", "⛏️",
                "测试错误。", "frontier", 1_000, Map.of("stone", 1),
                List.of(new ToolRequirement("no_such_family", 1))));
        builder.craftingStation(new CraftingStationDef("bad_station", "坏制作站", "🛠️",
                "引用不存在的建筑。", "frontier", "not_a_building"));
        builder.building(new BuildingDef("bad_oven", "坏烤箱", "🏭", "引用不存在的蓝图。",
                "frontier", 1, Map.of("stone", 1), "missing_blueprint"));
        builder.structureBlueprint(new StructureBlueprintDef("bad_blueprint", "坏蓝图", "🗺️",
                "用于汇总错误。", "frontier", 2, 2,
                List.of("A B", "A"),
                Map.of("A", "tag:a"), 5, 0, true, false));
        builder.craftingRecipe(new CraftingRecipeDef("bad_craft", "missing_station", "坏制作配方",
                "用于汇总错误。", "frontier", 0,
                Map.of(), Map.of("not_a_resource", 1),
                List.of(new ToolRequirement("unknown_family", 1),
                        new ToolRequirement("unknown_family", 2))));
        builder.craftingRecipe(new CraftingRecipeDef("bad_tool_outputs", "hands", "坏工具产出",
                "用于汇总错误。", "frontier", 1_000, Map.of("wood", 1), Map.of(),
                List.of(), List.of("no_such_tool", "no_such_tool")));
        builder.craftingRecipe(new CraftingRecipeDef("bad_empty_outputs", "hands", "无产出制作",
                "用于汇总错误。", "frontier", 1_000, Map.of("wood", 1), Map.of()));
        builder.oreSite(new OreSiteDef("bad_ore_site", "坏矿点", "🔺",
                "用于汇总错误。", "frontier", "not_a_resource", "lava", 0, 0,
                List.of(), true, "missing_action"));
        builder.oreSite(new OreSiteDef("bad_ore_site_mismatch", "不一致矿点", "🔺",
                "用于汇总错误。", "frontier", "stone", "small_ore", 5, 123,
                List.of(), false, "gather_copper"));
        builder.recipe(new RecipeDef("bad_reusable", "kiln", "坏可复用输入", "用于汇总错误。",
                "frontier", 1_000, Map.of("wood", 1), Map.of("charcoal", 1), Map.of("wood", 1)));

        ContentValidationException error = assertThrows(ContentValidationException.class, builder::build);
        String message = error.getMessage();

        assertTrue(message.contains("tier 必须大于 0"));
        assertTrue(message.contains("maxDurability 必须大于 0"));
        assertTrue(message.contains("repairCost 引用了未知资源：missing_repair"));
        assertTrue(message.contains("工具要求 no_such_family"));
        assertTrue(message.contains("引用了未知建筑：not_a_building"));
        assertTrue(message.contains("引用了未知结构蓝图：missing_blueprint"));
        assertTrue(message.contains("控制器坐标超出蓝图范围"));
        assertTrue(message.contains("第 2 行应有 2 个 token，实际为 1"));
        assertTrue(message.contains("引用了图例中不存在的 token：B"));
        assertTrue(message.contains("引用了未知制作站：missing_station"));
        assertTrue(message.contains("durationMillis 必须大于 0"));
        assertTrue(message.contains("inputs 至少需要一项"));
        assertTrue(message.contains("未知资源：not_a_resource"));
        assertTrue(message.contains("重复提出要求"));
        assertTrue(message.contains("没有工具定义可满足"));
        assertTrue(message.contains("toolOutputs 引用了未知工具：no_such_tool"));
        assertTrue(message.contains("toolOutputs 重复工具：no_such_tool"));
        assertTrue(message.contains("outputs 与 toolOutputs 至少需要一项"));
        assertTrue(message.contains("矿点 bad_ore_site 引用了未知资源：not_a_resource"));
        assertTrue(message.contains("siteType 必须是 outcrop、small_ore 或 vein"));
        assertTrue(message.contains("yieldPerHarvest 必须大于 0"));
        assertTrue(message.contains("harvestDurationMillis 必须大于 0"));
        assertTrue(message.contains("矿点 bad_ore_site 引用了未知采集行动：missing_action"));
        assertTrue(message.contains("矿点 bad_ore_site_mismatch 的周期与采集行动 gather_copper 不一致"));
        assertTrue(message.contains("矿点 bad_ore_site_mismatch 的产出与采集行动 gather_copper 不一致"));
        assertTrue(message.contains("配方 bad_reusable 的 reusableInputs 不能与 inputs 重叠：wood"));
    }
}
