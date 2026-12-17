package com.gearbound.core.content;

/**
 * 制作站定义。requiredBuildingId 为 null 表示无需建筑（例如徒手制作）；
 * 非空时该建筑必须已经建成。制作站不是可循环生产的设备实例。
 */
public record CraftingStationDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        String requiredBuildingId
) {
}
