package com.gearbound.core.content;

/**
 * 制作配方对工具的要求：需要一把 family 类别、tier 不低于 minTier 的可用工具。
 * 工具不会被配方消耗，但使用时消耗耐久。
 */
public record ToolRequirement(String family, int minTier) {
}
