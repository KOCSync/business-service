package com.influencer.business.api.web;

import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.DomainException;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.IdentityLinkException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.exception.UpstreamServiceException;
import com.influencer.business.api.security.InvalidTokenSubjectException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.ProblemDetail;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/** Render lỗi theo ProblemDetail (RFC 7807) — khớp chuẩn của các service CoreFlows. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final Map<Class<?>, HttpStatus> STATUS_BY_EXCEPTION = Map.of(
            BusinessProfileNotFoundException.class, HttpStatus.NOT_FOUND,
            CertificateNotFoundException.class, HttpStatus.NOT_FOUND,
            OperationNotPermittedException.class, HttpStatus.FORBIDDEN,
            DomainRuleViolationException.class, HttpStatus.UNPROCESSABLE_ENTITY,
            ReviewStateConflictException.class, HttpStatus.CONFLICT,
            TaxCodeAlreadyUsedException.class, HttpStatus.CONFLICT,
            // koc/identity-service khong kha dung — loi ha tang, khong phai bug noi bo (500)
            UpstreamServiceException.class, HttpStatus.BAD_GATEWAY,
            IdentityLinkException.class, HttpStatus.INTERNAL_SERVER_ERROR);

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomain(DomainException e) {
        HttpStatus status = STATUS_BY_EXCEPTION.getOrDefault(e.getClass(), HttpStatus.BAD_REQUEST);
        return ProblemDetail.forStatusAndDetail(status, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fieldError -> fieldError.getField(),
                        fieldError -> String.valueOf(fieldError.getDefaultMessage()),
                        (first, second) -> first)));
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail handleIllegalArgument(IllegalArgumentException e) {
        log.warn("IllegalArgumentException: {}", e.getMessage(), e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** @PreAuthorize từ chối quyền — trả ProblemDetail thay vì body rỗng. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Không có quyền truy cập");
    }

    /** JWT thiếu/sai {@code sub} — không xác định được người gọi → 401. */
    @ExceptionHandler(InvalidTokenSubjectException.class)
    ProblemDetail handleInvalidSubject(InvalidTokenSubjectException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ProblemDetail handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.METHOD_NOT_ALLOWED, "Method không được hỗ trợ");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ProblemDetail handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content-Type không được hỗ trợ");
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    ProblemDetail handleNotFound(Exception e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Không tìm thấy đường dẫn");
    }

    /** File vượt giới hạn servlet (6MB) — cùng thông điệp với guard 5MB của CertificateService. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail handleMaxUpload(MaxUploadSizeExceededException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "File tối đa 5MB");
    }

    /** Thiếu tham số/part/header, sai kiểu tham số, body không đọc được, không phải multipart → 400. */
    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
            MissingRequestHeaderException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class, MultipartException.class,
            HandlerMethodValidationException.class})
    ProblemDetail handleBadRequest(Exception e) {
        log.debug("Bad request: {}", e.getMessage());
        String detail = e instanceof HttpMessageNotReadableException
                ? "Body không đúng định dạng JSON hoặc sai kiểu dữ liệu"
                : e instanceof MultipartException
                ? "Request phải là multipart/form-data"
                : e instanceof MethodArgumentTypeMismatchException mismatch
                ? "Tham số '" + mismatch.getName() + "' sai kiểu dữ liệu"
                : e instanceof HandlerMethodValidationException
                ? "Validation failed"
                : e.getMessage();
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail handleResponseStatus(ResponseStatusException e) {
        HttpStatusCode status = e.getStatusCode();
        return ProblemDetail.forStatusAndDetail(status, e.getReason() != null ? e.getReason() : e.getMessage());
    }

    /**
     * Optimistic lock (@Version): hồ sơ vừa được thay đổi bởi request khác —
     * trả 409 để client tải lại, thay vì ghi đè mất dữ liệu (F1).
     */
    /** Lỗi dữ liệu từ DB không phải trùng mã số thuế (adapter đã dịch lỗi trùng) — 422 kèm log nguyên nhân. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("Data integrity violation: {}", e.getMostSpecificCause().getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                "Dữ liệu không hợp lệ (quá dài hoặc sai định dạng), kiểm tra lại các trường");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLock(OptimisticLockingFailureException e) {
        log.warn("Optimistic lock conflict", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Hồ sơ vừa được người khác chỉnh sửa — vui lòng tải lại và thử lại");
    }
}
