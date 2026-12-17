package com.gearbound.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GameApiTest {

    private static final Path SAVE_DIR;

    static {
        try {
            SAVE_DIR = Files.createTempDirectory("gearbound-api-test-");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gearbound.save-path", () -> SAVE_DIR.resolve("save.json").toString());
        registry.add("gearbound.autosave-millis", () -> "600000");
    }

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void catalogStateCommandsAndErrorsShareStableJsonContracts() throws Exception {
        ResponseEntity<String> catalogResponse = rest.getForEntity("/api/catalog", String.class);
        assertEquals(HttpStatus.OK, catalogResponse.getStatusCode());
        JsonNode catalog = objectMapper.readTree(catalogResponse.getBody());
        assertEquals("steam-age/1", catalog.path("contentVersion").asText());
        assertEquals(4, catalog.path("saveSchemaVersion").asInt());
        assertEquals(3, catalog.path("ages").size());
        assertEquals("steam", catalog.path("ages").get(2).path("id").asText());
        assertEquals("buildingCount", catalog.path("milestones").get(0)
                .path("requirements").get(0).path("type").asText());
        assertEquals(1000, catalog.path("tickMillis").asLong());
        assertEquals(28800, catalog.path("offlineCapSeconds").asLong());
        JsonNode gatherWood = null;
        for (JsonNode action : catalog.path("actions")) {
            if ("gather_wood".equals(action.path("id").asText())) {
                gatherWood = action;
            }
        }
        assertNotNull(gatherWood);
        assertEquals(16_500, gatherWood.path("durationMillis").asLong());
        assertEquals(11, catalog.path("tools").size());
        assertEquals(2, catalog.path("craftingStations").size());
        assertEquals(26, catalog.path("craftingRecipes").size());
        assertEquals(28, catalog.path("recipes").size());
        assertTrue(catalog.path("tools").findValuesAsText("id").contains("flint_pickaxe"));
        assertTrue(catalog.path("craftingRecipes").findValuesAsText("id").contains("knap_flint"));
        assertEquals(2, catalog.path("structureBlueprints").size());
        assertTrue(catalog.path("buildings").findValuesAsText("blueprintId").contains("coke_oven_blueprint"));
        assertTrue(catalog.path("buildings").findValuesAsText("blueprintId").contains("smeltery_blueprint"));
        assertEquals(6, catalog.path("oreSites").size());
        assertTrue(catalog.path("oreSites").findValuesAsText("id").contains("copper_outcrop"));
        assertTrue(catalog.path("oreSites").findValuesAsText("id").contains("tin_vein"));
        assertEquals(11, catalog.path("quests").size());
        assertEquals("q_first_wood", catalog.path("quests").get(0).path("id").asText());
        assertTrue(catalog.path("quests").findValuesAsText("id").contains("q_optional_iron_gear"));

        JsonNode initial = readState(rest.getForEntity("/api/state", String.class));
        assertEquals("frontier", initial.path("ageId").asText());
        assertTrue(initial.path("activeActionId").isNull());
        assertTrue(initial.path("activeCraftingId").isNull());
        assertEquals(0, initial.path("craftingProgressMillis").asLong());
        assertEquals(0, initial.path("toolDurability").size());
        assertEquals(0, initial.path("machines").size());
        assertEquals(0, initial.path("claimedQuests").size());

        ResponseEntity<String> selected = rest.postForEntity("/api/commands/select-action",
                Map.of("actionId", "gather_wood"), String.class);
        assertEquals(HttpStatus.OK, selected.getStatusCode());
        assertEquals("gather_wood", objectMapper.readTree(selected.getBody()).path("activeActionId").asText());

        ResponseEntity<String> unknownCraft = rest.postForEntity("/api/commands/select-crafting",
                Map.of("recipeId", "not_a_recipe"), String.class);
        assertEquals(HttpStatus.NOT_FOUND, unknownCraft.getStatusCode());
        assertEquals("NOT_FOUND", objectMapper.readTree(unknownCraft.getBody()).path("code").asText());

        ResponseEntity<String> stopCraft = rest.postForEntity("/api/commands/stop-crafting",
                Map.of(), String.class);
        assertEquals(HttpStatus.OK, stopCraft.getStatusCode());
        assertTrue(objectMapper.readTree(stopCraft.getBody()).path("activeCraftingId").isNull());

        ResponseEntity<String> repairUnknown = rest.postForEntity("/api/commands/repair-tool",
                Map.of("toolId", "not_a_tool"), String.class);
        assertEquals(HttpStatus.NOT_FOUND, repairUnknown.getStatusCode());
        assertEquals("NOT_FOUND", objectMapper.readTree(repairUnknown.getBody()).path("code").asText());

        ResponseEntity<String> poor = rest.postForEntity("/api/commands/build",
                Map.of("buildingId", "kiln"), String.class);
        assertEquals(HttpStatus.CONFLICT, poor.getStatusCode());
        JsonNode poorBody = objectMapper.readTree(poor.getBody());
        assertEquals("INSUFFICIENT_RESOURCES", poorBody.path("code").asText());
        assertTrue(poorBody.path("message").asText().contains("材料不足"));

        ResponseEntity<String> locked = rest.postForEntity("/api/commands/select-action",
                Map.of("actionId", "gather_iron"), String.class);
        assertEquals(HttpStatus.CONFLICT, locked.getStatusCode());
        assertEquals("LOCKED", objectMapper.readTree(locked.getBody()).path("code").asText());

        ResponseEntity<String> questNotReady = rest.postForEntity("/api/commands/claim-quest",
                Map.of("questId", "q_first_wood"), String.class);
        assertEquals(HttpStatus.CONFLICT, questNotReady.getStatusCode());
        assertEquals("NOT_READY", objectMapper.readTree(questNotReady.getBody()).path("code").asText());
        ResponseEntity<String> unknownQuest = rest.postForEntity("/api/commands/claim-quest",
                Map.of("questId", "not_a_quest"), String.class);
        assertEquals(HttpStatus.NOT_FOUND, unknownQuest.getStatusCode());
        assertEquals("NOT_FOUND", objectMapper.readTree(unknownQuest.getBody()).path("code").asText());

        ResponseEntity<String> missing = rest.postForEntity("/api/commands/select-action",
                Map.of(), String.class);
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("INVALID_REQUEST", objectMapper.readTree(missing.getBody()).path("code").asText());

        ResponseEntity<String> unknown = rest.postForEntity("/api/commands/build",
                Map.of("buildingId", "not_a_building"), String.class);
        assertEquals(HttpStatus.NOT_FOUND, unknown.getStatusCode());
        assertEquals("NOT_FOUND", objectMapper.readTree(unknown.getBody()).path("code").asText());

        ResponseEntity<String> page = rest.getForEntity("/", String.class);
        assertEquals(HttpStatus.OK, page.getStatusCode());
        assertTrue(page.getBody().contains("<title>齿轮长阶"));
    }

    private JsonNode readState(ResponseEntity<String> response) throws Exception {
        assertEquals(HttpStatus.OK, response.getStatusCode());
        return objectMapper.readTree(response.getBody());
    }
}
