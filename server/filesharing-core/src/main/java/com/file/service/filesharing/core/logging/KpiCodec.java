package com.file.service.filesharing.core.logging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/** Chuyen KpiRecord <-> JSON tren day Kafka. Thoi gian la chuoi ISO-8601 UTC. */
public final class KpiCodec {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private KpiCodec() {
    }

    public static String toJson(KpiRecord record) {
        try {
            return MAPPER.writeValueAsString(record);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("kpi serialize failed", e);
        }
    }

    /** Nem IllegalArgumentException khi khong phai JSON hoac thieu eventId/startTime. */
    public static KpiRecord fromJson(String json) {
        KpiRecord r;
        try {
            r = MAPPER.readValue(json, KpiRecord.class);
        } catch (JsonProcessingException | RuntimeException e) {
            throw new IllegalArgumentException("kpi is not valid json", e);
        }
        if (r == null || isBlank(r.getEventId())) {
            throw new IllegalArgumentException("kpi eventId is required");
        }
        if (r.getStartTime() == null) {
            throw new IllegalArgumentException("kpi startTime is required");
        }
        return r;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
