package com.gearbound.core.content;

import java.util.Map;

/**
 * 玩家同一时间只能进行一项的手工采集行动。行动不消耗原料，每个周期只产出一次。
 */
public record GatherActionDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        long durationMillis,
        Map<String, Integer> outputs
) {
}
