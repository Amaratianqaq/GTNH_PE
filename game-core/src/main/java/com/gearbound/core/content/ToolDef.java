package com.gearbound.core.content;

import java.util.Map;

/**
 * 可持有、可消耗耐久并可用于制作条件的工具定义。
 *
 * <p>family 是工具类别（如 pickaxe、hammer），tier 越大代表材料等级越高。
 * 耐久、损坏与修理等运行状态由 GameState.toolDurability 承载；repairCost 为
 * 把工具一次修到满耐久的资源成本，空 map 表示修理不需要材料。</p>
 */
public record ToolDef(
        String id,
        String name,
        String icon,
        String description,
        String family,
        int tier,
        int maxDurability,
        Map<String, Integer> repairCost
) {

    public ToolDef(
            String id,
            String name,
            String icon,
            String description,
            String family,
            int tier,
            int maxDurability
    ) {
        this(id, name, icon, description, family, tier, maxDurability, Map.of());
    }
}
