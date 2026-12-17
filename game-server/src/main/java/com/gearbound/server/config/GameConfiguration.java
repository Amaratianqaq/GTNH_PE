package com.gearbound.server.config;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.engine.GameEngine;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(GameProperties.class)
public class GameConfiguration {

    @Bean
    public ContentCatalog contentCatalog(GameProperties properties) {
        // S1.12 统一的节奏旋钮；所有实际服务器会话、API 与 UI 都看到缩放后的周期。
        return ContentCatalog.steamAge((int) properties.durationScalePercent());
    }

    @Bean
    public GameEngine gameEngine(ContentCatalog catalog) {
        return new GameEngine(catalog);
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
