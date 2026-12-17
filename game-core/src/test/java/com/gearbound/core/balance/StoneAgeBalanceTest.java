package com.gearbound.core.balance;

import com.gearbound.core.content.ContentCatalog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.12：用真实 GameEngine 推进的平衡基准。报告数字从 Result 读取，不手填时间。
 */
class StoneAgeBalanceTest {

    @Test
    void activeStrategyMeetsFirstRoundEnvelopeAndIsReproducible() {
        ContentCatalog base = ContentCatalog.steamAge();
        ContentCatalog tuned = ContentCatalog.steamAge(StoneAgeBalanceSimulator.TUNED_DURATION_SCALE_PERCENT);
        assertEquals(3_000, base.findAction("gather_wood").orElseThrow().durationMillis());
        assertEquals(16_500, tuned.findAction("gather_wood").orElseThrow().durationMillis());
        assertEquals(5_000, base.findRecipe("furnace_copper").orElseThrow().durationMillis());
        assertEquals(27_500, tuned.findRecipe("furnace_copper").orElseThrow().durationMillis());
        assertEquals(base.resources().size(), tuned.resources().size());
        assertEquals(base.quests().size(), tuned.quests().size());

        StoneAgeBalanceSimulator simulator =
                new StoneAgeBalanceSimulator(tuned);
        StoneAgeBalanceSimulator.Result result;
        try {
            result = simulator.runActiveToBronze();
        } catch (RuntimeException error) {
            System.out.println(simulator.traceText());
            throw error;
        }
        System.out.println(result.toText());
        assertEquals("bronze", result.ageId());
        assertTrue(result.events().containsKey("bronze_ingot"));
        assertTrue(result.events().containsKey("bronze_age"));
        assertTrue(result.events().containsKey("workbench"));
        assertTrue(result.events().containsKey("iron_toolkit"));
        assertTrue(result.minutes() >= 45.0 && result.minutes() <= 70.0,
                "完整首通（含铁工具组）应在 45–70 分钟，实际=" + result.minutes());
        assertTrue(minutes(result.events().get("workbench")) <= 2.0);
        assertTrue(minutes(result.events().get("flint_pickaxe")) <= 6.0);
        assertTrue(minutes(result.events().get("mortar")) <= 10.0);
        assertTrue(minutes(result.events().get("coke_oven")) <= 16.0 * 1.25);
        assertTrue(minutes(result.events().get("torch")) <= 21.0 * 1.25);
        assertTrue(minutes(result.events().get("detector")) <= 28.0 * 1.25);
        assertTrue(minutes(result.events().get("smeltery")) <= 40.0 * 1.25);
        assertTrue(minutes(result.events().get("bronze_age")) >= 45.0 * 0.75);
        assertTrue(minutes(result.events().get("iron_toolkit")) >= 55.0
                && minutes(result.events().get("iron_toolkit")) <= 70.0);
        assertTrue(result.longestAdvanceMillis() <= 180_000, "最长单次推进等待应 ≤ 3 分钟");
        assertTrue(result.minOpenGoals() >= 2, "任意时刻至少 2 个可见未领取任务/里程碑目标");

        StoneAgeBalanceSimulator.Result again =
                new StoneAgeBalanceSimulator(tuned).runActiveToBronze();
        assertEquals(result, again, "同输入下报告应完全可复现");
    }

    @Test
    void idleStrategyFinishesWithinEightHourOfflineCap() {
        StoneAgeBalanceSimulator simulator = new StoneAgeBalanceSimulator(
                ContentCatalog.steamAge(StoneAgeBalanceSimulator.TUNED_DURATION_SCALE_PERCENT));
        StoneAgeBalanceSimulator.Result result = simulator.runIdleToToolkit();
        System.out.println(result.toText());
        assertEquals("bronze", result.ageId());
        assertTrue(result.events().containsKey("iron_toolkit"));
        assertTrue(result.idleWaitMillis() > 0);
        assertTrue(result.elapsedMillis() <= 8 * 3_600_000L, "放置策略应在 8 小时离线上限内走完");
    }

    @Test
    void specialistWhoSkipsAllToolsStillReachesBronzeWithoutDeadlock() {
        StoneAgeBalanceSimulator simulator = new StoneAgeBalanceSimulator(
                ContentCatalog.steamAge(StoneAgeBalanceSimulator.TUNED_DURATION_SCALE_PERCENT));
        StoneAgeBalanceSimulator.Result result = simulator.runSpecialistNoToolsToBronze();
        System.out.println(result.toText());
        assertEquals("bronze", result.ageId());
        assertTrue(result.events().containsKey("bronze_age"));
        assertFalse(result.events().containsKey("wood_axe"));
        assertFalse(result.events().containsKey("flint_pickaxe"));
        assertFalse(result.events().containsKey("detector"));
        assertFalse(result.events().containsKey("coke_oven"));
        assertTrue(result.elapsedMillis() <= 8 * 3_600_000L);
    }

    private static double minutes(long millis) {
        return millis / 60_000.0;
    }
}
