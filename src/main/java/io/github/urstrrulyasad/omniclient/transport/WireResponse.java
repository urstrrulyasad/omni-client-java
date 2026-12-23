package io.github.urstrrulyasad.omniclient.transport;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

public record WireResponse(int status, Map<String,List<String>> headers, byte[] body, boolean oversized) {
    public static WireResponse read(int status, Map<String,List<String>> headers, InputStream in, int max)
            throws IOException {
        if (in == null) return new WireResponse(status, headers, new byte[0], false);
        byte[] data = in.readNBytes(max);
        boolean oversized = data.length == max && in.read() != -1;
        return new WireResponse(status, headers, oversized ? new byte[0] : data, oversized);
    }
}
