package com.gearbound.core.content;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * 里程碑的一项可检查条件。新增条件类型时在此扩展，引擎按类型求值。
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Requirement.HaveResource.class, name = "haveResource"),
        @JsonSubTypes.Type(value = Requirement.LifetimeProduced.class, name = "lifetimeProduced"),
        @JsonSubTypes.Type(value = Requirement.BuildingCount.class, name = "buildingCount")
})
public sealed interface Requirement permits Requirement.HaveResource, Requirement.LifetimeProduced,
        Requirement.BuildingCount {

    record HaveResource(String resourceId, long amount) implements Requirement {
    }

    record LifetimeProduced(String resourceId, long amount) implements Requirement {
    }

    record BuildingCount(String buildingId, long amount) implements Requirement {
    }
}
