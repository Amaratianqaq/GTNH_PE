package com.gearbound.server.api;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.server.config.GameProperties;
import com.gearbound.server.game.GameService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class GameController {

    private final GameService gameService;
    private final ContentCatalog catalog;
    private final GameProperties properties;

    public GameController(GameService gameService, ContentCatalog catalog, GameProperties properties) {
        this.gameService = gameService;
        this.catalog = catalog;
        this.properties = properties;
    }

    @GetMapping("/catalog")
    public CatalogResponse catalog() {
        return CatalogResponse.from(catalog, properties);
    }

    @GetMapping("/state")
    public StateResponse state() {
        return gameService.state();
    }

    @PostMapping("/commands/select-action")
    public StateResponse selectAction(@RequestBody SelectActionRequest request) {
        return gameService.selectAction(requireText(request.actionId(), "actionId"));
    }

    @PostMapping("/commands/select-crafting")
    public StateResponse selectCrafting(@RequestBody SelectCraftingRequest request) {
        return gameService.selectCrafting(requireText(request.recipeId(), "recipeId"));
    }

    @PostMapping("/commands/stop-crafting")
    public StateResponse stopCrafting() {
        return gameService.stopCrafting();
    }

    @PostMapping("/commands/repair-tool")
    public StateResponse repairTool(@RequestBody RepairToolRequest request) {
        return gameService.repairTool(requireText(request.toolId(), "toolId"));
    }

    @PostMapping("/commands/build")
    public StateResponse build(@RequestBody BuildRequest request) {
        return gameService.build(requireText(request.buildingId(), "buildingId"));
    }

    @PostMapping("/commands/set-recipe")
    public StateResponse setRecipe(@RequestBody SetRecipeRequest request) {
        return gameService.setRecipe(
                requireText(request.machineId(), "machineId"),
                requireText(request.recipeId(), "recipeId")
        );
    }

    @PostMapping("/commands/set-enabled")
    public StateResponse setEnabled(@RequestBody SetEnabledRequest request) {
        if (request.enabled() == null) {
            throw new IllegalArgumentException("enabled 不能为空");
        }
        return gameService.setEnabled(requireText(request.machineId(), "machineId"), request.enabled());
    }

    @PostMapping("/commands/claim-milestone")
    public StateResponse claimMilestone(@RequestBody ClaimMilestoneRequest request) {
        return gameService.claimMilestone(requireText(request.milestoneId(), "milestoneId"));
    }

    @PostMapping("/commands/claim-quest")
    public StateResponse claimQuest(@RequestBody ClaimQuestRequest request) {
        return gameService.claimQuest(requireText(request.questId(), "questId"));
    }

    @PostMapping("/commands/ack-offline-report")
    public StateResponse ackOfflineReport() {
        return gameService.ackOfflineReport();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        return value;
    }

    public record SelectActionRequest(String actionId) {
    }

    public record SelectCraftingRequest(String recipeId) {
    }

    public record RepairToolRequest(String toolId) {
    }

    public record BuildRequest(String buildingId) {
    }

    public record SetRecipeRequest(String machineId, String recipeId) {
    }

    public record SetEnabledRequest(String machineId, Boolean enabled) {
    }

    public record ClaimMilestoneRequest(String milestoneId) {
    }

    public record ClaimQuestRequest(String questId) {
    }
}
