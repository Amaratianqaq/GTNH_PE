package com.gearbound.core.content;

import java.util.List;

public final class ContentValidationException extends RuntimeException {

    private final List<String> problems;

    public ContentValidationException(List<String> problems) {
        super("内容包校验失败：\n- " + String.join("\n- ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
