package com.gearbound.core.content;

import java.util.Map;

/**
 * 某类设备可以选择的一项循环配方。输入在周期开始时扣除，输出在周期完成时入库。
 * reusableInputs 是“需持有但不消耗”的模具/容器：开始周期时检查数量足够，
 * 不扣除；缺任意一项时整个周期不启动，也不扣 inputs。
 */
public record RecipeDef(
        String id,
        String buildingId,
        String name,
        String description,
        String requiredAge,
        long durationMillis,
        Map<String, Integer> inputs,
        Map<String, Integer> outputs,
        Map<String, Integer> reusableInputs
) {

    public RecipeDef(
            String id,
            String buildingId,
            String name,
            String description,
            String requiredAge,
            long durationMillis,
            Map<String, Integer> inputs,
            Map<String, Integer> outputs
    ) {
        this(id, buildingId, name, description, requiredAge, durationMillis, inputs, outputs, Map.of());
    }
}
