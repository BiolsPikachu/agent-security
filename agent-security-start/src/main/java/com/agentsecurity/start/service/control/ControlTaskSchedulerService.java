package com.agentsecurity.start.service.control;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

public class ControlTaskSchedulerService {

    private final GatewayRuntimeProperties properties;
    private final ControlCenterService controlCenterService;

    public ControlTaskSchedulerService(GatewayRuntimeProperties properties,
                                       ControlCenterService controlCenterService) {
        this.properties = properties;
        this.controlCenterService = controlCenterService;
    }

    @Scheduled(
            initialDelayString = "${agent.security.control.scheduler.initial-delay-millis:10000}",
            fixedDelayString = "${agent.security.control.scheduler.fixed-delay-millis:30000}"
    )
    public void runDueMcpScanTasks() {
        if (!properties.getControl().isEnabled() || !properties.getControl().getScheduler().isEnabled()) {
            return;
        }
        controlCenterService.runDueTasks(
                Instant.now(),
                Math.max(1, properties.getControl().getScheduler().getBatchSize())
        );
    }
}
