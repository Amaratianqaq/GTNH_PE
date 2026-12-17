package com.gearbound.core.content;

import java.util.Map;

/**
 * 可建造的设备类型。没有适配配方的设备可以作为一次性里程碑建筑。
 * blueprintId 非空时表示该设备需要由世界地图上的多方块蓝图实体化；
 * 蓝图本身的校验与实例化由 W 轨实现，S 轨首版可以先不填。
 * legacy 为 true 时表示该设备只作为旧存档/旧主线兼容保留的“旧线”，
 * 不属于当前荒野手作→青铜的收束主线（例如旧炭窑/粗炼炉/青铜工坊）。
 */
public record BuildingDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        int maxCount,
        Map<String, Integer> cost,
        String blueprintId,
        boolean legacy
) {

    public BuildingDef(
            String id,
            String name,
            String icon,
            String description,
            String requiredAge,
            int maxCount,
            Map<String, Integer> cost,
            String blueprintId
    ) {
        this(id, name, icon, description, requiredAge, maxCount, cost, blueprintId, false);
    }

    public BuildingDef(
            String id,
            String name,
            String icon,
            String description,
            String requiredAge,
            int maxCount,
            Map<String, Integer> cost
    ) {
        this(id, name, icon, description, requiredAge, maxCount, cost, null, false);
    }
}
