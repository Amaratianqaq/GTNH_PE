package com.gearbound.core.engine;

import com.gearbound.core.model.GameState;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一段时间推进后的新状态，以及这段时间内实际入库的资源汇总。
 */
public record AdvanceOutcome(GameState state, Map<String, Long> gains) {

    public AdvanceOutcome {
        gains = Collections.unmodifiableMap(new LinkedHashMap<>(gains));
    }
}
