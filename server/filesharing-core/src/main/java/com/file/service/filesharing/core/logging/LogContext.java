package com.file.service.filesharing.core.logging;

import java.util.regex.Pattern;

/** Hang so dung chung cho logging: khoa MDC, header, request attribute. */
public final class LogContext {

    private LogContext() {
    }

    // khoa MDC
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_USER_ID = "userId";
    public static final String MDC_JOB_ID = "jobId";
    public static final String MDC_ATTEMPT_ID = "attemptId";
    public static final String MDC_JOB_TYPE = "jobType";
    public static final String MDC_WORKER_ID = "workerId";

    public static final String HEADER_REQUEST_ID = "X-Request-Id";

    // request attribute: filter ngoai cung doc lai sau khi chain ket thuc
    public static final String ATTR_REQUEST_ID = "filesharing.requestId";
    public static final String ATTR_USER_ID = "filesharing.userId";
    public static final String ATTR_USER_NAME = "filesharing.userName";
    public static final String ATTR_ERROR_CODE = "filesharing.errorCode";
    public static final String ATTR_ERROR_DESCRIPTION = "filesharing.errorDescription";
    public static final String ATTR_EXCEPTION = "filesharing.exception";

    private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    /** Chi nhan 1-64 ky tu [A-Za-z0-9_-]; chan log injection tu header cua client. */
    public static boolean isValidRequestId(String value) {
        return value != null && VALID_REQUEST_ID.matcher(value).matches();
    }
}
