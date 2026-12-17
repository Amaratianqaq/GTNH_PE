package com.gearbound.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 可在 application.yml 或环境变量中覆盖的服务器侧参数。
 */
@ConfigurationProperties(prefix = "gearbound")
public record GameProperties(
        @DefaultValue("./data/save.json") String savePath,
        @DefaultValue("1000") long tickMillis,
        @DefaultValue("28800") long offlineCapSeconds,
        @DefaultValue("30") long offlineReportThresholdSeconds,
        @DefaultValue("15000") long autosaveMillis,
        @DefaultValue("550") long durationScalePercent
) {

    public GameProperties {
        if (savePath == null || savePath.isBlank()) {
            throw new IllegalArgumentException("gearbound.save-path 不能为空");
        }
        if (tickMillis <= 0) {
            throw new IllegalArgumentException("gearbound.tick-millis 必须大于 0");
        }
        if (offlineCapSeconds < 0 || offlineReportThresholdSeconds < 0) {
            throw new IllegalArgumentException("离线时长参数不能为负");
        }
        if (autosaveMillis <= 0) {
            throw new IllegalArgumentException("gearbound.autosave-millis 必须大于 0");
        }
        if (durationScalePercent <= 0) {
            throw new IllegalArgumentException("gearbound.duration-scale-percent 必须大于 0");
        }
    }

    public long offlineCapMillis() {
        return offlineCapSeconds * 1_000L;
    }

    public long offlineReportThresholdMillis() {
        return offlineReportThresholdSeconds * 1_000L;
    }
}
