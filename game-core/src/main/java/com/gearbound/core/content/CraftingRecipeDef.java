package com.gearbound.core.content;

import java.util.List;
import java.util.Map;

/**
 * 在制作站执行、需要时间并可选需要工具的一次制作配方。
 *
 * <p>与 {@link RecipeDef} 的区别：RecipeDef 属于可循环的设备实例；制作配方属于制作站，
 * 玩家同一时间选择一个制作任务，由后续的 GameEngine 制作槽推进。inputs 必须非空；
 * outputs 与 toolOutputs 至少一项非空。完成时资源入库，toolOutputs 中的工具获得满耐久
 * （已拥有但损坏/未满的工具会被修到满耐久）。</p>
 */
public record CraftingRecipeDef(
        String id,
        String stationId,
        String name,
        String description,
        String requiredAge,
        long durationMillis,
        Map<String, Integer> inputs,
        Map<String, Integer> outputs,
        List<ToolRequirement> toolRequirements,
        List<String> toolOutputs
) {

    public CraftingRecipeDef(
            String id,
            String stationId,
            String name,
            String description,
            String requiredAge,
            long durationMillis,
            Map<String, Integer> inputs,
            Map<String, Integer> outputs,
            List<ToolRequirement> toolRequirements
    ) {
        this(id, stationId, name, description, requiredAge, durationMillis,
                inputs, outputs, toolRequirements, List.of());
    }

    public CraftingRecipeDef(
            String id,
            String stationId,
            String name,
            String description,
            String requiredAge,
            long durationMillis,
            Map<String, Integer> inputs,
            Map<String, Integer> outputs
    ) {
        this(id, stationId, name, description, requiredAge, durationMillis,
                inputs, outputs, List.of(), List.of());
    }
}
