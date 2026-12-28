package com.marketing.aggregation.shared.domain;

/**
 * 可被调用方识别的业务异常；领域层不依赖 HTTP/Spring。
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;

    public BusinessException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
