package com.dyadyastem.web;

import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.dyadyastem.service.DuplicateProjectException;
import com.dyadyastem.web.dto.DuplicateProjectResponse;

import jakarta.validation.ConstraintViolationException;

/**
 * Единый формат ошибок API: любой ответ с ошибкой — {@code { "detail": "..." }} (контракт, «Общие правила»).
 * Spring выбирает обработчик с самым близким типом исключения, поэтому {@link #handleUnexpected} срабатывает
 * только для того, что не поймали обработчики выше.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String VALIDATION_ERROR = "validation_error";
    private static final String REQUIRED = "required";
    private static final String INVALID_VALUE = "invalid_value";

    @ExceptionHandler(DuplicateProjectException.class)
    public ResponseEntity<DuplicateProjectResponse> handleDuplicateProject(DuplicateProjectException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new DuplicateProjectResponse(e.getMessage(), e.getProjectId(), e.getStatus()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException e) {
        String reason = e.getReason() != null ? e.getReason() : HttpStatus.valueOf(e.getStatusCode().value()).getReasonPhrase();
        return detail(e.getStatusCode(), reason);
    }

    /** Ошибки валидации тела JSON ({@code @Valid @RequestBody}): {@code "password: weak_password"}. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleInvalidBody(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> field(snakeCase(f.getField()), f.isBindingFailure() ? INVALID_VALUE : f.getDefaultMessage()))
                .orElse(VALIDATION_ERROR);
        return unprocessable(message);
    }

    /** Ошибки валидации параметров формы ({@code @RequestParam @Size ...}), например {@code "name: too_long"}. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, String>> handleInvalidParams(HandlerMethodValidationException e) {
        String message = e.getParameterValidationResults().stream()
                .filter(r -> !r.getResolvableErrors().isEmpty())
                .findFirst()
                .map(r -> field(requestName(r.getMethodParameter()), r.getResolvableErrors().get(0).getDefaultMessage()))
                .orElse(VALIDATION_ERROR);
        return unprocessable(message);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParam(MissingServletRequestParameterException e) {
        return unprocessable(field(e.getParameterName(), REQUIRED));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingPart(MissingServletRequestPartException e) {
        return unprocessable(field(e.getRequestPartName(), REQUIRED));
    }

    /** Значение не приводится к типу параметра, например {@code model=mdx} → {@code "model: invalid_value"}. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return unprocessable(field(e.getName(), INVALID_VALUE));
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, String>> handleInvalidRequest(Exception e) {
        return unprocessable(VALIDATION_ERROR);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(MaxUploadSizeExceededException e) {
        return detail(HttpStatus.CONTENT_TOO_LARGE, "file_too_large");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NoResourceFoundException e) {
        return detail(HttpStatus.NOT_FOUND, "not_found");
    }

    /**
     * Стандартные ошибки Spring MVC (405, 406, 415 и т. п.) сами знают свой статус через {@link ErrorResponse}.
     * Остальное — непредвиденная ошибка: пишем стектрейс в лог, а клиенту не раскрываем подробности.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(Exception e) {
        if (e instanceof ErrorResponse error) {
            return detail(error.getStatusCode(), code(error.getStatusCode()));
        }
        log.error("Unhandled exception", e);
        return detail(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error");
    }

    /** {@code 405} → {@code "method_not_allowed"}: машинный код из имени статуса. */
    private static String code(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        return known != null ? known.name().toLowerCase(Locale.ROOT) : "error";
    }

    /** Имя поля так, как его шлёт клиент: из {@code @RequestParam("song_title")}, а не из имени Java-параметра. */
    private static String requestName(MethodParameter parameter) {
        RequestParam param = parameter.getParameterAnnotation(RequestParam.class);
        if (param != null && !param.name().isEmpty()) {
            return param.name();
        }
        RequestPart part = parameter.getParameterAnnotation(RequestPart.class);
        if (part != null && !part.name().isEmpty()) {
            return part.name();
        }
        return snakeCase(parameter.getParameterName());
    }

    /** {@code passwordConfirm} → {@code password_confirm}: в JSON у нас snake_case. */
    private static String snakeCase(String name) {
        return name == null ? "" : name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private static String field(String name, String message) {
        return name + ": " + message;
    }

    private static ResponseEntity<Map<String, String>> unprocessable(String detail) {
        return detail(HttpStatus.UNPROCESSABLE_CONTENT, detail);
    }

    private static ResponseEntity<Map<String, String>> detail(HttpStatusCode status, String detail) {
        return ResponseEntity.status(status).body(Map.of("detail", detail));
    }
}
