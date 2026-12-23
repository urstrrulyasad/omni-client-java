package io.github.urstrrulyasad.omniclient;

import java.util.*;
import java.util.regex.Pattern;

public final class Headers {
    private static final Pattern TOKEN = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
    private static final Set<String> FORBIDDEN = Set.of("host", "content-length", "transfer-encoding",
            "connection", "upgrade", "expect", "proxy-authorization", "proxy-connection",
            "te", "trailer", "keep-alive", "http2-settings");
    private Headers() {}
    public static Map<String, List<String>> copy(Map<String, List<String>> input) {
        if (input == null) return Map.of();
        Map<String, List<String>> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        input.forEach((k,v) -> {
            if (out.put(k, List.copyOf(v)) != null) throw new IllegalArgumentException("Duplicate header");
        });
        return Collections.unmodifiableMap(out);
    }
    public static Map<String, List<String>> validate(Map<String, List<String>> input) {
        var headers = copy(input);
        headers.forEach((k,vs) -> {
            if (!TOKEN.matcher(k).matches() || FORBIDDEN.contains(k.toLowerCase(Locale.ROOT))
                    || vs.isEmpty()) throw new IllegalArgumentException("Invalid request header");
            for (String v : vs) {
                if (v.chars().anyMatch(c -> c < 32 || c > 126))
                    throw new IllegalArgumentException("Invalid request header value");
            }
        });
        return headers;
    }
}
