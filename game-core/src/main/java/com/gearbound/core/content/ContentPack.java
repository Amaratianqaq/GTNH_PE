package com.gearbound.core.content;

/**
 * 一组可叠加的内容定义。后续时代只需实现该接口并注册进 ContentCatalog.Builder。
 */
public interface ContentPack {

    void register(ContentCatalog.Builder builder);
}
