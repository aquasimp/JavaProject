package com.xnacro.hazri.core.model;

import com.xnacro.hazri.core.exception.ValidationException;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Generic outcome container representing either a typed value or a domain failure reason.
 *
 * @param <T> type of the wrapped success value
 */
public final class Result<T> {

    private final T value;
    private final ReasonCode errorCode;
    private final String errorMessage;

    private Result(T value, ReasonCode errorCode, String errorMessage) {
        this.value = value;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static <T> Result<T> ok(T value) {
        return new Result<>(Objects.requireNonNull(value, "Result value must not be null"), null, null);
    }

    public static <T> Result<T> fail(ReasonCode errorCode, String errorMessage) {
        Objects.requireNonNull(errorCode, "errorCode must not be null");
        return new Result<>(null, errorCode, errorMessage == null ? errorCode.getStudentHint() : errorMessage);
    }

    public boolean isSuccess() {
        return errorCode == null;
    }

    public boolean isFailure() {
        return errorCode != null;
    }

    public Optional<T> value() {
        return Optional.ofNullable(value);
    }

    public Optional<ReasonCode> errorCode() {
        return Optional.ofNullable(errorCode);
    }

    public Optional<String> errorMessage() {
        return Optional.ofNullable(errorMessage);
    }

    public <R> Result<R> map(Function<T, R> mapper) {
        Objects.requireNonNull(mapper, "mapper must not be null");
        if (isFailure()) {
            return fail(errorCode, errorMessage);
        }
        return ok(mapper.apply(value));
    }

    public T orElseThrow() {
        if (isFailure()) {
            throw new ValidationException(errorCode, errorMessage);
        }
        return value;
    }
}
