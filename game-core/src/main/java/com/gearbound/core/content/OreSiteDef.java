package com.gearbound.core.content;

import java.util.List;

/**
 * 可复用的确定性地表矿点定义。
 *
 * <p>siteType 目前为 outcrop（露头）、small_ore（小矿）或 vein（矿脉点）；
 * yieldPerHarvest、harvestDurationMillis 与 toolRequirements 必须与 harvestActionId
 * 指向的现有 GatherActionDef 完全一致。S1.7 在无地图阶段用该行动抽象开采，
 * W 轨的地图生成/矿点实体可直接复用同一份定义。</p>
 */
public record OreSiteDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        String resourceId,
        String siteType,
        int yieldPerHarvest,
        long harvestDurationMillis,
        List<ToolRequirement> toolRequirements,
        boolean guaranteedInStartingArea,
        String harvestActionId
) {
}
