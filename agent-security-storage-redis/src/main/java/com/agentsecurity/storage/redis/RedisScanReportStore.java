package com.agentsecurity.storage.redis;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.storage.api.ScanReportStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class RedisScanReportStore implements ScanReportStore {

    private static final String REPORT_KEY_PREFIX = "scan:report:";
    private static final String RECENT_KEY = "scan:report:recent";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final int cacheSize;

    public RedisScanReportStore(RedisRespClient redisClient,
                                ObjectMapper objectMapper,
                                Duration ttl,
                                int cacheSize) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
        this.ttl = ttl == null ? Duration.ofDays(14) : ttl;
        this.cacheSize = Math.max(100, cacheSize);
    }

    @Override
    public void save(ScanReport report) {
        try {
            String key = REPORT_KEY_PREFIX + report.reportId();
            String serialized = objectMapper.writeValueAsString(report);
            redisClient.set(key, serialized);
            redisClient.rpush(RECENT_KEY, report.reportId());
            redisClient.ltrim(RECENT_KEY, -cacheSize, -1);
            long ttlSeconds = Math.max(60, ttl.toSeconds());
            redisClient.expireSeconds(key, ttlSeconds);
            redisClient.expireSeconds(RECENT_KEY, ttlSeconds);
        } catch (Exception exception) {
            throw new RuntimeException("failed to write scan report to redis", exception);
        }
    }

    @Override
    public Optional<ScanReport> findByReportId(String reportId) {
        try {
            String payload = redisClient.getString(REPORT_KEY_PREFIX + reportId);
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(payload, ScanReport.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read scan report from redis", exception);
        }
    }

    @Override
    public List<ScanReport> listRecent(int limit) {
        int safeLimit = Math.max(1, limit);
        List<String> ids = redisClient.lrangeStrings(RECENT_KEY, -safeLimit, -1);
        List<ScanReport> reports = new ArrayList<>();
        for (String id : ids) {
            findByReportId(id).ifPresent(reports::add);
        }
        reports.sort(Comparator.comparing(ScanReport::startedAt).reversed());
        return reports;
    }
}
