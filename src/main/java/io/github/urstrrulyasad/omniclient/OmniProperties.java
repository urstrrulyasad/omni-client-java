package io.github.urstrrulyasad.omniclient;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties("omni.client")
public class OmniProperties {
    private boolean enabled = true;
    private boolean allowHttp = false;
    private List<String> allowedOrigins = new ArrayList<>();
    private int apacheThresholdBytes = 16 * 1024;
    private int webThresholdBytes = 128 * 1024;
    private int grpcThresholdBytes = 256 * 1024;
    private int maxRequestBytes = 4 * 1024 * 1024;
    private int maxResponseBytes = 8 * 1024 * 1024;
    private Duration connectTimeout = Duration.ofSeconds(3);
    private Duration timeout = Duration.ofSeconds(15);
    private int maxConcurrency = 32;
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { enabled = v; }
    public boolean isAllowHttp() { return allowHttp; }
    public void setAllowHttp(boolean v) { allowHttp = v; }
    public List<String> getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(List<String> v) { allowedOrigins = v; }
    public int getApacheThresholdBytes() { return apacheThresholdBytes; }
    public void setApacheThresholdBytes(int v) { apacheThresholdBytes = v; }
    public int getWebThresholdBytes() { return webThresholdBytes; }
    public void setWebThresholdBytes(int v) { webThresholdBytes = v; }
    public int getGrpcThresholdBytes() { return grpcThresholdBytes; }
    public void setGrpcThresholdBytes(int v) { grpcThresholdBytes = v; }
    public int getMaxRequestBytes() { return maxRequestBytes; }
    public void setMaxRequestBytes(int v) { maxRequestBytes = v; }
    public int getMaxResponseBytes() { return maxResponseBytes; }
    public void setMaxResponseBytes(int v) { maxResponseBytes = v; }
    public Duration getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(Duration v) { connectTimeout = v; }
    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration v) { timeout = v; }
    public int getMaxConcurrency() { return maxConcurrency; }
    public void setMaxConcurrency(int v) { maxConcurrency = v; }
    public void validate() {
        if (apacheThresholdBytes <= 0 || webThresholdBytes < apacheThresholdBytes ||
                grpcThresholdBytes < webThresholdBytes || maxRequestBytes <= 0 || maxResponseBytes <= 0 ||
                maxConcurrency <= 0 || maxConcurrency > 1024 || connectTimeout == null || timeout == null ||
                connectTimeout.toMillis() < 1 || timeout.toMillis() < 1 || connectTimeout.compareTo(timeout) > 0)
            throw new IllegalArgumentException("Invalid Omni client configuration");
    }
}
