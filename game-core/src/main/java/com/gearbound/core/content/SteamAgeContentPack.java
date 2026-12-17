package com.gearbound.core.content;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 当前版本的内置内容：荒野手作 → 青铜时代 → 蒸汽时代。
 *
 * <p>这里只有数据，没有规则分支。后续时代可以另写一个 ContentPack 叠加到同一个目录中。</p>
 */
public final class SteamAgeContentPack implements ContentPack {

    @Override
    public void register(ContentCatalog.Builder b) {
        registerAges(b);
        registerResources(b);
        registerActions(b);
        registerBuildings(b);
        registerRecipes(b);
        registerMilestones(b);
    }

    private static void registerAges(ContentCatalog.Builder b) {
        b.age(new AgeDef(0, "frontier", "荒野手作", "🏕️",
                "以双手换取第一把炭火，把零散的矿石炼成可以使用的金属。"));
        b.age(new AgeDef(1, "bronze", "青铜时代", "⚒️",
                "青铜零件让生产第一次成为机器的事。向更深处的铁与蒸汽进发。"));
        b.age(new AgeDef(2, "steam", "蒸汽时代", "🚂",
                "锅炉吐出的白汽推动新机器。当前版本的目标时代，也是后续阶段的起点。"));
    }

    private static void registerResources(ContentCatalog.Builder b) {
        b.resource(new ResourceDef("wood", "原木", "🪵", "raw", "最基础的燃料与建材。"));
        b.resource(new ResourceDef("stone", "石块", "🪨", "raw", "垒起窑炉与工坊的骨架。"));
        b.resource(new ResourceDef("copper_ore", "铜矿石", "🟠", "raw", "地表可见的铜矿露头，可直接拾取。"));
        b.resource(new ResourceDef("tin_ore", "锡矿石", "⚪", "raw", "与铜熔合，得到坚韧的青铜。"));
        b.resource(new ResourceDef("iron_ore", "铁矿石", "🧲", "raw", "深层矿脉中的铁矿石，需要青铜镐才能开采。"));
        b.resource(new ResourceDef("charcoal", "木炭", "⚫", "fuel", "由原木干馏而成，熔炉与锅炉的燃料。"));
        b.resource(new ResourceDef("water", "清水", "💧", "fluid", "手压水井抽出的清水，锅炉的原料。"));
        b.resource(new ResourceDef("copper_ingot", "铜锭", "🟤", "metal", "冶炼后的铜，青铜的两种原料之一。"));
        b.resource(new ResourceDef("tin_ingot", "锡锭", "🔘", "metal", "熔点较低的灰白色金属锭。"));
        b.resource(new ResourceDef("bronze_ingot", "青铜锭", "🥉", "metal", "铜与锡的合金，青铜时代的骨架。"));
        b.resource(new ResourceDef("iron_ingot", "铁锭", "🔩", "metal", "比青铜更坚硬，也更难冶炼。"));
        b.resource(new ResourceDef("bronze_plate", "青铜板", "🟫", "part", "可用于制造齿轮、管路与锅炉的板材。"));
        b.resource(new ResourceDef("bronze_gear", "青铜齿轮", "⚙️", "part", "由青铜板切削而成，传递动力。"));
        b.resource(new ResourceDef("bronze_pipe", "青铜管", "🪈", "part", "卷入蒸汽与压力的金属管道。"));
        b.resource(new ResourceDef("iron_plate", "铁板", "⬜", "part", "蒸汽机与核心需要的坚固板材。"));
        b.resource(new ResourceDef("steam", "蒸汽", "☁️", "fluid", "锅炉烧出的工作介质，会被蒸汽设备消耗。"));
        b.resource(new ResourceDef("steam_core", "蒸汽核心", "🌟", "relic",
                "当前版本的终极造物；也是连接未来时代的战利品。"));
    }

    private static void registerActions(ContentCatalog.Builder b) {
        b.action(new GatherActionDef("gather_wood", "伐木", "🪓", "在营地边缘砍伐树木。",
                "frontier", 3_000, counts("wood", 1)));
        b.action(new GatherActionDef("gather_stone", "采石", "⛏️", "撬下裸露的岩块。",
                "frontier", 4_000, counts("stone", 1)));
        b.action(new GatherActionDef("gather_copper", "拾矿·铜", "🟠", "从地表矿露头中捡拾铜矿石。",
                "frontier", 5_000, counts("copper_ore", 1)));
        b.action(new GatherActionDef("gather_tin", "拾矿·锡", "⚪", "耐心淘找灰白色的锡石。",
                "frontier", 6_000, counts("tin_ore", 1)));
        b.action(new GatherActionDef("gather_iron", "开采·铁", "🧲", "用青铜镐开采深层铁矿。",
                "bronze", 8_000, counts("iron_ore", 1)));
    }

    private static void registerBuildings(ContentCatalog.Builder b) {
        b.building(new BuildingDef("kiln", "炭窑", "🔥",
                "把原木闷烧成木炭。第一批炉火从这里开始。",
                "frontier", 2, counts("stone", 12, "wood", 8)));
        b.building(new BuildingDef("smelter", "粗炼炉", "🏭",
                "以木炭为燃料，冶炼铜、锡、铁，并熔合青铜。",
                "frontier", 2, counts("stone", 24, "wood", 12, "charcoal", 4)));
        b.building(new BuildingDef("workshop", "青铜工坊", "⚒️",
                "把金属锭加工成板材、齿轮与管道；建成它即可确认进入青铜时代。",
                "frontier", 2, counts("bronze_ingot", 8, "stone", 16, "wood", 8)));
        b.building(new BuildingDef("water_well", "手压水井", "💧",
                "不需要人工照看，持续抽出清水。",
                "frontier", 1, counts("stone", 10, "wood", 6)));
        b.building(new BuildingDef("steam_boiler", "蒸汽锅炉", "♨️",
                "烧掉木炭加热清水，把蒸汽送入每一台蒸汽设备。",
                "bronze", 2, counts("bronze_plate", 6, "bronze_pipe", 2, "bronze_gear", 2)));
        b.building(new BuildingDef("steam_forge", "蒸汽锻锤", "🔨",
                "以蒸汽驱动重锤，更快地锻打板材，也能组装蒸汽核心。",
                "bronze", 2, counts("bronze_plate", 8, "bronze_gear", 3, "bronze_pipe", 2)));
        b.building(new BuildingDef("steam_engine", "蒸汽机", "🚂",
                "把锅炉、管路与齿轮装成一台真正的原动机。建成后即可推进到蒸汽时代。",
                "bronze", 1, counts("iron_plate", 4, "bronze_gear", 2, "bronze_pipe", 3, "steam", 4)));
    }

    private static void registerRecipes(ContentCatalog.Builder b) {
        b.recipe(new RecipeDef("charcoal", "kiln", "烧制木炭",
                "两根原木在窑中闷烧成一块木炭。",
                "frontier", 4_000, counts("wood", 2), counts("charcoal", 1)));

        b.recipe(new RecipeDef("smelt_copper", "smelter", "冶炼铜锭",
                "铜矿石在木炭火中脱去杂质。",
                "frontier", 6_000, counts("copper_ore", 2, "charcoal", 1), counts("copper_ingot", 1)));
        b.recipe(new RecipeDef("smelt_tin", "smelter", "冶炼锡锭",
                "锡矿石在木炭火中熔成灰白色的锡锭。",
                "frontier", 6_000, counts("tin_ore", 2, "charcoal", 1), counts("tin_ingot", 1)));
        b.recipe(new RecipeDef("smelt_bronze", "smelter", "熔合青铜",
                "三份铜配一份锡，一次得到四块青铜锭。",
                "frontier", 10_000, counts("copper_ingot", 3, "tin_ingot", 1, "charcoal", 1),
                counts("bronze_ingot", 4)));
        b.recipe(new RecipeDef("smelt_iron", "smelter", "冶炼铁锭",
                "铁矿石需要更久的火候才能熔成铁锭。",
                "bronze", 8_000, counts("iron_ore", 2, "charcoal", 1), counts("iron_ingot", 1)));

        b.recipe(new RecipeDef("bronze_plate", "workshop", "锻打青铜板",
                "把一块青铜锭锻成板材。",
                "frontier", 4_000, counts("bronze_ingot", 1), counts("bronze_plate", 1)));
        b.recipe(new RecipeDef("bronze_gear", "workshop", "切削青铜齿轮",
                "在青铜板上切出齿形。",
                "frontier", 5_000, counts("bronze_plate", 1), counts("bronze_gear", 1)));
        b.recipe(new RecipeDef("bronze_pipe", "workshop", "卷制青铜管",
                "将一块青铜锭卷成一根管道。",
                "frontier", 5_000, counts("bronze_ingot", 1), counts("bronze_pipe", 1)));
        b.recipe(new RecipeDef("iron_plate", "workshop", "锻打铁板",
                "一锤一锤把铁锭锻成铁板。",
                "bronze", 4_000, counts("iron_ingot", 1), counts("iron_plate", 1)));

        b.recipe(new RecipeDef("draw_water", "water_well", "抽取清水",
                "压动手柄，井水就会持续流出。",
                "frontier", 2_000, counts(), counts("water", 1)));

        b.recipe(new RecipeDef("boil_steam", "steam_boiler", "烧出蒸汽",
                "一块木炭配一份清水，烧出两份蒸汽。",
                "bronze", 3_000, counts("charcoal", 1, "water", 1), counts("steam", 2)));

        b.recipe(new RecipeDef("steam_bronze_plate", "steam_forge", "蒸汽锻打青铜板",
                "一块青铜锭在蒸汽锤下变成两块板材。",
                "bronze", 3_000, counts("bronze_ingot", 1, "steam", 1), counts("bronze_plate", 2)));
        b.recipe(new RecipeDef("steam_iron_plate", "steam_forge", "蒸汽锻打铁板",
                "一块铁锭在蒸汽锤下变成两块铁板。",
                "bronze", 3_000, counts("iron_ingot", 1, "steam", 1), counts("iron_plate", 2)));
        b.recipe(new RecipeDef("steam_core", "steam_forge", "组装蒸汽核心",
                "当前版本的终极目标：把铁板、齿轮与蒸汽封进一枚核心。",
                "steam", 8_000,
                counts("iron_plate", 2, "bronze_gear", 1, "steam", 2), counts("steam_core", 1)));
    }

    private static void registerMilestones(ContentCatalog.Builder b) {
        b.milestone(new MilestoneDef("bronze_age", "翻开青铜篇", "🥉",
                "建起第一座青铜工坊，让金属加工不再只靠双手。",
                "frontier", "bronze",
                List.of(new Requirement.BuildingCount("workshop", 1))));
        b.milestone(new MilestoneDef("steam_age", "点燃蒸汽篇", "🚂",
                "组装第一台蒸汽机，正式跨入蒸汽时代。",
                "bronze", "steam",
                List.of(new Requirement.BuildingCount("steam_engine", 1))));
        b.milestone(new MilestoneDef("first_steam_core", "第一枚蒸汽核心", "🌟",
                "为当前版本画上句号，也为下一段工业旅程留下接口。",
                "steam", null,
                List.of(new Requirement.LifetimeProduced("steam_core", 1))));
    }

    private static Map<String, Integer> counts(Object... pairs) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(result);
    }
}
