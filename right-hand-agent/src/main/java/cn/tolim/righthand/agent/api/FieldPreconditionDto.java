package cn.tolim.righthand.agent.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FieldPreconditionDto(String path, Object expected) {
}
