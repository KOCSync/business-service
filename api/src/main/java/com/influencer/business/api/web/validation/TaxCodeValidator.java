package com.influencer.business.api.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class TaxCodeValidator implements ConstraintValidator<TaxCode, String> {

    /** \d không bật UNICODE_CHARACTER_CLASS nên chỉ nhận chữ số ASCII 0-9. */
    private static final Pattern FORMAT = Pattern.compile("^\\d{10}(-\\d{3})?$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() || FORMAT.matcher(trimmed).matches();
    }
}
