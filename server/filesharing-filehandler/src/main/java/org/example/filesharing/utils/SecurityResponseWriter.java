package org.example.filesharing.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.file.service.filesharing.core.entity.CommonResponse;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.logging.LogContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Ghi CommonResponse loi ra response o tang filter/security (khong qua GlobalExceptionHandler).
 * Message lay tu ErrorCode (tieng Anh), khong i18n.
 */
public final class SecurityResponseWriter {

    private SecurityResponseWriter() {
    }

    public static void write(HttpServletRequest req, HttpServletResponse res, ObjectMapper mapper, int status, ErrorCode code)
            throws IOException {
        // loi o tang security khong qua GlobalExceptionHandler, ghi attribute de filter KPI doc lai
        req.setAttribute(LogContext.ATTR_ERROR_CODE, code.name());
        req.setAttribute(LogContext.ATTR_ERROR_DESCRIPTION, code.getMessage());
        res.setStatus(status);
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(res.getWriter(), CommonResponse.fail(code));
    }
}
