package org.example.filesharing.filters;

import com.file.service.filesharing.core.logging.KpiProperties;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import com.file.service.filesharing.core.logging.LogContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RequestKpiFilterTest {

    private final KpiPublisher publisher = mock(KpiPublisher.class);
    private final RequestKpiFilter filter = new RequestKpiFilter(publisher, new KpiProperties());

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    private KpiRecord run(MockHttpServletRequest req, MockHttpServletResponse res, FilterChain chain) throws Exception {
        filter.doFilter(req, res, chain);
        ArgumentCaptor<KpiRecord> cap = ArgumentCaptor.forClass(KpiRecord.class);
        verify(publisher).publish(cap.capture());
        return cap.getValue();
    }

    private static MockHttpServletRequest get(String uri) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", uri);
        r.addHeader("User-Agent", "JUnit");
        return r;
    }

    @Test
    void headerHopLeDuocEchoLai() throws Exception {
        MockHttpServletRequest req = get("/api/x");
        req.addHeader("X-Request-Id", "abc-123");
        MockHttpServletResponse res = new MockHttpServletResponse();
        KpiRecord rec = run(req, res, (rq, rs) -> {
        });
        assertEquals("abc-123", res.getHeader("X-Request-Id"));
        assertEquals("abc-123", rec.getRequestId());
    }

    @Test
    void headerKhongHopLeThiSinhUuidMoi() throws Exception {
        for (String bad : new String[]{"a".repeat(65), "a b", "x\ny", "<script>"}) {
            MockHttpServletRequest req = get("/api/x");
            req.addHeader("X-Request-Id", bad);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, (rq, rs) -> {
            });
            String id = res.getHeader("X-Request-Id");
            assertNotEquals(bad, id);
            assertTrue(id.matches("[0-9a-f-]{36}"), id);
        }
    }

    @Test
    void requestThanhCongCoUserVaDayDuTruong() throws Exception {
        MockHttpServletRequest req = get("/api/folders");
        req.setQueryString("page=1&token=secret");
        MockHttpServletResponse res = new MockHttpServletResponse();
        KpiRecord rec = run(req, res, (rq, rs) -> {
            rq.setAttribute(LogContext.ATTR_USER_ID, "u1");
            rq.setAttribute(LogContext.ATTR_USER_NAME, "a@b.c");
        });
        assertEquals("HTTP", rec.getTransactionType());
        assertEquals(0, rec.getTransactionStatus());
        assertEquals(200, rec.getHttpStatusCode());
        assertEquals("u1", rec.getUserId());
        assertEquals("a@b.c", rec.getUserName());
        assertEquals("GET /api/folders", rec.getActionName());
        assertEquals("/api/folders?page=1&token=***", rec.getUrl());
        assertNotNull(rec.getStartTime());
        assertTrue(rec.getEndTime().isAfter(rec.getStartTime()));
        assertNull(rec.getErrorCode());
    }

    @Test
    void loiNghiepVuTuAttributeDuocGhiNhan() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        KpiRecord rec = run(get("/api/x"), res, (rq, rs) -> {
            rq.setAttribute(LogContext.ATTR_ERROR_CODE, "FORBIDDEN");
            rq.setAttribute(LogContext.ATTR_ERROR_DESCRIPTION, "Forbidden");
            ((MockHttpServletResponse) rs).setStatus(403);
        });
        assertEquals(1, rec.getTransactionStatus());
        assertEquals(403, rec.getHttpStatusCode());
        assertEquals("FORBIDDEN", rec.getErrorCode());
        assertEquals("Forbidden", rec.getErrorDescription());
    }

    @Test
    void statusLoiKhongCoAttributeThiLayMaHttp() throws Exception {
        KpiRecord rec = run(get("/api/x"), new MockHttpServletResponse(), (rq, rs) -> ((MockHttpServletResponse) rs).setStatus(404));
        assertEquals(1, rec.getTransactionStatus());
        assertEquals("HTTP_404", rec.getErrorCode());
    }

    @Test
    void exceptionKhongBatDuocNemLaiVaCoStacktrace() throws Exception {
        MockHttpServletRequest req = get("/api/x");
        MockHttpServletResponse res = new MockHttpServletResponse();
        assertThrows(IllegalStateException.class, () -> filter.doFilter(req, res, (rq, rs) -> {
            throw new IllegalStateException("hong");
        }));
        ArgumentCaptor<KpiRecord> cap = ArgumentCaptor.forClass(KpiRecord.class);
        verify(publisher).publish(cap.capture());
        KpiRecord rec = cap.getValue();
        assertEquals(1, rec.getTransactionStatus());
        assertEquals("500", rec.getErrorCode());
        assertEquals(500, rec.getHttpStatusCode());
        assertTrue(rec.getExceptionDetail().contains("IllegalStateException"));
        assertNull(MDC.get(LogContext.MDC_REQUEST_ID));
    }

    @Test
    void optionsKhongPhatKpi() throws Exception {
        filter.doFilter(new MockHttpServletRequest("OPTIONS", "/api/x"), new MockHttpServletResponse(), (rq, rs) -> {
        });
        verifyNoInteractions(publisher);
    }

    @Test
    void sauFilterMdcDuocXoa() throws Exception {
        AtomicReference<String> inChain = new AtomicReference<>();
        filter.doFilter(get("/api/x"), new MockHttpServletResponse(), (rq, rs) -> {
            MDC.put(LogContext.MDC_USER_ID, "u1");
            inChain.set(MDC.get(LogContext.MDC_REQUEST_ID));
        });
        assertNotNull(inChain.get());
        assertNull(MDC.get(LogContext.MDC_REQUEST_ID));
        assertNull(MDC.get(LogContext.MDC_USER_ID));
    }

    @Test
    void khongBocResponse() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicReference<ServletResponse> seen = new AtomicReference<>();
        filter.doFilter(get("/api/x"), res, (rq, rs) -> seen.set(rs));
        assertSame(res, seen.get());
    }

    @Test
    void headerVaBodyNhayCamBiChe() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setContentType("application/json");
        req.setCharacterEncoding("UTF-8");
        req.addHeader("Authorization", "Bearer abc.def");
        req.addHeader("Cookie", "sid=zzz");
        req.setContent("{\"email\":\"a@b.c\",\"password\":\"secret-pw\"}".getBytes(StandardCharsets.UTF_8));
        KpiRecord rec = run(req, new MockHttpServletResponse(), (rq, rs) -> rq.getInputStream().readAllBytes());
        String content = rec.getRequestContent();
        assertFalse(content.contains("secret-pw"));
        assertFalse(content.contains("Bearer"));
        assertFalse(content.contains("sid=zzz"));
        assertTrue(content.contains("***"));
        assertTrue(content.contains("a@b.c"));
    }

    @Test
    void bodyJsonLonHonNguongThiDanhDau() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/x");
        req.setContentType("application/json");
        req.setContent(("{\"k\":\"" + "x".repeat(9000) + "\"}").getBytes(StandardCharsets.UTF_8));
        KpiRecord rec = run(req, new MockHttpServletResponse(), (rq, rs) -> rq.getInputStream().readAllBytes());
        assertTrue(rec.getRequestContent().contains("[omitted-too-large]"));
        assertFalse(rec.getRequestContent().contains("xxxxxxxx"));
    }

    @Test
    void khongCoPublisherVanCapRequestId() throws Exception {
        RequestKpiFilter noKpi = new RequestKpiFilter(null, new KpiProperties());
        MockHttpServletResponse res = new MockHttpServletResponse();
        noKpi.doFilter(get("/api/x"), res, (rq, rs) -> {
        });
        assertNotNull(res.getHeader("X-Request-Id"));
    }
}
