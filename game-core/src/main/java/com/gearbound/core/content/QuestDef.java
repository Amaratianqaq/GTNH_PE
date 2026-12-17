package com.gearbound.core.content;

import java.util.List;
import java.util.Map;

/**
 * 轻量任务定义。条件复用里程碑的 Requirement；主线任务按 order 排序，
 * 可选任务不阻断任何内容。奖励只在领取时一次性加入资源与累计产出，
 * 已领取任务保存在 GameState.claimedQuests，不能重复领取。
 */
public record QuestDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        boolean main,
        int order,
        List<Requirement> requirements,
        Map<String, Integer> rewards
) {
}
