package com.example.locc.exception;

import com.example.locc.common.ErrorCode;
import com.example.locc.domain.auth.service.AsyncEmailSender;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * REST API 전용 예외 핸들러
 *
 * 처리 범위:
 *   - 검증 예외 (400)
 *   - 도메인 예외 (400, 403, 404)
 *   - 인증/보안 예외 (401, 403)
 *   - 서버 예외 (500)
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class RestExceptionHandler {

    private final AsyncEmailSender asyncEmailSender;

    // ───── 400 검증 오류 ─────

    /**
     * @Valid, @Validated - @RequestBody 검증 실패
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        log.warn("Validation failed: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.ofValidation(
                ErrorResponse.FieldError.of(e.getBindingResult())
        );
        return ResponseEntity.badRequest().body(response);
    }

    /**
     * @ModelAttribute 검증 실패
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorResponse> handleBindException(BindException e) {
        log.warn("Bind failed: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.ofValidation(
                ErrorResponse.FieldError.of(e.getBindingResult())
        );
        return ResponseEntity.badRequest().body(response);
    }

    /**
     * 잘못된 입력값
     */
    @ExceptionHandler(InvalidInputException.class)
    public ResponseEntity<ErrorResponse> handleInvalidInput(InvalidInputException e) {
        log.warn("InvalidInputException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_INPUT, e.getMessage());
        return ResponseEntity.badRequest().body(response);
    }

    /**
     * IllegalArgumentException
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("IllegalArgumentException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_REQUEST, e.getMessage());
        return ResponseEntity.badRequest().body(response);
    }

    // ───── 401 인증 오류 ─────

    @ExceptionHandler(UsernameNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUsernameNotFound(UsernameNotFoundException e) {
        log.warn("Authentication failed: username not found");
        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_CREDENTIALS);
        return ResponseEntity.status(ErrorCode.INVALID_CREDENTIALS.getHttpStatus()).body(response);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException e) {
        log.warn("Bad credentials");
        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_CREDENTIALS);
        return ResponseEntity.status(ErrorCode.INVALID_CREDENTIALS.getHttpStatus()).body(response);
    }

    /**
     * 계정 단위 인증 실패 한도 초과 (LoginAttemptService)
     */
    @ExceptionHandler(LockedException.class)
    public ResponseEntity<ErrorResponse> handleLocked(LockedException e) {
        log.warn("LockedException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.RATE_LIMIT_EXCEEDED,
                "인증 실패 횟수가 초과되었습니다. 15분 후 다시 시도해주세요.");
        return ResponseEntity.status(ErrorCode.RATE_LIMIT_EXCEEDED.getHttpStatus()).body(response);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException e) {
        log.warn("AuthenticationException: {}", e.getClass().getSimpleName());
        ErrorResponse response = ErrorResponse.of(ErrorCode.AUTHENTICATION_FAILED);
        return ResponseEntity.status(ErrorCode.AUTHENTICATION_FAILED.getHttpStatus()).body(response);
    }

    @ExceptionHandler(TokenRefreshException.class)
    public ResponseEntity<ErrorResponse> handleTokenRefresh(TokenRefreshException e) {
        log.warn("TokenRefreshException: {}", e.getMessage()); // 로그엔 토큰 포함 메시지
        ErrorResponse response = ErrorResponse.of(ErrorCode.TOKEN_EXPIRED, e.getUserMessage()); // 응답엔 사용자 메시지만
        return ResponseEntity.status(ErrorCode.TOKEN_EXPIRED.getHttpStatus()).body(response);
    }

    // ───── 403 권한 오류 ─────

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException e) {
        log.warn("AccessDeniedException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.ACCESS_DENIED, e.getMessage());
        return ResponseEntity.status(ErrorCode.ACCESS_DENIED.getHttpStatus()).body(response);
    }

    @ExceptionHandler(AccountNotApprovedException.class)
    public ResponseEntity<ErrorResponse> handleAccountNotApproved(AccountNotApprovedException e) {
        log.warn("AccountNotApprovedException: status={}", e.getApprovalStatus());

        String message = switch (e.getApprovalStatus()) {
            case "PENDING"  -> "승인대기중인 계정입니다.";
            case "REJECTED" -> "회원가입이 반려되었습니다. 문의사항은 교회로 연락해주세요.";
            default         -> ErrorCode.ACCOUNT_NOT_APPROVED.getDefaultMessage();
        };

        ErrorResponse response = ErrorResponse.of(ErrorCode.ACCOUNT_NOT_APPROVED, message, e.getApprovalStatus());
        return ResponseEntity.status(ErrorCode.ACCOUNT_NOT_APPROVED.getHttpStatus()).body(response);
    }

    @ExceptionHandler(AccountDeletedException.class)
    public ResponseEntity<ErrorResponse> handleAccountDeleted(AccountDeletedException e) {
        log.warn("AccountDeletedException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.ACCOUNT_DELETED, e.getMessage());
        return ResponseEntity.status(ErrorCode.ACCOUNT_DELETED.getHttpStatus()).body(response);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ErrorResponse> handleDisabled(DisabledException e) {
        log.warn("DisabledException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.ACCOUNT_DISABLED);
        return ResponseEntity.status(ErrorCode.ACCOUNT_DISABLED.getHttpStatus()).body(response);
    }

    // ───── 404 리소스 없음 ─────

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException e) {
        log.debug("NoResourceFoundException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.NOT_FOUND, e.getMessage());
        return ResponseEntity.status(ErrorCode.NOT_FOUND.getHttpStatus()).body(response);
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException e) {
        log.warn("NotFoundException: {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.NOT_FOUND, e.getMessage());
        return ResponseEntity.status(ErrorCode.NOT_FOUND.getHttpStatus()).body(response);
    }

    // ───── 413 파일 크기 초과 ─────

    /**
     * 파일 업로드 크기 초과
     * - Spring multipart max-file-size / max-request-size 초과
     * - Tomcat maxPostSize 초과 (파라미터 데이터 포함)
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e) {
        log.warn("MaxUploadSizeExceededException: {}", e.getMessage());

        // 파일 단건 초과 vs 요청 전체 초과 구분
        String detail;
        String cause = e.getCause() != null ? e.getCause().getMessage() : "";
        if (cause.contains("maxPostSize") || cause.contains("parameter data")) {
            detail = "요청 데이터가 너무 큽니다. 이미지 파일은 한 번에 여러 장보다 한 장씩 업로드해주세요.";
        } else {
            long maxMb = e.getMaxUploadSize() / (1024 * 1024);
            detail = maxMb > 0
                    ? "파일 크기가 허용 한도(" + maxMb + "MB)를 초과했습니다. 파일 크기를 줄여서 다시 시도해주세요."
                    : "파일 크기가 허용 한도를 초과했습니다. 파일 크기를 줄여서 다시 시도해주세요.";
        }

        ErrorResponse response = ErrorResponse.of(ErrorCode.FILE_TOO_LARGE, detail);
        return ResponseEntity.status(ErrorCode.FILE_TOO_LARGE.getHttpStatus()).body(response);
    }

    // ───── 클라이언트 연결 끊김 (정상 상황, 로깅 불필요) ─────

    /**
     * 브라우저가 응답 수신 전에 연결을 끊을 때 발생 (페이지 이동, 새로고침, 탭 닫기 등)
     * 서버 이상이 아니므로 ERROR 로그 및 이메일 알림 제외
     */
    @ExceptionHandler({
        org.springframework.web.context.request.async.AsyncRequestNotUsableException.class,
        org.apache.catalina.connector.ClientAbortException.class
    })
    public ResponseEntity<ErrorResponse> handleClientAbort(Exception e) {
        log.debug("클라이언트 연결 끊김 (무시): {}", e.getMessage());
        ErrorResponse response = ErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR);
        return ResponseEntity.status(ErrorCode.INTERNAL_SERVER_ERROR.getHttpStatus()).body(response);
    }

    // ───── 잘못된 요청 형식 (400/405/406) ─────
    // 봇·스캐너 요청이 대부분이므로 500으로 떨어져 에러 알림 메일이 나가지 않도록 여기서 처리한다.

    @ExceptionHandler({
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ErrorResponse> handleMalformedRequest(Exception e, HttpServletRequest request) {
        log.debug("Malformed request {} {} - {}", request.getMethod(), request.getRequestURI(), e.getClass().getSimpleName());
        return ResponseEntity.badRequest().body(ErrorResponse.of(ErrorCode.INVALID_REQUEST));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        log.debug("Method not allowed {} {}", request.getMethod(), request.getRequestURI());
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.METHOD_NOT_ALLOWED));
    }

    /** Accept 헤더와 맞는 응답 형식이 없으면 본문을 쓸 수 없으므로 상태 코드만 반환 */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<Void> handleNotAcceptable(HttpMediaTypeNotAcceptableException e) {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
    }

    /**
     * Spring Security 인가 거부 — @PreAuthorize 실패(AuthorizationDeniedException 포함) 및
     * 서비스에서 던진 org.springframework.security.access.AccessDeniedException
     * 컨트롤러 안에서 발생하면 시큐리티 필터보다 이 어드바이스가 먼저 잡으므로 명시적으로 403 처리
     */
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleSpringAccessDenied(org.springframework.security.access.AccessDeniedException e) {
        log.warn("Spring AccessDeniedException: {}", e.getMessage());
        return ResponseEntity.status(ErrorCode.ACCESS_DENIED.getHttpStatus())
                .body(ErrorResponse.of(ErrorCode.ACCESS_DENIED));
    }

    // ───── 500 서버 오류 ─────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e, HttpServletRequest request) {
        // 클라이언트 연결 끊김으로 인한 예외는 위 핸들러에서 처리되므로 여기선 진짜 서버 오류만 처리
        log.error("Unexpected error - {}: {}", e.getClass().getName(), e.getMessage(), e);

        // 스택트레이스 문자열 변환
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String stackTrace = sw.toString();
        if (stackTrace.length() > 3000) stackTrace = stackTrace.substring(0, 3000) + "\n... (truncated)";

        String detail = "URL: " + request.getMethod() + " " + request.getRequestURI() + "\n\n" + stackTrace;
        asyncEmailSender.sendErrorAlert("서버 에러 발생", e.getClass().getSimpleName(), e.getMessage(), detail);

        ErrorResponse response = ErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR);
        return ResponseEntity.status(ErrorCode.INTERNAL_SERVER_ERROR.getHttpStatus()).body(response);
    }
}
