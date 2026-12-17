package com.gearbound.core.content;

import java.util.List;
import java.util.Map;

/**
 * 玩家同一时间只能进行一项的手工采集行动。行动不消耗原料，每个周期只产出一次；
 * toolRequirements 非空时，每个周期开始必须找到对应工具并各消耗 1 点耐久。
 */
public record GatherActionDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        long durationMillis,
        Map<String, Integer> outputs,
        List<ToolRequirement> toolRequirements
) {

    public GatherActionDef(
            String id,
            String name,
            String icon,
            String description,
            String requiredAge,
            long durationMillis,
            Map<String, Integer> outputs
    ) {
        this(id, name, icon, description, requiredAge, durationMillis, outputs, List.of());
    }
}
