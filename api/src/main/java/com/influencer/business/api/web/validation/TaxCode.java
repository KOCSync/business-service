package com.influencer.business.api.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Mã số thuế doanh nghiệp: 10 chữ số, hoặc 10 chữ số + "-" + 3 chữ số chi nhánh.
 * Trim trước khi kiểm; null hoặc chỉ có khoảng trắng = không gửi MST (hợp lệ, field không bắt buộc).
 */
@Documented
@Constraint(validatedBy = TaxCodeValidator.class)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface TaxCode {

    String message() default "Mã số thuế không hợp lệ: phải gồm 10 chữ số, hoặc 10 chữ số kèm mã chi nhánh "
            + "3 chữ số (ví dụ 0101234567 hoặc 0101234567-001)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
