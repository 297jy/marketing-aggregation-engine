package com.marketing.aggregation.shared.domain;

import java.util.UUID;

/**
 * 强类型业务标识，避免裸字符串在各上下文之间混用。
 */
public final class Ids {

    private Ids() {
    }

    public static String newUuid() {
        return UUID.randomUUID().toString();
    }

    public static String requireUuid(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, name + " must not be blank");
        }
        try {
            return UUID.fromString(value.trim()).toString();
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, name + " must be a UUID");
        }
    }

    public static String requireText(String value, String name, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, name + " must not be blank");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    name + " must be at most " + maxLength + " characters");
        }
        return trimmed;
    }
}
