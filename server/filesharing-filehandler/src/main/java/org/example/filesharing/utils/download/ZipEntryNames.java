package org.example.filesharing.utils.download;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ten entry trong zip: lam sach de giai nen an toan tren Windows/macOS/Linux
 * va chong trung ten trong cung thu muc (khong phan biet hoa thuong vi Windows).
 */
public final class ZipEntryNames {

    private static final String FORBIDDEN = "/\\:*?\"<>|";

    // thu muc -> ten da dung (chu thuong), file va folder dung chung
    private final Map<String, Set<String>> used = new HashMap<>();

    /** Bo ky tu cam va ky tu dieu khien, cat khoang trang/dau cham cuoi; rong, "." hoac ".." thanh "_". */
    public static String sanitize(String raw) {
        if (raw == null) {
            return "_";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        raw.codePoints().forEach(cp -> {
            if (cp >= 0x20 && cp != 0x7f && FORBIDDEN.indexOf(cp) < 0) {
                sb.appendCodePoint(cp);
            }
        });
        int end = sb.length();
        while (end > 0 && (sb.charAt(end - 1) == ' ' || sb.charAt(end - 1) == '.')) {
            end--;
        }
        String name = sb.substring(0, end);
        return name.isEmpty() ? "_" : name;
    }

    /** Ten duy nhat trong dirPath; trung thi chen " (n)" truoc phan mo rong. */
    public String claim(String dirPath, String name) {
        String base = sanitize(name);
        Set<String> names = used.computeIfAbsent(dirPath, k -> new HashSet<>());
        if (names.add(base.toLowerCase(Locale.ROOT))) {
            return base;
        }
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String ext = dot > 0 ? base.substring(dot) : "";
        for (int n = 2; ; n++) {
            String candidate = stem + " (" + n + ")" + ext;
            if (names.add(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
        }
    }
}
