package com.narayam.common;

import java.util.Map;

/** Business error carrying a code and optional values for the UI message. */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final transient Map<String, Object> params;

    public ApiException(ErrorCode code) {
        this(code, Map.of());
    }

    public ApiException(ErrorCode code, Map<String, Object> params) {
        super(code.name());
        this.code = code;
        this.params = Map.copyOf(params);
    }

    public ErrorCode code() {
        return code;
    }

    public Map<String, Object> params() {
        return params;
    }
}
