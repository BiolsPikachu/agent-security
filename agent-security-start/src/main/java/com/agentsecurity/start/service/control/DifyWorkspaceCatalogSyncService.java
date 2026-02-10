package com.agentsecurity.start.service.control;

import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.SQLFeatureNotSupportedException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Logger;

public class DifyWorkspaceCatalogSyncService {

    private static final TypeReference<Map<String, Object>> OBJECT_MAP_TYPE = new TypeReference<>() {
    };

    private static final List<String> DEFAULT_POSTGRES_DRIVER_JAR_CANDIDATES = List.of(
            "~/.m2/repository/org/postgresql/postgresql/42.7.5/postgresql-42.7.5.jar",
            "~/.m2/repository/org/postgresql/postgresql/42.3.8/postgresql-42.3.8.jar"
    );

    private final ObjectMapper objectMapper;
    private final GatewayRuntimeProperties properties;
    private volatile boolean postgresDriverLoaded;

    public DifyWorkspaceCatalogSyncService(GatewayRuntimeProperties properties,
                                           ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public WorkspaceCatalogSnapshot fetchWorkspaceCatalog(Map<String, Object> rawWorkspaceCatalogConfig) {
        WorkspaceCatalogConfig config = WorkspaceCatalogConfig.from(rawWorkspaceCatalogConfig, properties);
        try (Connection connection = openConnection(config)) {
            Map<String, String> tenantNames = queryTenantNames(connection, config);
            Map<String, ApiTokenSummary> tokenSummaries = config.includeApiTokens()
                    ? queryApiTokenSummaries(connection, config)
                    : Map.of();
            Map<String, WorkflowSummary> workflowSummaries = config.includeWorkflows()
                    ? queryWorkflowSummaries(connection, config)
                    : Map.of();
            Map<String, List<McpServerSummary>> mcpServers = config.includeMcpServers()
                    ? queryMcpServers(connection, config)
                    : Map.of();
            Map<String, TriggerSummary> triggerSummaries = config.includeTriggers()
                    ? queryTriggerSummaries(connection, config)
                    : Map.of();
            List<WorkspaceAppRecord> apps = queryApps(connection, config, tenantNames, tokenSummaries, workflowSummaries, mcpServers, triggerSummaries);
            return new WorkspaceCatalogSnapshot(
                    config.jdbcUrl(),
                    config.tenantId(),
                    apps
            );
        } catch (SQLException exception) {
            throw new RuntimeException("failed to query dify workspace catalog from postgres", exception);
        }
    }

    private Connection openConnection(WorkspaceCatalogConfig config) throws SQLException {
        ensurePostgresDriverLoaded(config);
        Properties jdbcProps = new Properties();
        if (config.username() != null && !config.username().isBlank()) {
            jdbcProps.setProperty("user", config.username());
        }
        if (config.password() != null && !config.password().isBlank()) {
            jdbcProps.setProperty("password", config.password());
        }
        int connectTimeoutSeconds = Math.max(1, config.connectTimeoutMillis() / 1000);
        int queryTimeoutSeconds = Math.max(1, config.queryTimeoutMillis() / 1000);
        jdbcProps.setProperty("connectTimeout", String.valueOf(connectTimeoutSeconds));
        jdbcProps.setProperty("socketTimeout", String.valueOf(queryTimeoutSeconds));
        return DriverManager.getConnection(config.jdbcUrl(), jdbcProps);
    }

    private void ensurePostgresDriverLoaded(WorkspaceCatalogConfig config) {
        if (postgresDriverLoaded) {
            return;
        }
        synchronized (this) {
            if (postgresDriverLoaded) {
                return;
            }
            try {
                Class.forName("org.postgresql.Driver");
                postgresDriverLoaded = true;
                return;
            } catch (ClassNotFoundException ignored) {
                // Continue to dynamic load fallback.
            }

            List<String> candidates = new ArrayList<>();
            if (config.driverJarPath() != null && !config.driverJarPath().isBlank()) {
                candidates.add(config.driverJarPath());
            }
            candidates.addAll(DEFAULT_POSTGRES_DRIVER_JAR_CANDIDATES);

            for (String candidate : candidates) {
                File jarFile = new File(expandHome(candidate));
                if (!jarFile.isFile()) {
                    continue;
                }
                try {
                    URL jarUrl = jarFile.toURI().toURL();
                    URLClassLoader classLoader = new URLClassLoader(new URL[]{jarUrl}, getClass().getClassLoader());
                    Class<?> driverClass = Class.forName("org.postgresql.Driver", true, classLoader);
                    Driver driver = (Driver) driverClass.getDeclaredConstructor().newInstance();
                    DriverManager.registerDriver(new DriverShim(driver));
                    postgresDriverLoaded = true;
                    return;
                } catch (Exception ignored) {
                    // Try next candidate.
                }
            }
            throw new IllegalStateException(
                    "PostgreSQL JDBC driver not found. Add org.postgresql:postgresql to classpath "
                            + "or set authConfig.workspaceCatalog.postgres.driverJarPath");
        }
    }

    private String expandHome(String path) {
        if (path == null || path.isBlank()) {
            return path;
        }
        if (path.startsWith("~/")) {
            return System.getProperty("user.home") + path.substring(1);
        }
        return path;
    }

    private Map<String, String> queryTenantNames(Connection connection,
                                                 WorkspaceCatalogConfig config) throws SQLException {
        String sql = """
                select id::text as tenant_id, name
                from tenants
                """;
        if (config.tenantId() != null) {
            sql += " where id::text = ? ";
        }
        Map<String, String> tenantNames = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            if (config.tenantId() != null) {
                statement.setString(1, config.tenantId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    tenantNames.put(resultSet.getString("tenant_id"), resultSet.getString("name"));
                }
            }
        }
        return tenantNames;
    }

    private List<WorkspaceAppRecord> queryApps(Connection connection,
                                               WorkspaceCatalogConfig config,
                                               Map<String, String> tenantNames,
                                               Map<String, ApiTokenSummary> tokenSummaries,
                                               Map<String, WorkflowSummary> workflowSummaries,
                                               Map<String, List<McpServerSummary>> mcpServers,
                                               Map<String, TriggerSummary> triggerSummaries) throws SQLException {
        String sql = """
                select id::text as app_id,
                       tenant_id::text as tenant_id,
                       name,
                       mode,
                       status,
                       enable_api,
                       enable_site,
                       description,
                       created_at,
                       updated_at
                from apps
                """;
        if (config.tenantId() != null) {
            sql += " where tenant_id::text = ? ";
        }
        sql += " order by updated_at desc limit ? ";

        List<WorkspaceAppRecord> apps = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            int index = 1;
            if (config.tenantId() != null) {
                statement.setString(index++, config.tenantId());
            }
            statement.setInt(index, config.maxAppsPerSync());
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String appId = resultSet.getString("app_id");
                    String tenantId = resultSet.getString("tenant_id");
                    apps.add(new WorkspaceAppRecord(
                            appId,
                            tenantId,
                            tenantNames.getOrDefault(tenantId, ""),
                            resultSet.getString("name"),
                            resultSet.getString("mode"),
                            resultSet.getString("status"),
                            resultSet.getBoolean("enable_api"),
                            resultSet.getBoolean("enable_site"),
                            resultSet.getString("description"),
                            toInstant(resultSet.getTimestamp("created_at")),
                            toInstant(resultSet.getTimestamp("updated_at")),
                            tokenSummaries.get(appId),
                            workflowSummaries.get(appId),
                            mcpServers.getOrDefault(appId, List.of()),
                            triggerSummaries.get(appId)
                    ));
                }
            }
        }
        return apps;
    }

    private Map<String, ApiTokenSummary> queryApiTokenSummaries(Connection connection,
                                                                WorkspaceCatalogConfig config) throws SQLException {
        String sql = """
                select distinct on (app_id)
                       app_id::text as app_id,
                       token,
                       last_used_at,
                       created_at
                from api_tokens
                where type = 'app'
                """;
        if (config.tenantId() != null) {
            sql += " and tenant_id::text = ? ";
        }
        sql += " order by app_id, created_at desc ";

        Map<String, ApiTokenSummary> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            if (config.tenantId() != null) {
                statement.setString(1, config.tenantId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String appId = resultSet.getString("app_id");
                    String token = resultSet.getString("token");
                    String tokenPrefix = token == null ? null : token.substring(0, Math.min(token.length(), 12));
                    result.put(appId, new ApiTokenSummary(
                            tokenPrefix,
                            toInstant(resultSet.getTimestamp("last_used_at")),
                            toInstant(resultSet.getTimestamp("created_at"))
                    ));
                }
            }
        }
        return result;
    }

    private Map<String, WorkflowSummary> queryWorkflowSummaries(Connection connection,
                                                                WorkspaceCatalogConfig config) throws SQLException {
        String sql = """
                select x.app_id,
                       x.type,
                       x.version,
                       x.graph,
                       x.features,
                       x.updated_at
                from (
                    select app_id::text as app_id,
                           type,
                           version,
                           graph,
                           features,
                           updated_at,
                           row_number() over(partition by app_id order by updated_at desc) as rn
                    from workflows
                """;
        if (config.tenantId() != null) {
            sql += " where tenant_id::text = ? ";
        }
        sql += """
                ) x
                where x.rn = 1
                """;

        Map<String, WorkflowSummary> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            if (config.tenantId() != null) {
                statement.setString(1, config.tenantId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String appId = resultSet.getString("app_id");
                    String graphText = resultSet.getString("graph");
                    String featureText = resultSet.getString("features");
                    result.put(appId, summarizeWorkflow(
                            resultSet.getString("type"),
                            resultSet.getString("version"),
                            toInstant(resultSet.getTimestamp("updated_at")),
                            graphText,
                            featureText
                    ));
                }
            }
        }
        return result;
    }

    private Map<String, List<McpServerSummary>> queryMcpServers(Connection connection,
                                                                WorkspaceCatalogConfig config) throws SQLException {
        String sql = """
                select app_id::text as app_id,
                       name,
                       description,
                       server_code,
                       status,
                       parameters,
                       updated_at
                from app_mcp_servers
                """;
        if (config.tenantId() != null) {
            sql += " where tenant_id::text = ? ";
        }
        sql += " order by updated_at desc ";

        Map<String, List<McpServerSummary>> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            if (config.tenantId() != null) {
                statement.setString(1, config.tenantId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String appId = resultSet.getString("app_id");
                    List<McpServerSummary> appServers = result.computeIfAbsent(appId, ignored -> new ArrayList<>());
                    appServers.add(new McpServerSummary(
                            resultSet.getString("name"),
                            resultSet.getString("description"),
                            resultSet.getString("server_code"),
                            resultSet.getString("status"),
                            parseJsonObject(resultSet.getString("parameters")),
                            toInstant(resultSet.getTimestamp("updated_at"))
                    ));
                }
            }
        }
        return result;
    }

    private Map<String, TriggerSummary> queryTriggerSummaries(Connection connection,
                                                              WorkspaceCatalogConfig config) throws SQLException {
        String sql = """
                select app_id::text as app_id,
                       count(*) as trigger_count,
                       max(updated_at) as updated_at
                from app_triggers
                """;
        if (config.tenantId() != null) {
            sql += " where tenant_id::text = ? ";
        }
        sql += " group by app_id ";

        Map<String, TriggerSummary> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(Math.max(1, config.queryTimeoutMillis() / 1000));
            if (config.tenantId() != null) {
                statement.setString(1, config.tenantId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String appId = resultSet.getString("app_id");
                    result.put(appId, new TriggerSummary(
                            resultSet.getInt("trigger_count"),
                            toInstant(resultSet.getTimestamp("updated_at"))
                    ));
                }
            }
        }
        return result;
    }

    private WorkflowSummary summarizeWorkflow(String workflowType,
                                              String workflowVersion,
                                              Instant updatedAt,
                                              String graphText,
                                              String featureText) {
        Map<String, Object> graph = parseJsonObject(graphText);
        Map<String, Object> features = parseJsonObject(featureText);
        List<String> nodeTypes = new ArrayList<>();
        int nodeCount = 0;

        Object nodesObj = graph.get("nodes");
        if (nodesObj instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                if (!(item instanceof Map<?, ?> nodeMap)) {
                    continue;
                }
                nodeCount += 1;
                Object dataObj = nodeMap.get("data");
                if (!(dataObj instanceof Map<?, ?> dataMap)) {
                    continue;
                }
                Object typeObj = dataMap.get("type");
                if (typeObj == null) {
                    continue;
                }
                String type = String.valueOf(typeObj).trim();
                if (!type.isBlank() && !nodeTypes.contains(type)) {
                    nodeTypes.add(type);
                }
            }
        }

        Map<String, Object> featureSnapshot = new LinkedHashMap<>();
        copyIfPresent(featureSnapshot, features, "opening_statement");
        copyIfPresent(featureSnapshot, features, "suggested_questions");
        copyIfPresent(featureSnapshot, features, "suggested_questions_after_answer");
        copyIfPresent(featureSnapshot, features, "speech_to_text");
        copyIfPresent(featureSnapshot, features, "text_to_speech");
        copyIfPresent(featureSnapshot, features, "retriever_resource");
        copyIfPresent(featureSnapshot, features, "sensitive_word_avoidance");

        return new WorkflowSummary(
                workflowType,
                workflowVersion,
                updatedAt,
                nodeCount,
                nodeTypes,
                featureSnapshot
        );
    }

    private void copyIfPresent(Map<String, Object> target,
                               Map<String, Object> source,
                               String key) {
        if (source.containsKey(key)) {
            target.put(key, source.get(key));
        }
    }

    private Map<String, Object> parseJsonObject(String text) {
        if (text == null || text.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> map = objectMapper.readValue(text, OBJECT_MAP_TYPE);
            return map == null ? Map.of() : map;
        } catch (Exception ignored) {
            return Map.of("_raw", text);
        }
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isBlank() ? null : text;
    }

    private boolean asBoolean(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        String text = value.toString().trim().toLowerCase(Locale.ROOT);
        if (text.isBlank()) {
            return defaultValue;
        }
        return "true".equals(text) || "1".equals(text) || "yes".equals(text) || "y".equals(text);
    }

    private int asInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<Object, Object>) map).entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    public record WorkspaceCatalogSnapshot(
            String jdbcUrl,
            String tenantIdFilter,
            List<WorkspaceAppRecord> apps
    ) {
    }

    public record WorkspaceAppRecord(
            String appId,
            String tenantId,
            String tenantName,
            String appName,
            String appMode,
            String appStatus,
            boolean enableApi,
            boolean enableSite,
            String description,
            Instant createdAt,
            Instant updatedAt,
            ApiTokenSummary apiTokenSummary,
            WorkflowSummary workflowSummary,
            List<McpServerSummary> mcpServers,
            TriggerSummary triggerSummary
    ) {
    }

    public record ApiTokenSummary(
            String tokenPrefix,
            Instant lastUsedAt,
            Instant createdAt
    ) {
    }

    public record WorkflowSummary(
            String workflowType,
            String workflowVersion,
            Instant updatedAt,
            int nodeCount,
            List<String> nodeTypes,
            Map<String, Object> featureSnapshot
    ) {
    }

    public record McpServerSummary(
            String name,
            String description,
            String serverCode,
            String status,
            Map<String, Object> parameters,
            Instant updatedAt
    ) {
    }

    public record TriggerSummary(
            int triggerCount,
            Instant updatedAt
    ) {
    }

    private record WorkspaceCatalogConfig(
            String jdbcUrl,
            String username,
            String password,
            String driverJarPath,
            String tenantId,
            boolean includeApiTokens,
            boolean includeWorkflows,
            boolean includeMcpServers,
            boolean includeTriggers,
            int maxAppsPerSync,
            int connectTimeoutMillis,
            int queryTimeoutMillis
    ) {
        private static WorkspaceCatalogConfig from(Map<String, Object> rawConfig,
                                                   GatewayRuntimeProperties properties) {
            Map<String, Object> config = rawConfig == null ? Map.of() : rawConfig;
            Map<String, Object> postgres = asMapStatic(config.get("postgres"));
            GatewayRuntimeProperties.Control.DifySync syncProperties = properties.getControl().getDifySync();

            String jdbcUrl = firstNonBlankStatic(
                    stringValueStatic(config.get("jdbcUrl")),
                    stringValueStatic(postgres.get("jdbcUrl"))
            );
            if (jdbcUrl == null || jdbcUrl.isBlank()) {
                throw new IllegalArgumentException("workspaceCatalog.postgres.jdbcUrl is required");
            }
            String username = firstNonBlankStatic(
                    stringValueStatic(config.get("username")),
                    stringValueStatic(postgres.get("username")),
                    "postgres"
            );
            String password = firstNonBlankStatic(
                    stringValueStatic(config.get("password")),
                    stringValueStatic(postgres.get("password"))
            );
            String driverJarPath = firstNonBlankStatic(
                    stringValueStatic(config.get("driverJarPath")),
                    stringValueStatic(postgres.get("driverJarPath"))
            );
            String tenantId = firstNonBlankStatic(
                    stringValueStatic(config.get("tenantId")),
                    stringValueStatic(postgres.get("tenantId"))
            );

            int maxApps = Math.max(1, asIntStatic(
                    firstNonBlankStatic(
                            stringValueStatic(config.get("maxAppsPerSync")),
                            stringValueStatic(postgres.get("maxAppsPerSync"))
                    ),
                    Math.max(1, syncProperties.getMaxAppsPerSync())
            ));
            int connectTimeoutMillis = Math.max(500, asIntStatic(
                    firstNonBlankStatic(
                            stringValueStatic(config.get("connectTimeoutMillis")),
                            stringValueStatic(postgres.get("connectTimeoutMillis"))
                    ),
                    Math.max(500, syncProperties.getConnectTimeoutMillis())
            ));
            int queryTimeoutMillis = Math.max(1000, asIntStatic(
                    firstNonBlankStatic(
                            stringValueStatic(config.get("queryTimeoutMillis")),
                            stringValueStatic(postgres.get("queryTimeoutMillis"))
                    ),
                    Math.max(1000, syncProperties.getReadTimeoutMillis())
            ));

            return new WorkspaceCatalogConfig(
                    jdbcUrl,
                    username,
                    password,
                    driverJarPath,
                    tenantId,
                    asBooleanStatic(config.get("includeApiTokens"), true),
                    asBooleanStatic(config.get("includeWorkflows"), true),
                    asBooleanStatic(config.get("includeMcpServers"), true),
                    asBooleanStatic(config.get("includeTriggers"), true),
                    maxApps,
                    connectTimeoutMillis,
                    queryTimeoutMillis
            );
        }

        @SuppressWarnings("unchecked")
        private static Map<String, Object> asMapStatic(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                return Map.of();
            }
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<Object, Object>) map).entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }

        private static String stringValueStatic(Object value) {
            if (value == null) {
                return null;
            }
            String text = String.valueOf(value).trim();
            return text.isBlank() ? null : text;
        }

        private static int asIntStatic(String value, int defaultValue) {
            if (value == null || value.isBlank()) {
                return defaultValue;
            }
            try {
                return Integer.parseInt(value);
            } catch (Exception ignored) {
                return defaultValue;
            }
        }

        private static boolean asBooleanStatic(Object value, boolean defaultValue) {
            if (value == null) {
                return defaultValue;
            }
            if (value instanceof Boolean bool) {
                return bool;
            }
            if (value instanceof Number number) {
                return number.intValue() != 0;
            }
            String text = value.toString().trim().toLowerCase(Locale.ROOT);
            if (text.isBlank()) {
                return defaultValue;
            }
            return "true".equals(text) || "1".equals(text) || "yes".equals(text) || "y".equals(text);
        }

        private static String firstNonBlankStatic(String... values) {
            if (values == null) {
                return null;
            }
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
            return null;
        }
    }

    private static final class DriverShim implements Driver {
        private final Driver delegate;

        private DriverShim(Driver delegate) {
            this.delegate = delegate;
        }

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            return delegate.connect(url, info);
        }

        @Override
        public boolean acceptsURL(String url) throws SQLException {
            return delegate.acceptsURL(url);
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException {
            return delegate.getPropertyInfo(url, info);
        }

        @Override
        public int getMajorVersion() {
            return delegate.getMajorVersion();
        }

        @Override
        public int getMinorVersion() {
            return delegate.getMinorVersion();
        }

        @Override
        public boolean jdbcCompliant() {
            return delegate.jdbcCompliant();
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            return delegate.getParentLogger();
        }
    }
}
