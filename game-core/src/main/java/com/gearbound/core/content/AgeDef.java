package com.gearbound.core.content;

/**
 * 一个可推进的时代。order 从 0 开始连续递增，数值越大越晚。
 */
public record AgeDef(int order, String id, String name, String icon, String summary) {
}
