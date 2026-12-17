package com.gearbound.server.api;

import com.gearbound.core.engine.GameCommandException;
import com.gearbound.server.persistence.SavePersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(GameCommandException.class)
    public ResponseEntity<ErrorResponse> handleCommand(GameCommandException error) {
        HttpStatus status = error.code() == GameCommandException.Code.NOT_FOUND
                ? HttpStatus.NOT_FOUND
                : HttpStatus.CONFLICT;
        return ResponseEntity.status(status)
                .body(new ErrorResponse(error.code().name(), error.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(IllegalArgumentException error) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse("INVALID_REQUEST", error.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException error) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse("INVALID_REQUEST", "请求体不是有效的 JSON"));
    }

    @ExceptionHandler(SavePersistenceException.class)
    public ResponseEntity<ErrorResponse> handleSaveFailure(SavePersistenceException error) {
        log.error("Failed to persist the save file", error);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("SAVE_FAILED", "服务器保存进度失败，请检查磁盘权限或剩余空间"));
    }
}
