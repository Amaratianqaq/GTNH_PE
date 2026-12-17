package com.gearbound.server.persistence;

public final class SaveLoadException extends RuntimeException {

    public SaveLoadException(String message, Throwable cause) {
        super(message, cause);
    }

    public SaveLoadException(String message) {
        super(message);
    }
}
