package com.xnacro.hazri.data.repo;

/**
 * Simple explicit result wrapper for repository callbacks without Java sealed types (§8).
 */
public final class ApiResult<T> {

    public final boolean success;
    public final T data;
    public final String errorCode;
    public final String errorMessage;

    private ApiResult(boolean success, T data, String errorCode, String errorMessage) {
        this.success = success;
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(true, data, null, null);
    }

    public static <T> ApiResult<T> fail(String errorCode, String errorMessage) {
        return new ApiResult<>(false, null, errorCode, errorMessage);
    }

    public interface Callback<T> {
        void onResult(ApiResult<T> result);
    }
}
