package com.influencer.business.api.security;

/** JWT hợp lệ chữ ký nhưng thiếu {@code sub} hoặc {@code sub} không phải UUID — coi như chưa xác thực (401). */
public class InvalidTokenSubjectException extends RuntimeException {

    public InvalidTokenSubjectException(String message) {
        super(message);
    }
}
