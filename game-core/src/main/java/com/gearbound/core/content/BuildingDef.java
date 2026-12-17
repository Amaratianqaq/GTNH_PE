package com.gearbound.core.content;

import java.util.Map;

/**
 * 可建造的设备类型。没有适配配方的设备可以作为一次性里程碑建筑。
 */
public record BuildingDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        int maxCount,
        Map<String, Integer> cost
) {
}
