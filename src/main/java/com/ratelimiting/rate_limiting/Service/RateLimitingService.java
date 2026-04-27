package com.ratelimiting.rate_limiting.Service;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.function.Supplier;

@Service
public class RateLimitingService {
    private static final int REQUEST_PER_MINUTE = 10;
    private final ProxyManager<String> proxyManager;

    public RateLimitingService(ProxyManager<String> proxyManager) {
        this.proxyManager = proxyManager;
    }

    public Bucket resolveBucket(String key) {
        Supplier<BucketConfiguration> configSupplier = this::getConfig;
        return proxyManager.builder()
                .build(key, configSupplier);
    }

    private BucketConfiguration getConfig() {
        return BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(REQUEST_PER_MINUTE)
                        .refillIntervally(REQUEST_PER_MINUTE, Duration.ofMinutes(1))
                        .build())
                .build();
    }
}
