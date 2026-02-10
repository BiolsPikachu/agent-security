package com.agentsecurity.storage.doris;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.storage.api.AuditEventStore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class DorisAuditEventStore implements AuditEventStore {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final DorisJdbcClient jdbcClient;
    private final DorisConnectionConfig config;
    private final ObjectMapper objectMapper;

    public DorisAuditEventStore(DorisJdbcClient jdbcClient,
                                DorisConnectionConfig config,
                                ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void append(AuditEvent event) {
        String sql = "INSERT INTO " + config.auditTable()
                + " (event_id, trace_id, occurred_at, event_type, event_source, payload_json) VALUES (?,?,?,?,?,?)";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, event.eventId());
            statement.setString(2, event.traceId());
            statement.setTimestamp(3, Timestamp.from(event.occurredAt()));
            statement.setString(4, event.type().name());
            statement.setString(5, event.source());
            statement.setString(6, objectMapper.writeValueAsString(event.payload()));
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new RuntimeException("failed to append audit event into doris", exception);
        }
    }

    @Override
    public List<AuditEvent> queryByTraceId(String traceId) {
        String sql = "SELECT event_id, trace_id, occurred_at, event_type, event_source, payload_json FROM "
                + config.auditTable() + " WHERE trace_id = ? ORDER BY occurred_at ASC";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, traceId);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<AuditEvent> events = new ArrayList<>();
                while (resultSet.next()) {
                    events.add(mapEvent(resultSet));
                }
                return events;
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to query audit events by trace id from doris", exception);
        }
    }

    @Override
    public Optional<AuditEvent> findByEventId(String eventId) {
        String sql = "SELECT event_id, trace_id, occurred_at, event_type, event_source, payload_json FROM "
                + config.auditTable() + " WHERE event_id = ? LIMIT 1";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, eventId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapEvent(resultSet));
                }
                return Optional.empty();
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to query audit event by event id from doris", exception);
        }
    }

    @Override
    public List<AuditEvent> queryRecent(int limit) {
        String sql = "SELECT event_id, trace_id, occurred_at, event_type, event_source, payload_json FROM "
                + config.auditTable() + " ORDER BY occurred_at DESC LIMIT ?";
        try (var connection = jdbcClient.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, Math.max(1, limit));
            try (ResultSet resultSet = statement.executeQuery()) {
                List<AuditEvent> events = new ArrayList<>();
                while (resultSet.next()) {
                    events.add(mapEvent(resultSet));
                }
                return events;
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to query recent audit events from doris", exception);
        }
    }

    @Override
    public List<AuditEvent> queryAll() {
        String sql = "SELECT event_id, trace_id, occurred_at, event_type, event_source, payload_json FROM "
                + config.auditTable() + " ORDER BY occurred_at ASC";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            List<AuditEvent> events = new ArrayList<>();
            while (resultSet.next()) {
                events.add(mapEvent(resultSet));
            }
            return events;
        } catch (Exception exception) {
            throw new RuntimeException("failed to query all audit events from doris", exception);
        }
    }

    private AuditEvent mapEvent(ResultSet resultSet) throws Exception {
        String eventId = resultSet.getString("event_id");
        String traceId = resultSet.getString("trace_id");
        Instant occurredAt = Optional.ofNullable(resultSet.getTimestamp("occurred_at"))
                .map(Timestamp::toInstant)
                .orElse(Instant.now());
        AuditEventType eventType = AuditEventType.valueOf(resultSet.getString("event_type"));
        String source = resultSet.getString("event_source");
        String payloadJson = resultSet.getString("payload_json");
        Map<String, Object> payload = payloadJson == null || payloadJson.isBlank()
                ? Map.of()
                : objectMapper.readValue(payloadJson, MAP_TYPE);
        return new AuditEvent(eventId, traceId, occurredAt, eventType, source, payload);
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }
        String sql = "CREATE TABLE IF NOT EXISTS " + config.auditTable() + " ("
                + "event_id VARCHAR(128),"
                + "trace_id VARCHAR(128),"
                + "occurred_at DATETIME(3),"
                + "event_type VARCHAR(64),"
                + "event_source VARCHAR(128),"
                + "payload_json STRING"
                + ")";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (Exception ignored) {
            // schema can be pre-created externally in production
        }
    }
}
