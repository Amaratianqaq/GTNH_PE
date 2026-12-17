package com.gearbound.core.content;

import java.util.List;
import java.util.Map;

/**
 * 多方块结构的 2D 占位蓝图元数据，供世界地图层校验使用。
 *
 * <p>rows 每个元素代表一行，以空白分隔 token（例如 {@code "B B C"}）；legend 把 token
 * 映射为世界层的地块选择器（如 {@code tag:coke_oven_brick} 或 {@code air}）。
 * token 的具体语义由世界层 ADR/W1.8 钉住。S1.1 只校验网格、token 与控制器坐标的形状。</p>
 */
public record StructureBlueprintDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        int width,
        int height,
        List<String> rows,
        Map<String, String> legend,
        int controllerX,
        int controllerY,
        boolean allowRotation,
        boolean allowWallSharing
) {
}
