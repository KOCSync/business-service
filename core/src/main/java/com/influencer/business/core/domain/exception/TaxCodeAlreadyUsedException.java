package com.influencer.business.core.domain.exception;

/**
 * F4: mã số thuế đã thuộc hồ sơ khác. Pre-check ở core (giống
 * EmailAlreadyUsedException của bản tham chiếu) + unique index ở DB
 * làm lưới chặn race.
 */
public class TaxCodeAlreadyUsedException extends DomainException {

    public TaxCodeAlreadyUsedException(String taxCode) {
        super("Mã số thuế đã tồn tại: " + taxCode);
    }
}
