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
        registerQuests(b);
        registerTools(b);
        registerCraftingStations(b);
        registerCraftingRecipes(b);
        registerStructureBlueprints(b);
        registerOreSites(b);
    }

    private static void registerAges(ContentCatalog.Builder b) {
        b.age(new AgeDef(0, "frontier", "荒野手作", "🏕️",
                "从原木与沙砾起步：打制工具、烧砖点炉、干馏勘探，并在冶炼炉中铸出第一炉青铜。"));
        b.age(new AgeDef(1, "bronze", "青铜时代", "⚒️",
                "青铜铸出第一批金属件，铁制工具让板材、棒材与零件不再只靠双手。向铁与蒸汽进发。"));
        b.age(new AgeDef(2, "steam", "蒸汽时代", "🚂",
                "锅炉吐出的白汽推动新机器。当前版本的目标时代，也是后续阶段的起点。"));
    }

    private static void registerResources(ContentCatalog.Builder b) {
        b.resource(new ResourceDef("wood", "原木", "🪵", "raw", "最基础的燃料与建材。"));
        b.resource(new ResourceDef("planks", "木板", "🟫", "part", "劈开原木得到的木板，工作台与工具的骨架。"));
        b.resource(new ResourceDef("sticks", "木棍", "🥢", "part", "削细的木棍，用于工具握柄与木制结构。"));
        b.resource(new ResourceDef("fiber", "植物纤维", "🌿", "raw", "割取的韧草纤维；扎制火把的引火材料。"));
        b.resource(new ResourceDef("gravel", "沙砾", "🪨", "raw", "河岸的松散沙砾；三捧沙砾可以打制一块燧石。"));
        b.resource(new ResourceDef("flint", "燧石", "🔺", "raw", "敲开沙砾拣出的坚硬碎片，第一套耐用工具的刃与尖。"));
        b.resource(new ResourceDef("sand", "沙", "🏖️", "raw", "河滩上细碎的沙，与黏土一起烧成砖。"));
        b.resource(new ResourceDef("clay", "黏土", "🟤", "raw", "河岸的灰褐色黏土；砌炉、制砖和做焦炉砖都离不开它。"));
        b.resource(new ResourceDef("stone", "石块", "🪨", "raw", "垒起窑炉与工坊的骨架。"));
        b.resource(new ResourceDef("copper_ore", "铜矿石", "🟠", "raw", "地表可见的铜矿露头，可直接拾取。"));
        b.resource(new ResourceDef("tin_ore", "锡矿石", "⚪", "raw", "与铜熔合，得到坚韧的青铜。"));
        b.resource(new ResourceDef("iron_ore", "铁矿石", "🧲", "raw", "深层矿脉中的铁矿石，需要青铜镐才能开采。"));
        b.resource(new ResourceDef("coal", "煤", "⬛", "raw", "浅层煤脉中的黑色燃料，焦炉可把煤炼成焦煤。"));
        b.resource(new ResourceDef("charcoal", "木炭", "⚫", "fuel", "由原木干馏而成，熔炉与锅炉的燃料。"));
        b.resource(new ResourceDef("coke", "焦煤", "◼️", "fuel", "煤在焦炉中干馏成的致密燃料，火力持久。"));
        b.resource(new ResourceDef("water", "清水", "💧", "fluid", "手压水井抽出的清水，锅炉的原料。"));
        b.resource(new ResourceDef("lava", "熔岩", "🌋", "fluid", "岩缝间流出的灼热熔岩；冶炼炉的燃料。"));
        b.resource(new ResourceDef("molten_copper", "熔融铜", "🟠", "fluid", "冶炼炉中熔化的铜，可合金成青铜。"));
        b.resource(new ResourceDef("molten_tin", "熔融锡", "⚪", "fluid", "冶炼炉中熔化的锡，与熔融铜按 3:1 合金成青铜。"));
        b.resource(new ResourceDef("molten_bronze", "熔融青铜", "🥉", "fluid", "3 份熔融铜与 1 份熔融锡合成 4 份熔融青铜，可浇铸成锭。"));
        b.resource(new ResourceDef("creosote", "杂酚油", "🛢️", "fluid", "焦炉干馏原木得到的副产物；与木棍、纤维扎成火把。"));
        b.resource(new ResourceDef("copper_ingot", "铜锭", "🟤", "metal", "冶炼后的铜，青铜的两种原料之一。"));
        b.resource(new ResourceDef("tin_ingot", "锡锭", "🔘", "metal", "熔点较低的灰白色金属锭。"));
        b.resource(new ResourceDef("bronze_ingot", "青铜锭", "🥉", "metal", "铜与锡的合金，青铜时代的骨架。"));
        b.resource(new ResourceDef("iron_ingot", "铁锭", "🔩", "metal", "比青铜更坚硬，也更难冶炼。"));
        b.resource(new ResourceDef("brick", "砖", "🧱", "part", "黏土与沙在熔炉里烧成的砖。"));
        b.resource(new ResourceDef("fire_brick", "焦炉砖", "🟥", "part", "掺入沙砾烧成的耐火砖，供焦炉使用。"));
        b.resource(new ResourceDef("torch", "火把", "🔥", "part", "杂酚油浸透的引火物，为后续夜间探索与照明准备的照明物资。"));
        b.resource(new ResourceDef("clay_mold_ingot", "黏土锭模", "🧱", "part", "手工捏制的黏土锭模；浇铸一次后就会碎裂。"));
        b.resource(new ResourceDef("stone_mold_ingot", "石质锭模", "🪨", "part", "凿出来的石质锭模；浇铸时需持有，但不会被消耗。"));
        b.resource(new ResourceDef("clay_mold_axe_head", "黏土斧头模", "🧱", "part", "捏成斧头形的黏土模具，浇铸一件青铜斧头后就会碎裂。"));
        b.resource(new ResourceDef("clay_mold_pickaxe_head", "黏土镐头模", "🧱", "part", "捏成镐头形的黏土模具，浇铸一件青铜镐头后就会碎裂。"));
        b.resource(new ResourceDef("bronze_axe_head", "青铜斧头", "🪓", "part", "青铜浇铸的斧头铸件，为后续工具装配预留。"));
        b.resource(new ResourceDef("bronze_pickaxe_head", "青铜镐头", "⛏️", "part", "青铜浇铸的镐头铸件，为后续工具装配预留。"));
        b.resource(new ResourceDef("iron_rod", "铁棒", "📏", "part", "铁锭锉成的棒材，铁螺丝与铁框架的原料。"));
        b.resource(new ResourceDef("iron_gear", "铁齿轮", "⚙️", "part", "铁板锯出的齿轮，后期机械的基础零件。"));
        b.resource(new ResourceDef("iron_screw", "铁螺丝", "🔩", "part", "铁棒攻出的螺丝，用于组装铁框架等零件。"));
        b.resource(new ResourceDef("iron_wire", "铁丝", "〰️", "part", "铁板剪成的细铁丝，后期线路与机构的基础材料。"));
        b.resource(new ResourceDef("iron_frame", "铁框架", "📐", "part", "铁棒与铁螺丝组装的框架，为后续机器零件预留。"));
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
        b.action(new GatherActionDef("gather_gravel", "挖取沙砾", "🪨",
                "在河岸挖取沙砾；三捧沙砾可以打制一块燧石。",
                "frontier", 2_500, counts("gravel", 1)));
        b.action(new GatherActionDef("gather_sand", "取沙", "🏖️",
                "在河滩上筛取细沙，烧制砖与焦炉砖的配料。",
                "frontier", 2_500, counts("sand", 1)));
        b.action(new GatherActionDef("gather_clay", "挖取黏土", "🟤",
                "在河岸挖取黏土，用来砌炉和烧砖。",
                "frontier", 3_000, counts("clay", 1)));
        b.action(new GatherActionDef("gather_fiber", "采集纤维", "🌿",
                "割取营地附近的韧草纤维，用来扎制火把。",
                "frontier", 2_000, counts("fiber", 1)));
        b.action(new GatherActionDef("gather_stone", "采石", "⛏️", "撬下裸露的岩块。",
                "frontier", 4_000, counts("stone", 1)));
        b.action(new GatherActionDef("gather_copper", "拾矿·铜", "🟠", "从地表矿露头中捡拾铜矿石。",
                "frontier", 5_000, counts("copper_ore", 1)));
        b.action(new GatherActionDef("gather_tin", "拾矿·锡", "⚪", "耐心淘找灰白色的锡石。",
                "frontier", 6_000, counts("tin_ore", 1)));
        b.action(new GatherActionDef("gather_coal", "采煤", "⬛",
                "用任意可用镐从浅层煤脉采下煤块；每次消耗 1 点镐耐久。",
                "frontier", 4_000, counts("coal", 1), List.of(new ToolRequirement("pickaxe", 1))));
        b.action(new GatherActionDef("gather_lava", "舀取熔岩", "🌋",
                "在岩缝的熔岩池边舀取一份熔岩；它是冶炼炉的燃料。",
                "frontier", 8_000, counts("lava", 1)));
        b.action(new GatherActionDef("chop_with_wood_axe", "斧伐林木", "🪓",
                "用任意可用斧砍伐，一次得到两块原木；每次消耗 1 点斧耐久。",
                "frontier", 2_000, counts("wood", 2), List.of(new ToolRequirement("axe", 1))));
        b.action(new GatherActionDef("fell_with_flint_axe", "燧石斧精伐", "🪓",
                "只有燧石级斧才能劈开的老树，一次得到三块原木。",
                "frontier", 1_800, counts("wood", 3), List.of(new ToolRequirement("axe", 2))));
        b.action(new GatherActionDef("mine_with_pickaxe", "镐采石料", "⛏️",
                "用任意可用镐撬下石块，一次得到两块；每次消耗 1 点镐耐久。",
                "frontier", 2_500, counts("stone", 2), List.of(new ToolRequirement("pickaxe", 1))));
        b.action(new GatherActionDef("quarry_with_flint_pickaxe", "燧石镐凿石", "⛏️",
                "燧石镐才能凿开的硬岩，一次得到三块石块。",
                "frontier", 1_800, counts("stone", 3), List.of(new ToolRequirement("pickaxe", 2))));
        b.action(new GatherActionDef("prospect_copper", "探测铜矿点", "🧭",
                "用矿物探测器找到富铜小矿：一次得到两块铜矿石，每次消耗 1 点探测器耐久。",
                "frontier", 3_500, counts("copper_ore", 2), List.of(new ToolRequirement("detector", 1))));
        b.action(new GatherActionDef("prospect_tin", "探测锡矿点", "🧭",
                "用矿物探测器找到富锡小矿：一次得到两块锡矿石，每次消耗 1 点探测器耐久。",
                "frontier", 4_000, counts("tin_ore", 2), List.of(new ToolRequirement("detector", 1))));
        b.action(new GatherActionDef("vein_copper", "开采富铜矿脉", "🟠",
                "按探测结果开采浅层铜矿脉：一次四块铜矿石；需要探测器与任意镐各消耗 1 点耐久。",
                "frontier", 3_200, counts("copper_ore", 4),
                List.of(new ToolRequirement("detector", 1), new ToolRequirement("pickaxe", 1))));
        b.action(new GatherActionDef("vein_tin", "开采富锡矿脉", "⚪",
                "按探测结果开采浅层锡矿脉：一次三块锡矿石；需要探测器与任意镐各消耗 1 点耐久。",
                "frontier", 3_800, counts("tin_ore", 3),
                List.of(new ToolRequirement("detector", 1), new ToolRequirement("pickaxe", 1))));
        b.action(new GatherActionDef("gather_iron", "开采·铁", "🧲", "用青铜镐开采深层铁矿。",
                "bronze", 8_000, counts("iron_ore", 1)));
    }

    private static void registerBuildings(ContentCatalog.Builder b) {
        b.building(new BuildingDef("workbench", "工作台", "🧰",
                "第一张稳固的手工台。建好后解锁木制与燧石工具，以及用斧劈制更多木板的配方。",
                "frontier", 1, counts("planks", 4, "sticks", 4)));
        b.building(new BuildingDef("furnace", "熔炉", "🔥",
                "用黏土与石块垒成的熔炉。先烧木材作燃料：熔炼铜、锡，也烧制砖与焦炉砖。",
                "frontier", 2, counts("stone", 8, "clay", 3)));
        b.building(new BuildingDef("mortar", "研钵", "🪨",
                "石与燧石凿成的研钵，比徒手打制更省沙砾：两份沙砾就能研出一块燧石。",
                "frontier", 1, counts("stone", 2, "flint", 1)));
        b.building(new BuildingDef("coke_oven", "焦炉", "🧱",
                "3×3 空心焦炉。把原木干馏成木炭并收集杂酚油，也可把煤炼成焦煤；当前以抽象设备与蓝图元数据运行，尚不要求真实摆放。",
                "frontier", 2, counts("fire_brick", 8, "stone", 8), "coke_oven_blueprint"));
        b.building(new BuildingDef("smeltery", "冶炼炉", "🌋",
                "3×3 基准冶炼炉的抽象设备入口。每份熔岩支持一次熔化或合金：铜锡矿石不翻倍，3 份熔融铜 + 1 份熔融锡 → 4 份熔融青铜，再用锭模或铸件模浇铸；蓝图元数据已备，真实多方块摆放校验尚未开放。",
                "frontier", 1, counts("brick", 8, "fire_brick", 4, "copper_ingot", 2), "smeltery_blueprint"));
        b.building(new BuildingDef("kiln", "炭窑", "🔥",
                "旧线：把原木闷烧成木炭；新主线可用焦炉干馏替代。",
                "frontier", 2, counts("stone", 12, "wood", 8), null, true));
        b.building(new BuildingDef("smelter", "粗炼炉", "🏭",
                "旧线：以木炭为燃料冶炼铜、锡、铁并熔合青铜；新主线请用熔炉与冶炼炉。",
                "frontier", 2, counts("stone", 24, "wood", 12, "charcoal", 4), null, true));
        b.building(new BuildingDef("workshop", "青铜工坊", "⚒️",
                "旧线：把金属锭加工成板材、齿轮与管道。为旧存档保留的简化产线，不再作为进入青铜时代的要求。",
                "frontier", 2, counts("bronze_ingot", 8, "stone", 16, "wood", 8), null, true));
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

        b.recipe(new RecipeDef("furnace_copper", "furnace", "木火炼铜",
                "两块铜矿石配一根原木作燃料，炼成一块铜锭。",
                "frontier", 5_000, counts("copper_ore", 2, "wood", 1), counts("copper_ingot", 1)));
        b.recipe(new RecipeDef("furnace_tin", "furnace", "木火炼锡",
                "两块锡矿石配一根原木作燃料，炼成一块锡锭。",
                "frontier", 5_000, counts("tin_ore", 2, "wood", 1), counts("tin_ingot", 1)));
        b.recipe(new RecipeDef("furnace_brick", "furnace", "烧制砖",
                "两份黏土与一份沙，用一根原木作燃料，烧成两块砖。",
                "frontier", 3_000, counts("clay", 2, "sand", 1, "wood", 1), counts("brick", 2)));
        b.recipe(new RecipeDef("furnace_fire_brick", "furnace", "烧制焦炉砖",
                "两份黏土、一份沙和一份沙砾，用一根原木作燃料，烧成一块耐火砖。",
                "frontier", 4_000, counts("clay", 2, "sand", 1, "gravel", 1, "wood", 1), counts("fire_brick", 1)));
        b.recipe(new RecipeDef("grind_flint", "mortar", "研磨燧石",
                "把两份沙砾放进研钵研磨成一块燧石；徒手打制需要三份沙砾。",
                "frontier", 1_500, counts("gravel", 2), counts("flint", 1)));
        b.recipe(new RecipeDef("coke_wood", "coke_oven", "干馏原木",
                "四根原木在焦炉中干馏成三块木炭，并收集一份杂酚油。",
                "frontier", 6_000, counts("wood", 4), counts("charcoal", 3, "creosote", 1)));
        b.recipe(new RecipeDef("coke_coal", "coke_oven", "炼焦煤",
                "两块煤在焦炉中炼成一块焦煤。",
                "frontier", 6_000, counts("coal", 2), counts("coke", 1)));
        b.recipe(new RecipeDef("melt_copper_ore", "smeltery", "熔化铜矿石",
                "一份铜矿石加一份熔岩，熔成一份熔融铜；不额外增加金属量。",
                "frontier", 4_000, counts("copper_ore", 1, "lava", 1), counts("molten_copper", 1)));
        b.recipe(new RecipeDef("melt_tin_ore", "smeltery", "熔化锡矿石",
                "一份锡矿石加一份熔岩，熔成一份熔融锡；同样不翻倍。",
                "frontier", 4_000, counts("tin_ore", 1, "lava", 1), counts("molten_tin", 1)));
        b.recipe(new RecipeDef("alloy_bronze", "smeltery", "合金青铜",
                "三份熔融铜、一份熔融锡和一份熔岩，合成四份熔融青铜；金属单位守恒。",
                "frontier", 6_000, counts("molten_copper", 3, "molten_tin", 1, "lava", 1),
                counts("molten_bronze", 4)));
        b.recipe(new RecipeDef("cast_bronze_clay", "smeltery", "浇铸青铜锭（黏土模）",
                "四份熔融青铜注入黏土锭模，得到四块青铜锭；黏土模一次性消耗。",
                "frontier", 2_500, counts("molten_bronze", 4, "clay_mold_ingot", 1),
                counts("bronze_ingot", 4)));
        b.recipe(new RecipeDef("cast_bronze_stone", "smeltery", "浇铸青铜锭（石模）",
                "四份熔融青铜注入石质锭模，得到四块青铜锭；模具只是持有，不会被消耗。",
                "frontier", 2_500, counts("molten_bronze", 4), counts("bronze_ingot", 4),
                counts("stone_mold_ingot", 1)));
        b.recipe(new RecipeDef("cast_bronze_axe_head", "smeltery", "浇铸青铜斧头",
                "两份熔融青铜注入黏土斧头模，铸成一件青铜斧头；黏土模一次性消耗。",
                "frontier", 1_800, counts("molten_bronze", 2, "clay_mold_axe_head", 1),
                counts("bronze_axe_head", 1)));
        b.recipe(new RecipeDef("cast_bronze_pickaxe_head", "smeltery", "浇铸青铜镐头",
                "两份熔融青铜注入黏土镐头模，铸成一件青铜镐头；黏土模一次性消耗。",
                "frontier", 1_800, counts("molten_bronze", 2, "clay_mold_pickaxe_head", 1),
                counts("bronze_pickaxe_head", 1)));
    }

    private static void registerMilestones(ContentCatalog.Builder b) {
        b.milestone(new MilestoneDef("bronze_age", "铸出第一炉青铜", "🥉",
                "建起冶炼炉并铸出四块青铜锭，完成荒野手作的收束，翻开青铜篇。",
                "frontier", "bronze",
                List.of(new Requirement.BuildingCount("smeltery", 1),
                        new Requirement.LifetimeProduced("bronze_ingot", 4))));
        b.milestone(new MilestoneDef("steam_age", "点燃蒸汽篇", "🚂",
                "组装第一台蒸汽机，正式跨入蒸汽时代。",
                "bronze", "steam",
                List.of(new Requirement.BuildingCount("steam_engine", 1))));
        b.milestone(new MilestoneDef("first_steam_core", "第一枚蒸汽核心", "🌟",
                "为当前版本画上句号，也为下一段工业旅程留下接口。",
                "steam", null,
                List.of(new Requirement.LifetimeProduced("steam_core", 1))));
    }

    private static void registerQuests(ContentCatalog.Builder b) {
        b.quest(new QuestDef("q_first_wood", "先动起手来", "🪓",
                "从徒手伐木开始。累计拿到 3 根原木，再把它们劈成木板，为工作台与第一把工具做准备。",
                "frontier", true, 10,
                List.of(new Requirement.LifetimeProduced("wood", 3)),
                counts("planks", 2)));
        b.quest(new QuestDef("q_workbench", "搭起工作台", "🧰",
                "用 4 块木板与 4 根木棍搭起工作台。它是手工制作、工具与后续石模的起点。",
                "frontier", true, 20,
                List.of(new Requirement.BuildingCount("workbench", 1)),
                counts("sticks", 2)));
        b.quest(new QuestDef("q_first_furnace", "点起第一座熔炉", "🔥",
                "用石块与黏土砌一座熔炉。用原木作燃料，它能把铜锡矿石炼成锭，也能烧砖与焦炉砖。",
                "frontier", true, 30,
                List.of(new Requirement.BuildingCount("furnace", 1)),
                counts("wood", 4)));
        b.quest(new QuestDef("q_coke_oven", "砌起焦炉", "🧱",
                "把焦炉砖与石块砌成 3×3 焦炉。干馏原木可得到木炭与杂酚油，煤也能炼成焦煤。",
                "frontier", true, 40,
                List.of(new Requirement.BuildingCount("coke_oven", 1)),
                counts("coal", 2)));
        b.quest(new QuestDef("q_smeltery", "建起冶炼炉", "🌋",
                "用砖、焦炉砖与铜锭建起冶炼炉。舀取熔岩后，就能把铜锡矿石熔成熔融金属并合金成熔融青铜。",
                "frontier", true, 50,
                List.of(new Requirement.BuildingCount("smeltery", 1)),
                counts("lava", 2)));
        b.quest(new QuestDef("q_bronze", "铸出第一炉青铜", "🥉",
                "用冶炼炉累计铸出 4 块青铜锭。完成它后，到时代里程碑领取「铸出第一炉青铜」，翻开青铜时代。",
                "frontier", true, 60,
                List.of(new Requirement.LifetimeProduced("bronze_ingot", 4)),
                counts("bronze_plate", 1)));
        b.quest(new QuestDef("q_optional_mortar", "可选：凿一只研钵", "🪨",
                "用石块与燧石做研钵，把沙砾打成燧石的效率从 3:1 提升到 2:1。",
                "frontier", false, 110,
                List.of(new Requirement.BuildingCount("mortar", 1)),
                counts("gravel", 4)));
        b.quest(new QuestDef("q_optional_gravel", "可选：多备一把沙砾", "🪨",
                "累计挖取 20 把沙砾。沙砾既能打制燧石，也是焦炉砖的原料。",
                "frontier", false, 120,
                List.of(new Requirement.LifetimeProduced("gravel", 20)),
                counts("flint", 2)));
        b.quest(new QuestDef("q_optional_torch", "可选：点亮营地", "🔥",
                "用杂酚油、木棍与植物纤维扎出 2 根火把，为之后的夜间探索备好照明。",
                "frontier", false, 130,
                List.of(new Requirement.LifetimeProduced("torch", 2)),
                counts("creosote", 1)));
        b.quest(new QuestDef("q_optional_bronze_cast", "可选：试铸青铜斧头", "🪓",
                "用 2 份熔融青铜与黏土斧头模铸出 1 件青铜斧头，体验锭模之外的部件浇铸。",
                "frontier", false, 140,
                List.of(new Requirement.LifetimeProduced("bronze_axe_head", 1)),
                counts("bronze_ingot", 1)));
        b.quest(new QuestDef("q_optional_iron_gear", "可选：锯一只铁齿轮", "⚙️",
                "青铜时代用铁锯与铁锉把铁板加工成一只铁齿轮，为后续机器零件练手。",
                "bronze", false, 150,
                List.of(new Requirement.LifetimeProduced("iron_gear", 1)),
                counts("iron_plate", 1)));
    }

    private static void registerTools(ContentCatalog.Builder b) {
        b.tool(new ToolDef("wood_axe", "木斧", "🪓",
                "木板与木棍捆成的入门斧。可执行斧伐行动，也能劈出更多木板；耐久较低。",
                "axe", 1, 30, counts("planks", 1)));
        b.tool(new ToolDef("wood_pickaxe", "木镐", "⛏️",
                "木制镐头足以撬动浅层石料，比徒手省力得多。",
                "pickaxe", 1, 30, counts("planks", 1)));
        b.tool(new ToolDef("flint_axe", "燧石斧", "🪓",
                "燧石刃更锋利也更耐用，可执行燧石级伐木；修理需要木板与燧石。",
                "axe", 2, 64, counts("planks", 1, "flint", 1)));
        b.tool(new ToolDef("flint_pickaxe", "燧石镐", "⛏️",
                "燧石镐能凿下更硬的岩层，是炉火阶段之前最可靠的采石工具。",
                "pickaxe", 2, 64, counts("planks", 1, "flint", 1)));
        b.tool(new ToolDef("mineral_detector", "矿物探测器", "🧭",
                "铜锭、燧石与木棍做成的探矿针。拿在手里可探测小矿与浅层矿脉，每次采集消耗 1 点耐久。",
                "detector", 1, 48, counts("copper_ingot", 1, "flint", 1)));
        b.tool(new ToolDef("iron_hammer", "铁锤", "🔨",
                "铁制工具组的第一把锤。锤锻铁板与组装铁框架时作为条件，每次使用消耗 1 点耐久。",
                "hammer", 3, 128, counts("iron_ingot", 1)));
        b.tool(new ToolDef("iron_file", "铁锉", "🪚",
                "锉制铁棒，也参与铁齿轮与铁螺丝的加工；每次使用消耗 1 点耐久。",
                "file", 3, 128, counts("iron_ingot", 1)));
        b.tool(new ToolDef("iron_saw", "铁锯", "🪚",
                "锯制铁齿轮的专用手锯；每次使用消耗 1 点耐久。",
                "saw", 3, 128, counts("iron_ingot", 1)));
        b.tool(new ToolDef("iron_screwdriver", "铁螺丝刀", "🪛",
                "攻制铁螺丝用的螺丝刀；每次使用消耗 1 点耐久。",
                "screwdriver", 3, 128, counts("iron_ingot", 1)));
        b.tool(new ToolDef("iron_wrench", "铁扳手", "🔧",
                "组装铁框架时夹紧螺丝与铁棒的扳手；每次使用消耗 1 点耐久。",
                "wrench", 3, 128, counts("iron_ingot", 1)));
        b.tool(new ToolDef("iron_shears", "铁剪", "✂️",
                "把铁板剪成铁丝的剪线钳；每次使用消耗 1 点耐久。",
                "shears", 3, 128, counts("iron_ingot", 1)));
    }

    private static void registerCraftingStations(ContentCatalog.Builder b) {
        b.craftingStation(new CraftingStationDef("hands", "徒手制作", "✋",
                "不需要建筑：劈木板、削木棍、打制燧石都在这里完成。",
                "frontier", null));
        b.craftingStation(new CraftingStationDef("workbench", "工作台制作", "🧰",
                "建成工作台后解锁木制与燧石工具，以及更高效的劈板工艺。",
                "frontier", "workbench"));
    }

    private static void registerCraftingRecipes(ContentCatalog.Builder b) {
        b.craftingRecipe(new CraftingRecipeDef("split_planks", "hands", "劈制木板",
                "把一块原木劈成两块木板。", "frontier", 1_000,
                counts("wood", 1), counts("planks", 2)));
        b.craftingRecipe(new CraftingRecipeDef("whittle_sticks", "hands", "削制木棍",
                "把一块木板削成两根木棍。", "frontier", 800,
                counts("planks", 1), counts("sticks", 2)));
        b.craftingRecipe(new CraftingRecipeDef("knap_flint", "hands", "打制燧石",
                "三捧沙砾敲拣出一块可用的燧石；日后研钵会改善这个比例。", "frontier", 1_200,
                counts("gravel", 3), counts("flint", 1)));
        b.craftingRecipe(new CraftingRecipeDef("wood_axe", "workbench", "制作木斧",
                "两块木板与两根木棍做成的入门斧。", "frontier", 2_000,
                counts("planks", 2, "sticks", 2), counts(), List.of(), List.of("wood_axe")));
        b.craftingRecipe(new CraftingRecipeDef("wood_pickaxe", "workbench", "制作木镐",
                "两块木板与两根木棍做成的入门镐。", "frontier", 2_200,
                counts("planks", 2, "sticks", 2), counts(), List.of(), List.of("wood_pickaxe")));
        b.craftingRecipe(new CraftingRecipeDef("flint_axe", "workbench", "制作燧石斧",
                "两块燧石嵌入木柄，做成第一把耐用斧。", "frontier", 2_500,
                counts("planks", 2, "sticks", 2, "flint", 2), counts(), List.of(), List.of("flint_axe")));
        b.craftingRecipe(new CraftingRecipeDef("flint_pickaxe", "workbench", "制作燧石镐",
                "两块燧石嵌入木柄，做成第一把耐用镐。", "frontier", 2_800,
                counts("planks", 2, "sticks", 2, "flint", 2), counts(), List.of(), List.of("flint_pickaxe")));
        b.craftingRecipe(new CraftingRecipeDef("axe_split_planks", "workbench", "斧劈木板",
                "用任意可用斧把一块原木劈成四块木板，只需 0.7 秒；徒手劈板则是 1 秒得两块。", "frontier", 700,
                counts("wood", 1), counts("planks", 4), List.of(new ToolRequirement("axe", 1))));
        b.craftingRecipe(new CraftingRecipeDef("torch", "workbench", "扎制火把",
                "一份杂酚油、一根木棍与一份植物纤维扎成两根火把。", "frontier", 800,
                counts("creosote", 1, "sticks", 1, "fiber", 1), counts("torch", 2)));
        b.craftingRecipe(new CraftingRecipeDef("mineral_detector", "workbench", "制作矿物探测器",
                "木板、木棍、燧石与一块铜锭做成探矿针；解锁铜锡的小矿与浅层矿脉行动。", "frontier", 3_000,
                counts("planks", 1, "sticks", 1, "flint", 1, "copper_ingot", 1),
                counts(), List.of(), List.of("mineral_detector")));
        b.craftingRecipe(new CraftingRecipeDef("form_clay_mold", "workbench", "捏制黏土锭模",
                "两份黏土压成一只一次性的锭模。", "frontier", 1_200,
                counts("clay", 2), counts("clay_mold_ingot", 1)));
        b.craftingRecipe(new CraftingRecipeDef("carve_stone_mold", "workbench", "凿制石质锭模",
                "三块石块凿成可反复使用的石质锭模。", "frontier", 2_000,
                counts("stone", 3), counts("stone_mold_ingot", 1)));
        b.craftingRecipe(new CraftingRecipeDef("form_clay_axe_mold", "workbench", "捏制黏土斧头模",
                "两份黏土捏成一件一次性斧头铸模。", "frontier", 1_200,
                counts("clay", 2), counts("clay_mold_axe_head", 1)));
        b.craftingRecipe(new CraftingRecipeDef("form_clay_pickaxe_mold", "workbench", "捏制黏土镐头模",
                "两份黏土捏成一件一次性镐头铸模。", "frontier", 1_200,
                counts("clay", 2), counts("clay_mold_pickaxe_head", 1)));
        b.craftingRecipe(new CraftingRecipeDef("iron_hammer", "workbench", "制作铁锤",
                "两块铁锭与两根木棍装配成铁锤。", "bronze", 2_500,
                counts("iron_ingot", 2, "sticks", 2), counts(), List.of(), List.of("iron_hammer")));
        b.craftingRecipe(new CraftingRecipeDef("iron_file", "workbench", "制作铁锉",
                "一块铁锭与一根木棍做成铁锉。", "bronze", 1_800,
                counts("iron_ingot", 1, "sticks", 1), counts(), List.of(), List.of("iron_file")));
        b.craftingRecipe(new CraftingRecipeDef("iron_saw", "workbench", "制作铁锯",
                "两块铁锭与一根木棍做成铁锯。", "bronze", 2_200,
                counts("iron_ingot", 2, "sticks", 1), counts(), List.of(), List.of("iron_saw")));
        b.craftingRecipe(new CraftingRecipeDef("iron_screwdriver", "workbench", "制作铁螺丝刀",
                "一块铁锭与一根木棍做成铁螺丝刀。", "bronze", 1_500,
                counts("iron_ingot", 1, "sticks", 1), counts(), List.of(), List.of("iron_screwdriver")));
        b.craftingRecipe(new CraftingRecipeDef("iron_wrench", "workbench", "制作铁扳手",
                "两块铁锭与一根木棍做成铁扳手。", "bronze", 2_200,
                counts("iron_ingot", 2, "sticks", 1), counts(), List.of(), List.of("iron_wrench")));
        b.craftingRecipe(new CraftingRecipeDef("iron_shears", "workbench", "制作铁剪",
                "两块铁锭与一根木棍做成铁剪。", "bronze", 2_000,
                counts("iron_ingot", 2, "sticks", 1), counts(), List.of(), List.of("iron_shears")));
        b.craftingRecipe(new CraftingRecipeDef("hammer_iron_plate", "workbench", "锤锻铁板",
                "用铁锤把铁锭锻成铁板；需要铁锤并消耗 1 点耐久。", "bronze", 3_000,
                counts("iron_ingot", 1), counts("iron_plate", 1),
                List.of(new ToolRequirement("hammer", 3))));
        b.craftingRecipe(new CraftingRecipeDef("file_iron_rod", "workbench", "锉制铁棒",
                "用铁锉把铁锭锉成两根铁棒；需要铁锉。", "bronze", 2_000,
                counts("iron_ingot", 1), counts("iron_rod", 2),
                List.of(new ToolRequirement("file", 3))));
        b.craftingRecipe(new CraftingRecipeDef("saw_iron_gear", "workbench", "锯制铁齿轮",
                "用铁锯与铁锉把铁板加工成铁齿轮。", "bronze", 4_000,
                counts("iron_plate", 1), counts("iron_gear", 1),
                List.of(new ToolRequirement("saw", 3), new ToolRequirement("file", 3))));
        b.craftingRecipe(new CraftingRecipeDef("screw_iron_screw", "workbench", "攻制铁螺丝",
                "用铁螺丝刀与铁锉把铁棒加工成铁螺丝。", "bronze", 1_600,
                counts("iron_rod", 1), counts("iron_screw", 2),
                List.of(new ToolRequirement("screwdriver", 3), new ToolRequirement("file", 3))));
        b.craftingRecipe(new CraftingRecipeDef("wrench_iron_frame", "workbench", "组装铁框架",
                "用铁扳手固定，再用铁锤敲紧两根铁棒与一颗铁螺丝，做成铁框架。", "bronze", 3_000,
                counts("iron_rod", 2, "iron_screw", 1), counts("iron_frame", 1),
                List.of(new ToolRequirement("wrench", 3), new ToolRequirement("hammer", 3))));
        b.craftingRecipe(new CraftingRecipeDef("shear_iron_wire", "workbench", "剪制铁丝",
                "用铁剪把铁板剪成两根铁丝。", "bronze", 2_000,
                counts("iron_plate", 1), counts("iron_wire", 2),
                List.of(new ToolRequirement("shears", 3))));
    }

    private static void registerStructureBlueprints(ContentCatalog.Builder b) {
        b.structureBlueprint(new StructureBlueprintDef("coke_oven_blueprint", "焦炉蓝图", "🧱",
                "3×3 空心焦炉接口：外圈八格炉体，中心留空，右上前角为控制器；允许旋转并预留给后续共墙。",
                "frontier", 3, 3,
                List.of("B B C", "B . B", "B B B"),
                Map.of("B", "tag:coke_oven_brick", "C", "tag:coke_oven_controller", ".", "air"),
                2, 0, true, true));
        b.structureBlueprint(new StructureBlueprintDef("smeltery_blueprint", "冶炼炉蓝图", "🌋",
                "3×3 基准冶炼炉：外圈依次包含炉体、控制器、熔岩容器、排液口与浇注台，中心留空（1×1 内腔）；控制器在右上前角，允许旋转，不允许共墙。",
                "frontier", 3, 3,
                List.of("B B C", "L . D", "T B B"),
                Map.of(
                        "B", "tag:smeltery_brick",
                        "C", "tag:smeltery_controller",
                        "L", "tag:lava_tank",
                        "D", "tag:smeltery_drain",
                        "T", "tag:casting_table",
                        ".", "air"),
                2, 0, true, false));
    }

    private static void registerOreSites(ContentCatalog.Builder b) {
        b.oreSite(new OreSiteDef("copper_outcrop", "铜矿露头", "🟠",
                "地表可见、能直接拾取的铜矿露头；出生区至少保证一处。",
                "frontier", "copper_ore", "outcrop", 1, 5_000,
                List.of(), true, "gather_copper"));
        b.oreSite(new OreSiteDef("tin_outcrop", "锡矿露头", "⚪",
                "地表可见、能直接拾取的锡矿露头；出生区至少保证一处。",
                "frontier", "tin_ore", "outcrop", 1, 6_000,
                List.of(), true, "gather_tin"));
        b.oreSite(new OreSiteDef("copper_small_ore", "富铜小矿", "🟠",
                "用矿物探测器锁定的富铜小矿，比露头更快产出两块铜矿石。",
                "frontier", "copper_ore", "small_ore", 2, 3_500,
                List.of(new ToolRequirement("detector", 1)), false, "prospect_copper"));
        b.oreSite(new OreSiteDef("tin_small_ore", "富锡小矿", "⚪",
                "用矿物探测器锁定的富锡小矿，比露头更快产出两块锡矿石。",
                "frontier", "tin_ore", "small_ore", 2, 4_000,
                List.of(new ToolRequirement("detector", 1)), false, "prospect_tin"));
        b.oreSite(new OreSiteDef("copper_vein", "浅层铜矿脉", "🟠",
                "需要探测器与任意镐开采的浅层铜矿脉，一次得到四块铜矿石。",
                "frontier", "copper_ore", "vein", 4, 3_200,
                List.of(new ToolRequirement("detector", 1), new ToolRequirement("pickaxe", 1)),
                false, "vein_copper"));
        b.oreSite(new OreSiteDef("tin_vein", "浅层锡矿脉", "⚪",
                "需要探测器与任意镐开采的浅层锡矿脉，一次得到三块锡矿石。",
                "frontier", "tin_ore", "vein", 3, 3_800,
                List.of(new ToolRequirement("detector", 1), new ToolRequirement("pickaxe", 1)),
                false, "vein_tin"));
    }

    private static Map<String, Integer> counts(Object... pairs) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(result);
    }
}
