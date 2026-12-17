package com.gearbound.core.content;

/**
 * 可持有、可消耗耐久并可用于制作条件的工具定义。
 *
 * <p>family 是工具类别（如 pickaxe、hammer），tier 越大代表材料等级越高。
 * 耐久、损坏与修理等运行状态由后续 GameState 字段承载；本定义只描述静态属性。</p>
 */
public record ToolDef(
        String id,
        String name,
        String icon,
        String description,
        String family,
        int tier,
        int maxDurability
) {
}
