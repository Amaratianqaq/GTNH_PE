package com.gearbound.core.content;

import java.util.List;

/**
 * 可领取的里程碑。advancesToAge 非空时，领取后进入对应时代。
 */
public record MilestoneDef(
        String id,
        String name,
        String icon,
        String description,
        String requiredAge,
        String advancesToAge,
        List<Requirement> requirements
) {
}
