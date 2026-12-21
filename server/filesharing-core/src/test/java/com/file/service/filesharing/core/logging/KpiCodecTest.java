package com.file.service.filesharing.core.logging;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KpiCodecTest {

    @Test
    void startTimeLaChuoiIsoUtcVaParseNguoc() {
        Instant t = Instant.parse("2026-12-17T10:15:30.123Z");
        KpiRecord r = KpiRecord.builder().eventId("e1").startTime(t).transactionType("HTTP")
                .dataExtend(Map.of("k", "v")).build();
        String json = KpiCodec.toJson(r);
        assertTrue(json.contains("\"startTime\":\"2026-12-17T10:15:30.123Z\""), json);
        KpiRecord back = KpiCodec.fromJson(json);
        assertEquals(t, back.getStartTime());
        assertEquals("e1", back.getEventId());
        assertEquals("v", back.getDataExtend().get("k"));
    }

    @Test
    void thieuStartTimeHoacEventIdThiNemIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> KpiCodec.fromJson("{\"eventId\":\"e\"}"));
        assertThrows(IllegalArgumentException.class, () -> KpiCodec.fromJson("{\"startTime\":\"2026-12-17T10:15:30Z\"}"));
    }

    @Test
    void khongPhaiJsonThiNemIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> KpiCodec.fromJson("khong phai json"));
    }

    @Test
    void truongLaBiBoQua() {
        KpiRecord r = KpiCodec.fromJson("{\"eventId\":\"e\",\"startTime\":\"2026-12-17T10:15:30Z\",\"truongMoi\":1}");
        assertEquals("e", r.getEventId());
    }
}
