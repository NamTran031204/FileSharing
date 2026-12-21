package com.file.service.filesharing.core.logging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Che du lieu nhay cam truoc khi dua vao KPI. Khong cat chuoi JSON vi JSON bi cat khong che duoc theo khoa. */
public final class KpiMasker {

    public static final String MASK = "***";
    public static final String TOO_LARGE = "[omitted-too-large]";
    public static final String UNPARSABLE = "[omitted-unparsable]";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private KpiMasker() {
    }

    public static Map<String, String> maskHeaders(Map<String, String> headers, List<String> maskNames) {
        Set<String> names = lower(maskNames);
        Map<String, String> out = new LinkedHashMap<>();
        if (headers == null) {
            return out;
        }
        headers.forEach((k, v) -> out.put(k, k != null && names.contains(k.toLowerCase(Locale.ROOT)) ? MASK : v));
        return out;
    }

    /** Parse, che theo khoa o moi cap long nhau, roi serialize. Qua maxBytes hoac khong parse duoc thi tra marker. */
    public static String maskJsonBody(String body, List<String> maskFields, int maxBytes) {
        if (body == null || body.isEmpty()) {
            return null;
        }
        if (body.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            return TOO_LARGE;
        }
        try {
            JsonNode root = MAPPER.readTree(body);
            if (root == null || !(root.isObject() || root.isArray())) {
                return UNPARSABLE;
            }
            maskNode(root, lower(maskFields));
            return MAPPER.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            return UNPARSABLE;
        }
    }

    public static String maskQuery(String query, List<String> maskParams) {
        if (query == null || query.isEmpty()) {
            return query;
        }
        Set<String> names = lower(maskParams);
        StringBuilder sb = new StringBuilder();
        for (String part : query.split("&", -1)) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            int eq = part.indexOf('=');
            String name = eq < 0 ? part : part.substring(0, eq);
            if (eq >= 0 && names.contains(name.toLowerCase(Locale.ROOT))) {
                sb.append(name).append('=').append(MASK);
            } else {
                sb.append(part);
            }
        }
        return sb.toString();
    }

    public static String truncate(String s, int max) {
        if (s == null || s.length() <= max) {
            return s;
        }
        return s.substring(0, max);
    }

    private static void maskNode(JsonNode node, Set<String> names) {
        if (node instanceof ObjectNode obj) {
            obj.fieldNames().forEachRemaining(f -> {
                if (names.contains(f.toLowerCase(Locale.ROOT))) {
                    obj.put(f, MASK);
                } else {
                    maskNode(obj.get(f), names);
                }
            });
        } else if (node instanceof ArrayNode arr) {
            arr.forEach(n -> maskNode(n, names));
        }
    }

    private static Set<String> lower(List<String> src) {
        if (src == null) {
            return Set.of();
        }
        return src.stream().filter(s -> s != null).map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }
}
