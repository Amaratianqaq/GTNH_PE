package com.gearbound.server.game;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.engine.AdvanceOutcome;
import com.gearbound.core.engine.GameEngine;
import com.gearbound.core.model.GameState;
import com.gearbound.core.world.WorldState;
import com.gearbound.core.world.WorldStateValidator;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.save.SaveValidationException;
import com.gearbound.server.api.OfflineReportResponse;
import com.gearbound.server.api.StateResponse;
import com.gearbound.server.config.GameProperties;
import com.gearbound.server.persistence.SaveGame;
import com.gearbound.server.persistence.SaveLoadException;
import com.gearbound.server.persistence.SaveRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * 单进程会话：独占一个玩家的状态，把真实时钟换算为引擎时间并安排存档。
 *
 * <p>状态推进由请求与关机钩子驱动；定时自动存档只写盘，不擅自推进时间。
 * 这样“浏览器关着但服务还开着”和“服务也停了”都以最后一次请求为离线起点，
 * 使用同一套上限与离线报告规则。</p>
 */
@Service
public class GameService {

    private static final Logger log = LoggerFactory.getLogger(GameService.class);

    private final ContentCatalog catalog;
    private final GameEngine engine;
    private final SaveRepository repository;
    private final GameProperties properties;
    private final Clock clock;

    private GameState state;
    private WorldState world;
    private long lastSimulatedAtEpochMillis;
    private OfflineReport pendingReport;
    private boolean dirty;
    private boolean initialized;

    public GameService(ContentCatalog catalog, GameEngine engine, SaveRepository repository,
                       GameProperties properties, Clock clock) {
        this.catalog = catalog;
        this.engine = engine;
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @PostConstruct
    synchronized void initialize() {
        if (initialized) {
            return;
        }
        long now = clock.millis();
        GameState loadedState = null;
        WorldState loadedWorld = null;
        long loadedAt = now;
        try {
            Optional<SaveGame> maybeSave = repository.load();
            if (maybeSave.isPresent()) {
                SaveGame save = maybeSave.get();
                if (save.schemaVersion() != SaveGame.CURRENT_SCHEMA_VERSION) {
                    throw new SaveLoadException("不支持的存档 schemaVersion=" + save.schemaVersion()
                            + "，当前版本为 " + SaveGame.CURRENT_SCHEMA_VERSION);
                }
                SaveStateValidator.validate(save.state(), catalog);
                WorldStateValidator.validate(save.world());
                loadedState = save.state();
                loadedWorld = save.world();
                loadedAt = Math.min(save.savedAtEpochMillis(), now);
                if (save.savedAtEpochMillis() > now) {
                    log.warn("Save timestamp is ahead of the system clock; clamping the offline start to now");
                }
            }
        } catch (SaveLoadException | SaveValidationException error) {
            log.error("Save could not be loaded or validated; quarantining it and starting a new game: {}",
                    error.getMessage());
            repository.quarantineCorruptSave();
            loadedState = null;
            loadedAt = now;
        }

        if (loadedState == null) {
            state = engine.newState();
            world = WorldState.newDefaultWorld();
            lastSimulatedAtEpochMillis = now;
        } else {
            state = loadedState;
            world = loadedWorld;
            lastSimulatedAtEpochMillis = loadedAt;
        }
        pendingReport = null;
        dirty = false;
        tickLocked(now);
        initialized = true;
        saveLocked();
        log.info("Game session ready: age={}, machines={}, offline cap={}s",
                state.ageId(), state.machines().size(), properties.offlineCapSeconds());
    }

    public synchronized StateResponse state() {
        requireInitialized();
        long now = clock.millis();
        tickLocked(now);
        return snapshot(now);
    }

    public synchronized StateResponse selectAction(String actionId) {
        return applyCommand(current -> engine.selectAction(current, actionId));
    }

    public synchronized StateResponse selectCrafting(String recipeId) {
        return applyCommand(current -> engine.selectCrafting(current, recipeId));
    }

    public synchronized StateResponse stopCrafting() {
        return applyCommand(engine::stopCrafting);
    }

    public synchronized StateResponse repairTool(String toolId) {
        return applyCommand(current -> engine.repairTool(current, toolId));
    }

    public synchronized StateResponse build(String buildingId) {
        return applyCommand(current -> engine.build(current, buildingId));
    }

    public synchronized StateResponse setRecipe(String machineId, String recipeId) {
        return applyCommand(current -> engine.setMachineRecipe(current, machineId, recipeId));
    }

    public synchronized StateResponse setEnabled(String machineId, boolean enabled) {
        return applyCommand(current -> engine.setMachineEnabled(current, machineId, enabled));
    }

    public synchronized StateResponse claimMilestone(String milestoneId) {
        return applyCommand(current -> engine.claimMilestone(current, milestoneId));
    }

    public synchronized StateResponse claimQuest(String questId) {
        return applyCommand(current -> engine.claimQuest(current, questId));
    }

    public synchronized StateResponse ackOfflineReport() {
        requireInitialized();
        long now = clock.millis();
        tickLocked(now);
        pendingReport = null;
        return snapshot(now);
    }

    /**
     * 只写盘，不推进时间。由定时任务调用。
     */
    @Scheduled(fixedDelayString = "${gearbound.autosave-millis:15000}")
    public synchronized void autosave() {
        if (!initialized || !dirty) {
            return;
        }
        saveLocked();
    }

    @PreDestroy
    synchronized void shutdown() {
        if (!initialized) {
            return;
        }
        long now = clock.millis();
        tickLocked(now);
        saveLocked();
        initialized = false;
        log.info("Game session saved and closed");
    }

    /**
     * state() 和所有玩家指令都会先结算到当前时刻，确保界面永远不显示旧状态。
     */
    private StateResponse applyCommand(UnaryOperator<GameState> command) {
        requireInitialized();
        long now = clock.millis();
        tickLocked(now);
        state = command.apply(state);
        saveLocked();
        return snapshot(now);
    }

    private void tickLocked(long nowMillis) {
        if (nowMillis <= lastSimulatedAtEpochMillis) {
            return;
        }
        long away = nowMillis - lastSimulatedAtEpochMillis;
        long credited = Math.min(away, properties.offlineCapMillis());
        AdvanceOutcome outcome = engine.advance(state, credited);
        state = outcome.state();
        // 只有真的拿到东西才弹“欢迎回来”，避免刚打开页面、还没选行动就被空报告打扰。
        if (away >= properties.offlineReportThresholdMillis() && !outcome.gains().isEmpty()) {
            OfflineReport report = new OfflineReport(away, credited, away > credited, outcome.gains());
            pendingReport = pendingReport == null ? report : pendingReport.plus(report);
        }
        lastSimulatedAtEpochMillis = nowMillis;
        dirty = true;
    }

    private void saveLocked() {
        repository.save(new SaveGame(
                SaveGame.CURRENT_SCHEMA_VERSION,
                catalog.contentVersion(),
                lastSimulatedAtEpochMillis,
                state,
                world
        ));
        dirty = false;
    }

    private StateResponse snapshot(long nowMillis) {
        OfflineReportResponse report = pendingReport == null ? null : OfflineReportResponse.from(pendingReport);
        return StateResponse.from(state, nowMillis, lastSimulatedAtEpochMillis, report);
    }

    private void requireInitialized() {
        if (!initialized) {
            throw new IllegalStateException("GameService 尚未初始化");
        }
    }
}
