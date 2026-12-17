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
    public ContentCatalog contentCatalog() {
        // 将来叠加后续时代时，只需把新的 ContentPack 也传进来；引擎无需改动。
        return ContentCatalog.steamAge();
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
