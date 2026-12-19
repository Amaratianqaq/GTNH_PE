package com.gmnh.desktop.content;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/** JSON 内容种子（来自 prototypes/gameplay-slice/src/content-*.js）对应的不可变定义。 */
public final class ContentDefs {
    private ContentDefs() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BlockDef(
            String id,
            String name,
            String category,
            List<String> tags,
            boolean solid,
            Boolean transparent,
            String glyph,
            int[] color,
            String description
    ) {
        public int r() { return color != null && color.length > 0 ? color[0] : 255; }
        public int g() { return color != null && color.length > 1 ? color[1] : 255; }
        public int b() { return color != null && color.length > 2 ? color[2] : 255; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ItemDef(
            String id,
            String name,
            String category,
            int stackSize,
            String glyph,
            int[] color,
            String placeBlock,
            String description
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecipeRef(String item, int count) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecipeDef(
            String id,
            String name,
            String category,
            String station,
            int durationTicks,
            List<RecipeRef> inputs,
            List<RecipeRef> outputs,
            double energyPerTick
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LayerPattern(List<List<String>> layers) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Accept(List<String> blocks, List<String> tags, Boolean anySolid) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String label, String role, Accept accept) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MultiBlockDef(
            String id,
            String name,
            String description,
            LayerPattern pattern,
            Map<String, Part> parts,
            Map<String, Integer> minimums,
            Map<String, Integer> minBlockCounts,
            Boolean rotatable,
            String notes
    ) {}
}
