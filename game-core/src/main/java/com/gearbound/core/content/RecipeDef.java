package com.gearbound.core.content;

import java.util.Map;

/**
 * 某类设备可以选择的一项循环配方。输入在周期开始时扣除，输出在周期完成时入库。
 */
public record RecipeDef(
        String id,
        String buildingId,
        String name,
        String description,
        String requiredAge,
        long durationMillis,
        Map<String, Integer> inputs,
        Map<String, Integer> outputs
) {
}
