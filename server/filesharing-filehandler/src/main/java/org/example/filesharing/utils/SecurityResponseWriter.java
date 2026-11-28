package org.example.filesharing.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.file.service.filesharing.core.entity.CommonResponse;
import com.file.service.filesharing.core.exceptions.ErrorCode;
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

    public static void write(HttpServletResponse res, ObjectMapper mapper, int status, ErrorCode code)
            throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(res.getWriter(), CommonResponse.fail(code));
    }
}
