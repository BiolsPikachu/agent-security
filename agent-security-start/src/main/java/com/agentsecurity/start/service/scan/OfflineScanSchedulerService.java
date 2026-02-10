package com.agentsecurity.start.service.scan;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import org.springframework.scheduling.annotation.Scheduled;

public class OfflineScanSchedulerService {

    private final GatewayRuntimeProperties properties;
    private final OfflineScanService offlineScanService;

    public OfflineScanSchedulerService(GatewayRuntimeProperties properties,
                                       OfflineScanService offlineScanService) {
        this.properties = properties;
        this.offlineScanService = offlineScanService;
    }

    @Scheduled(
            initialDelayString = "${agent.security.offline-scan.initial-delay-millis:30000}",
            fixedDelayString = "${agent.security.offline-scan.fixed-delay-millis:300000}"
    )
    public void scheduledScan() {
        if (!properties.getOfflineScan().isEnabled()) {
            return;
        }
        offlineScanService.runFullScan(properties.getOfflineScan().getTenantId(), "scheduled");
    }
}
