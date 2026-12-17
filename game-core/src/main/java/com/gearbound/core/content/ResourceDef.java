package com.gearbound.core.content;

/**
 * 库存中可计数的资源。icon 目前是 emoji 占位符，将来可换成 SVG 名称而不影响规则。
 */
public record ResourceDef(String id, String name, String icon, String category, String description) {
}
