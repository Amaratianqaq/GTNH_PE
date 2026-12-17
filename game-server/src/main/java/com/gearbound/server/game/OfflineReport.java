package com.gearbound.server.game;

import com.gearbound.core.model.GameState;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次或多次合并后的离线结算摘要。away 是真实间隔，credited 是实际计入模拟的时长。
 */
public record OfflineReport(
        long awayMillis,
        long creditedMillis,
        boolean capped,
        Map<String, Long> gains
) {

    public OfflineReport {
        gains = Collections.unmodifiableMap(new LinkedHashMap<>(gains));
    }

    public OfflineReport plus(OfflineReport other) {
        Map<String, Long> merged = new LinkedHashMap<>(gains);
        other.gains.forEach((id, amount) ->
                merged.merge(id, amount, (left, right) -> Math.min(GameState.MAX_STOCK, left + right)));
        return new OfflineReport(awayMillis + other.awayMillis, creditedMillis + other.creditedMillis,
                capped || other.capped, merged);
    }
}
