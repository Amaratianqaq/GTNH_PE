package com.gearbound.core.world;

import com.gearbound.core.save.SaveValidationException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** W1.3：世界状态结构校验与覆盖增量。 */
class WorldStateValidatorTest {

    @Test
    void withPlayerVisitsChunkAndWithOverrideShadowsGenerator() {
        WorldState world = WorldState.newDefaultWorld();
        assertEquals(WorldTile.GRAVEL, world.tileAt(74, 80));
        WorldState changed = world.withOverride(74, 80, WorldTile.GRASS);
        assertEquals(WorldTile.GRASS, changed.tileAt(74, 80));
        assertTrue(changed.tileOverrides().containsKey("74,80"));
        assertEquals(world.tileAt(82, 80), changed.tileAt(82, 80));
        WorldState moved = world.withPlayer(97, 80);
        assertTrue(moved.visitedChunks().contains("3:2"));
        assertThrows(IllegalArgumentException.class, () -> world.tileAt(160, 80));
    }

    @Test
    void invalidWorldFieldsAreRejectedWithReadableProblems() {
        Set<String> visited = new LinkedHashSet<>(Set.of("2:2", "9:9", "bad"));
        Map<String, String> overrides = new LinkedHashMap<>();
        overrides.put("80,80", "grass");
        overrides.put("200,3", "grass");
        overrides.put("80,81", "not_a_tile");
        overrides.put("oops", "grass");
        WorldState broken = new WorldState(1L, 180, -2, visited, overrides, 0);

        List<String> problems = WorldStateValidator.problems(broken);
        assertTrue(problems.stream().anyMatch(text -> text.contains("玩家坐标越界")));
        assertTrue(problems.stream().anyMatch(text -> text.contains("访问区块越界：9:9")));
        assertTrue(problems.stream().anyMatch(text -> text.contains("访问区块键格式错误：bad")));
        assertTrue(problems.stream().anyMatch(text -> text.contains("瓦片覆盖坐标越界：200,3")));
        assertTrue(problems.stream().anyMatch(text -> text.contains("未知瓦片")));
        assertTrue(problems.stream().anyMatch(text -> text.contains("坐标格式错误：oops")));
        SaveValidationException error = assertThrows(SaveValidationException.class,
                () -> WorldStateValidator.validate(broken));
        assertEquals(problems, error.problems());
        assertThrows(IllegalArgumentException.class,
                () -> new WorldState(1L, 80, 80, Set.of(), Map.of(), -1));
    }
}
