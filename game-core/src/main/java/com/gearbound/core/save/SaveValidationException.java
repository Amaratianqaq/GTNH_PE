package com.gearbound.core.save;

import java.util.List;

public final class SaveValidationException extends RuntimeException {

    private final List<String> problems;

    public SaveValidationException(List<String> problems) {
        super("存档状态校验失败：\n- " + String.join("\n- ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
