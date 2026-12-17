package com.gearbound.core.engine;

/**
 * 玩家指令无法执行时抛出。message 可以直接展示给玩家。
 */
public final class GameCommandException extends RuntimeException {

    public enum Code {
        NOT_FOUND,
        LOCKED,
        LIMIT_REACHED,
        INSUFFICIENT_RESOURCES,
        NOT_READY,
        ALREADY_CLAIMED
    }

    private final Code code;

    public GameCommandException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
