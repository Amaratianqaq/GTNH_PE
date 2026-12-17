package com.gearbound.core.balance;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.GatherActionDef;
import com.gearbound.core.content.RecipeDef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.12：把设计 §5.2 的机器链供给/需求、手工时间余量与金属单位守恒写成回归断言。
 */
class BalanceDesignConstraintsTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();

    private double gatherRate(String actionId, String resourceId) {
        GatherActionDef action = catalog.findAction(actionId).orElseThrow();
        return action.outputs().get(resourceId) * 60_000.0 / action.durationMillis();
    }

    private double machineOutputRate(String recipeId, String resourceId, double machines) {
        RecipeDef recipe = catalog.findRecipe(recipeId).orElseThrow();
        return machines * recipe.outputs().get(resourceId) * 60_000.0 / recipe.durationMillis();
    }

    private double machineDemandRate(String recipeId, String resourceId, double machines) {
        RecipeDef recipe = catalog.findRecipe(recipeId).orElseThrow();
        return machines * recipe.inputs().get(resourceId) * 60_000.0 / recipe.durationMillis();
    }

    @Test
    void keyMachineChainRatiosAndManualSwitchMarginHold() {
        // 工具已备时的矿点行动供给 vs 单台冶炼炉的熔化需求（个/分钟）。
        double copperSupply = gatherRate("vein_copper", "copper_ore");
        double copperDemand = machineDemandRate("melt_copper_ore", "copper_ore", 1);
        double tinSupply = gatherRate("vein_tin", "tin_ore");
        double tinDemand = machineDemandRate("melt_tin_ore", "tin_ore", 1);
        assertTrue(copperSupply >= 1.2 * copperDemand,
                "铜矿石供给/需求=" + copperSupply / copperDemand);
        assertTrue(tinSupply >= 1.2 * tinDemand,
                "锡矿石供给/需求=" + tinSupply / tinDemand);

        // 满建 2 台焦炉时的原木消耗，仍低于燧石斧的供给速率。
        double woodSupply = gatherRate("fell_with_flint_axe", "wood");
        double woodDemand = machineDemandRate("coke_wood", "wood", 2);
        assertTrue(woodSupply >= 1.2 * woodDemand, "原木供给/需求=" + woodSupply / woodDemand);

        // 2 台焦炉的木炭供给 vs 2 台粗炼炉炼铁的木炭需求。
        double charcoalSupply = machineOutputRate("coke_wood", "charcoal", 2);
        double charcoalDemand = machineDemandRate("smelt_iron", "charcoal", 2);
        assertTrue(charcoalSupply >= 1.2 * charcoalDemand,
                "木炭供给/需求=" + charcoalSupply / charcoalDemand);

        // 金属单位守恒：3 熔融铜 + 1 熔融锡 = 4 熔融青铜 = 4 青铜锭，没有隐藏翻倍。
        RecipeDef alloy = catalog.findRecipe("alloy_bronze").orElseThrow();
        RecipeDef cast = catalog.findRecipe("cast_bronze_clay").orElseThrow();
        assertEquals(4, alloy.outputs().get("molten_bronze"));
        assertEquals(3 + 1, alloy.inputs().get("molten_copper") + alloy.inputs().get("molten_tin"));
        assertEquals(alloy.outputs().get("molten_bronze"), cast.inputs().get("molten_bronze"));
        assertEquals(4, cast.outputs().get("bronze_ingot"));

        // 积极玩家的手工行动占用 ≤80%，留下 ≥20% 的切换余量。
        StoneAgeBalanceSimulator.Result active = new StoneAgeBalanceSimulator(
                ContentCatalog.steamAge(StoneAgeBalanceSimulator.TUNED_DURATION_SCALE_PERCENT))
                .runActiveToBronze();
        double manualShare = active.manualBusyMillis() / (double) active.elapsedMillis();
        assertTrue(manualShare >= 0.5 && manualShare <= 0.8,
                "手工行动占比应高但留 20% 切换余量，实际=" + manualShare);
    }
}
