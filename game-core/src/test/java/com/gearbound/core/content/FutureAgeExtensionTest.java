package com.gearbound.core.content;

import com.gearbound.core.engine.AdvanceOutcome;
import com.gearbound.core.engine.GameEngine;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 这项测试故意不改 GameEngine：只追加一个内容包，验证下一时代可以直接接入。
 */
class FutureAgeExtensionTest {

    @Test
    void anExtraPackCanAppendAnAgeBuildingRecipeAndMilestone() {
        ContentCatalog catalog = ContentCatalog.from("steam+electric/test",
                List.of(new SteamAgeContentPack(), new ElectricPack()));
        GameEngine engine = new GameEngine(catalog);

        GameState state = TestGameStates.withAge(engine.newState(), "steam");
        state = TestGameStates.withLifetime(state, "steam_core", 1);
        state = TestGameStates.stock(state, "bronze_ingot", 4);
        assertFalse(engine.availableRecipes(state, "electric_motor").stream()
                .anyMatch(recipe -> recipe.id().equals("generate_torque")));

        GameState electric = engine.claimMilestone(state, "electric_age");
        assertEquals("electric", electric.ageId());
        assertTrue(electric.claimedMilestones().contains("electric_age"));

        GameState built = engine.build(electric, "electric_motor");
        assertEquals("generate_torque", built.machines().getFirst().recipeId());
        AdvanceOutcome outcome = engine.advance(built, 2_000);
        assertEquals(1L, outcome.state().resources().get("torque"));
        assertEquals("electric", outcome.state().ageId());
    }

    private static final class ElectricPack implements ContentPack {

        @Override
        public void register(ContentCatalog.Builder b) {
            b.age(new AgeDef(3, "electric", "电力时代", "⚡", "测试用后续时代，仅用于验证扩展点。"));
            b.resource(new ResourceDef("torque", "扭矩", "🌀", "relic", "电动机输出的测试资源。"));
            b.building(new BuildingDef("electric_motor", "电动机", "⚙️",
                    "一台不依赖引擎改动的测试设备。",
                    "electric", 1, Map.of("bronze_ingot", 2)));
            b.recipe(new RecipeDef("generate_torque", "electric_motor", "输出扭矩",
                    "不需要输入，每两秒产出一份扭矩。",
                    "electric", 2_000, Map.of(), Map.of("torque", 1)));
            b.milestone(new MilestoneDef("electric_age", "合上电闸", "⚡",
                    "用一枚蒸汽核心作为下一时代的入场券。",
                    "steam", "electric",
                    List.of(new Requirement.LifetimeProduced("steam_core", 1))));
        }
    }
}
