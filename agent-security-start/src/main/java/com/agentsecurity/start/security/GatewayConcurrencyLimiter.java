package com.agentsecurity.start.security;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.exception.TooManyRequestsException;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class GatewayConcurrencyLimiter {

    private final Semaphore modelSemaphore;
    private final Semaphore toolSemaphore;

    public GatewayConcurrencyLimiter(GatewayRuntimeProperties properties) {
        this.modelSemaphore = new Semaphore(Math.max(1, properties.getGateway().getMaxModelInFlight()), true);
        this.toolSemaphore = new Semaphore(Math.max(1, properties.getGateway().getMaxToolInFlight()), true);
    }

    public <T> T executeModelCall(CallableWithException<T> callable) {
        return execute(callable, modelSemaphore, "model gateway is busy");
    }

    public <T> T executeToolCall(CallableWithException<T> callable) {
        return execute(callable, toolSemaphore, "tool gateway is busy");
    }

    private <T> T execute(CallableWithException<T> callable, Semaphore semaphore, String rejectMessage) {
        boolean acquired = false;
        try {
            acquired = semaphore.tryAcquire(200, TimeUnit.MILLISECONDS);
            if (!acquired) {
                throw new TooManyRequestsException(rejectMessage);
            }
            return callable.call();
        } catch (TooManyRequestsException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new TooManyRequestsException("request interrupted while waiting for gateway slots");
        } catch (Exception exception) {
            throw new RuntimeException(exception);
        } finally {
            if (acquired) {
                semaphore.release();
            }
        }
    }

    @FunctionalInterface
    public interface CallableWithException<T> {
        T call() throws Exception;
    }
}
