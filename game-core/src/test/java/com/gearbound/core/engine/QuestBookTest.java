package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.content.ContentValidationException;
import com.gearbound.core.content.QuestDef;
import com.gearbound.core.content.Requirement;
import com.gearbound.core.content.SteamAgeContentPack;
import com.gearbound.core.model.GameState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.11：轻量任务书、一次奖励、不可重复领取、下一步提示与数据扩展。
 */
class QuestBookTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void builtInQuestBookHasMainChainAndOptionalTasks() {
        assertEquals(11, catalog.quests().size());
        assertEquals(6, catalog.quests().stream().filter(QuestDef::main).count());
        assertEquals(5, catalog.quests().stream().filter(quest -> !quest.main()).count());
        assertEquals("q_first_wood", engine.nextMainQuest(engine.newState()).orElseThrow().id());
        for (QuestDef quest : catalog.quests()) {
            assertFalse(quest.rewards().isEmpty(), quest.id() + " 应有一次性奖励");
            assertTrue(quest.rewards().keySet().stream().allMatch(id -> catalog.findResource(id).isPresent()),
                    quest.id() + " 的奖励资源应存在");
        }
        QuestDef ironGear = catalog.findQuest("q_optional_iron_gear").orElseThrow();
        assertFalse(engine.isQuestAvailable(engine.newState(), ironGear));
        assertTrue(engine.isQuestAvailable(TestGameStates.withAge(engine.newState(), "bronze"), ironGear));
    }

    @Test
    void atLeastTwoQuestsCanBeInProgressAndNextMainQuestMovesAfterClaim() {
        GameState fresh = engine.newState();
        QuestDef first = catalog.findQuest("q_first_wood").orElseThrow();
        QuestDef second = catalog.findQuest("q_workbench").orElseThrow();
        assertTrue(engine.isQuestAvailable(fresh, first));
        assertTrue(engine.isQuestAvailable(fresh, second));
        assertFalse(engine.isQuestComplete(fresh, first));
        assertFalse(engine.isQuestComplete(fresh, second));

        GameState withWood = TestGameStates.stock(fresh, "wood", 3);
        assertTrue(engine.isQuestComplete(withWood, first));
        assertFalse(engine.isQuestComplete(withWood, second));
        assertEquals("q_first_wood", engine.nextMainQuest(withWood).orElseThrow().id());

        GameState claimed = engine.claimQuest(withWood, "q_first_wood");
        assertEquals(2L, claimed.resources().get("planks"));
        assertEquals(2L, claimed.lifetimeProduced().get("planks"));
        assertEquals(Set.of("q_first_wood"), claimed.claimedQuests());
        assertEquals("q_workbench", engine.nextMainQuest(claimed).orElseThrow().id());

        GameCommandException duplicate = assertThrows(GameCommandException.class,
                () -> engine.claimQuest(claimed, "q_first_wood"));
        assertEquals(GameCommandException.Code.ALREADY_CLAIMED, duplicate.code());
        assertEquals(2L, claimed.resources().get("planks"));
    }

    @Test
    void optionalQuestRewardIsGrantedOnceAndUnmetOrLockedTasksWait() {
        GameState fresh = engine.newState();
        GameCommandException unmet = assertThrows(GameCommandException.class,
                () -> engine.claimQuest(fresh, "q_optional_mortar"));
        assertEquals(GameCommandException.Code.NOT_READY, unmet.code());
        assertTrue(unmet.getMessage().contains("研钵"));
        assertTrue(fresh.claimedQuests().isEmpty());
        assertFalse(fresh.resources().containsKey("gravel"));

        GameState built = engine.build(TestGameStates.stock(fresh, "stone", 2, "flint", 1), "mortar");
        assertTrue(engine.isQuestComplete(built, catalog.findQuest("q_optional_mortar").orElseThrow()));
        GameState claimed = engine.claimQuest(built, "q_optional_mortar");
        assertEquals(4L, claimed.resources().get("gravel"));
        assertEquals(4L, claimed.lifetimeProduced().get("gravel"));
        assertEquals(Set.of("q_optional_mortar"), claimed.claimedQuests());

        GameCommandException again = assertThrows(GameCommandException.class,
                () -> engine.claimQuest(claimed, "q_optional_mortar"));
        assertEquals(GameCommandException.Code.ALREADY_CLAIMED, again.code());
        assertEquals(4L, claimed.resources().get("gravel"));

        GameState frontierWithGear = TestGameStates.withLifetime(fresh, "iron_gear", 1);
        GameCommandException locked = assertThrows(GameCommandException.class,
                () -> engine.claimQuest(frontierWithGear, "q_optional_iron_gear"));
        assertEquals(GameCommandException.Code.LOCKED, locked.code());
        assertTrue(locked.getMessage().contains("青铜时代"));
        GameState bronze = engine.claimQuest(TestGameStates.withAge(frontierWithGear, "bronze"),
                "q_optional_iron_gear");
        assertTrue(bronze.claimedQuests().contains("q_optional_iron_gear"));
        assertEquals(1L, bronze.resources().get("iron_plate"));
        assertEquals(1L, bronze.lifetimeProduced().get("iron_plate"));
        assertDoesNotThrow(() -> SaveStateValidator.validate(bronze, catalog));
    }

    @Test
    void aQuestAddedByContentDataWorksWithoutEngineChangesAndBadQuestDataIsRejected() {
        ContentCatalog.Builder builder = ContentCatalog.builder("steam+quest-test");
        builder.add(new SteamAgeContentPack());
        builder.quest(new QuestDef("test_quest_planks", "测试：一根原木换木板", "🧪",
                "仅通过内容数据追加的任务。", "frontier", false, 999,
                List.of(new Requirement.LifetimeProduced("wood", 1)), Map.of("planks", 2)));
        ContentCatalog custom = builder.build();
        GameEngine customEngine = new GameEngine(custom);
        GameState stocked = TestGameStates.stock(customEngine.newState(), "wood", 1);
        QuestDef testQuest = custom.findQuest("test_quest_planks").orElseThrow();
        assertTrue(customEngine.isQuestComplete(stocked, testQuest));
        GameState claimed = customEngine.claimQuest(stocked, "test_quest_planks");
        assertEquals(2L, claimed.resources().get("planks"));
        assertTrue(claimed.claimedQuests().contains("test_quest_planks"));

        ContentCatalog.Builder bad = ContentCatalog.builder("broken-quest/test");
        bad.add(new SteamAgeContentPack());
        bad.quest(new QuestDef("bad_quest", "坏任务", "❓", "引用了不存在的条件与奖励。", "lost-age",
                true, -1, List.of(new Requirement.LifetimeProduced("missing_resource", 1)),
                Map.of("missing_reward", 1)));
        bad.quest(new QuestDef("bad_empty_quest", "空条件任务", "❓", "没有条件。", "frontier",
                true, 1, List.of(), Map.of()));
        ContentValidationException error = assertThrows(ContentValidationException.class, bad::build);
        assertTrue(error.getMessage().contains("任务 bad_quest 引用了未知时代"));
        assertTrue(error.getMessage().contains("任务 bad_quest 的 order 不能为负"));
        assertTrue(error.getMessage().contains("任务 bad_quest 引用了未知资源：missing_resource"));
        assertTrue(error.getMessage().contains("任务 bad_quest 的 rewards 引用了未知资源：missing_reward"));
        assertTrue(error.getMessage().contains("任务 bad_empty_quest 至少需要一项条件"));
    }
}
