package com.file.service.filesharing.core.logging;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KpiMaskerTest {

    private static final List<String> FIELDS = List.of("password", "token");

    @Test
    void cheKhoaLongNhauMoiCap() {
        String out = KpiMasker.maskJsonBody("{\"a\":{\"b\":{\"Password\":\"p1\"}},\"list\":[{\"token\":\"t1\",\"x\":1}]}", FIELDS, 8192);
        assertFalse(out.contains("p1"));
        assertFalse(out.contains("t1"));
        assertTrue(out.contains("\"x\":1"));
        assertTrue(out.contains(KpiMasker.MASK));
    }

    @Test
    void headerAuthorizationVaCookieBiCheKhongPhanBietHoaThuong() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer abc");
        h.put("COOKIE", "sid=1");
        h.put("Accept", "json");
        Map<String, String> out = KpiMasker.maskHeaders(h, List.of("authorization", "cookie", "set-cookie"));
        assertEquals(KpiMasker.MASK, out.get("Authorization"));
        assertEquals(KpiMasker.MASK, out.get("COOKIE"));
        assertEquals("json", out.get("Accept"));
    }

    @Test
    void queryCheTokenVaChuKyS3() {
        String out = KpiMasker.maskQuery("a=1&token=secret&X-Amz-Signature=sig&b=2", List.of("token", "X-Amz-Signature"));
        assertEquals("a=1&token=***&X-Amz-Signature=***&b=2", out);
    }

    @Test
    void bodyVuotNguongKhongCatMaTraMarker() {
        String body = "{\"k\":\"" + "x".repeat(8193) + "\"}";
        assertEquals(KpiMasker.TOO_LARGE, KpiMasker.maskJsonBody(body, FIELDS, 8192));
    }

    @Test
    void bodyKhongPhaiJsonTraMarker() {
        assertEquals(KpiMasker.UNPARSABLE, KpiMasker.maskJsonBody("password=abc", FIELDS, 8192));
        assertEquals(KpiMasker.UNPARSABLE, KpiMasker.maskJsonBody("{\"a\":", FIELDS, 8192));
    }

    @Test
    void bodyRongTraNull() {
        assertNull(KpiMasker.maskJsonBody("", FIELDS, 8192));
        assertNull(KpiMasker.maskJsonBody(null, FIELDS, 8192));
    }
}
