package org.example.filesharing.filters;

import com.file.service.filesharing.core.logging.KpiMasker;
import com.file.service.filesharing.core.logging.KpiProperties;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import com.file.service.filesharing.core.logging.LogContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Filter ngoai cung (truoc springSecurityFilterChain): cap request id (X-Request-Id) va phat 1 ban ghi KPI HTTP.
 * Khong boc response (SSE, stream zip phai chay nhu cu). User va loi doc tu request attribute do
 * JwtAuthenticationFilter / GlobalExceptionHandler / SecurityResponseWriter ghi lai.
 * Khong ghi response body. Request body chi ghi khi la JSON.
 */
@Slf4j
public class RequestKpiFilter extends OncePerRequestFilter {

    private static final int MAX_URL_LEN = 500;
    private static final int MAX_BROWSER_INFO_LEN = 512;

    private final KpiPublisher publisher; // null khi tat KPI: chi cap request id
    private final KpiProperties props;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public RequestKpiFilter(KpiPublisher publisher, KpiProperties props) {
        this.publisher = publisher;
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader(LogContext.HEADER_REQUEST_ID);
        if (!LogContext.isValidRequestId(requestId)) {
            requestId = UUID.randomUUID().toString();
        }
        MDC.put(LogContext.MDC_REQUEST_ID, requestId);
        request.setAttribute(LogContext.ATTR_REQUEST_ID, requestId);
        response.setHeader(LogContext.HEADER_REQUEST_ID, requestId);

        boolean track = publisher != null && !"OPTIONS".equals(request.getMethod()) && !excluded(request);
        HttpServletRequest chainRequest = request;
        ContentCachingRequestWrapper cached = null;
        if (track && isJson(request.getContentType())) {
            cached = new ContentCachingRequestWrapper(request, props.getMaxBodyBytes() + 1);
            chainRequest = cached;
        }
        Instant start = Instant.now();
        Throwable thrown = null;
        try {
            chain.doFilter(chainRequest, response);
        } catch (ServletException | IOException | RuntimeException e) {
            thrown = e;
            throw e;
        } finally {
            try {
                if (track) {
                    publisher.publish(build(request, cached, response, requestId, start, thrown));
                }
            } catch (Throwable t) {
                log.warn("khong dung duoc ban ghi KPI HTTP: {}", t.getClass().getSimpleName());
            } finally {
                MDC.remove(LogContext.MDC_REQUEST_ID);
                MDC.remove(LogContext.MDC_USER_ID);
            }
        }
    }

    private boolean excluded(HttpServletRequest request) {
        return props.getExcludePaths().stream().anyMatch(p -> matcher.match(p, request.getRequestURI()));
    }

    private static boolean isJson(String contentType) {
        return contentType != null && contentType.toLowerCase().contains("json");
    }

    KpiRecord build(HttpServletRequest req, ContentCachingRequestWrapper cached, HttpServletResponse res,
                    String requestId, Instant start, Throwable thrown) {
        Instant end = Instant.now();
        if (!end.isAfter(start)) {
            end = start.plusMillis(1);
        }
        int status = res.getStatus();
        Object errAttr = req.getAttribute(LogContext.ATTR_ERROR_CODE);
        Object descAttr = req.getAttribute(LogContext.ATTR_ERROR_DESCRIPTION);
        Object exAttr = req.getAttribute(LogContext.ATTR_EXCEPTION);
        Throwable ex = thrown != null ? thrown : (exAttr instanceof Throwable t ? t : null);
        String errorCode = errAttr != null ? errAttr.toString() : null;
        String errorDesc = descAttr != null ? descAttr.toString() : null;
        if (thrown != null) {
            // exception khong ai bat: container se tra 500 sau khi filter ket thuc
            if (status < 400) {
                status = 500;
            }
            if (errorCode == null) {
                errorCode = "500";
                errorDesc = thrown.getClass().getSimpleName();
            }
        }
        boolean failed = status >= 400 || thrown != null;
        if (failed && errorCode == null) {
            errorCode = "HTTP_" + status;
            errorDesc = "HTTP " + status;
        }

        String query = KpiMasker.maskQuery(req.getQueryString(), props.getMaskQueryParams());
        String url = req.getRequestURI() + (query == null || query.isEmpty() ? "" : "?" + query);
        Object uid = req.getAttribute(LogContext.ATTR_USER_ID);
        Object uname = req.getAttribute(LogContext.ATTR_USER_NAME);

        return KpiRecord.builder()
                .transactionType(KpiRecord.TYPE_HTTP)
                .requestId(requestId)
                .transactionId(requestId)
                .actionName(req.getMethod() + " " + req.getRequestURI())
                .threadName(Thread.currentThread().getName())
                .ipPortCurrentNode(req.getLocalAddr() + ":" + req.getLocalPort())
                .startTime(start)
                .endTime(end)
                .duration(Duration.between(start, end).toMillis())
                .transactionStatus(failed ? 1 : 0)
                .errorCode(failed ? errorCode : null)
                .errorDescription(failed ? errorDesc : null)
                .exceptionDetail(ex == null ? null : KpiMasker.truncate(stackTrace(ex), props.getMaxExceptionLen()))
                .httpMethod(req.getMethod())
                .url(KpiMasker.truncate(url, MAX_URL_LEN))
                .httpStatusCode(status)
                .clientIp(req.getRemoteAddr())
                .browserInfo(KpiMasker.truncate(req.getHeader("User-Agent"), MAX_BROWSER_INFO_LEN))
                .userId(uid == null ? null : uid.toString())
                .userName(uname == null ? null : uname.toString())
                .requestContent(requestContent(req, cached))
                .build();
    }

    private String requestContent(HttpServletRequest req, ContentCachingRequestWrapper cached) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : Collections.list(req.getHeaderNames())) {
            headers.put(name, req.getHeader(name));
        }
        StringBuilder sb = new StringBuilder();
        KpiMasker.maskHeaders(headers, props.getMaskHeaders()).forEach((k, v) -> sb.append(k).append(": ").append(v).append('\n'));
        if (cached != null) {
            byte[] raw = cached.getContentAsByteArray();
            if (raw.length > 0) {
                String body = KpiMasker.maskJsonBody(new String(raw, charset(cached.getCharacterEncoding())),
                        props.getMaskBodyFields(), props.getMaxBodyBytes());
                if (body != null) {
                    sb.append('\n').append(body);
                }
            }
        }
        return sb.toString();
    }

    private static Charset charset(String enc) {
        try {
            return enc == null || enc.isBlank() ? StandardCharsets.UTF_8 : Charset.forName(enc);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static String stackTrace(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
