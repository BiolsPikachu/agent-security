package com.agentsecurity.start.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "agent.security")
public class GatewayRuntimeProperties {

    private final Auth auth = new Auth();
    private final Provider provider = new Provider();
    private final Gateway gateway = new Gateway();
    private final A2A a2a = new A2A();
    private final Policy policy = new Policy();
    private final Storage storage = new Storage();
    private final Control control = new Control();
    private final OfflineScan offlineScan = new OfflineScan();
    private final Hardening hardening = new Hardening();

    public Auth getAuth() {
        return auth;
    }

    public Provider getProvider() {
        return provider;
    }

    public Gateway getGateway() {
        return gateway;
    }

    public A2A getA2a() {
        return a2a;
    }

    public Policy getPolicy() {
        return policy;
    }

    public Storage getStorage() {
        return storage;
    }

    public Control getControl() {
        return control;
    }

    public OfflineScan getOfflineScan() {
        return offlineScan;
    }

    public Hardening getHardening() {
        return hardening;
    }

    public static class Auth {
        private boolean enabled = true;
        private String mode = "api-key";
        private boolean requireMtls = false;
        private List<String> apiKeys = new ArrayList<>();
        private final Jwt jwt = new Jwt();
        private final Rbac rbac = new Rbac();
        private final Abac abac = new Abac();
        private final Mtls mtls = new Mtls();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public boolean isRequireMtls() {
            return requireMtls;
        }

        public void setRequireMtls(boolean requireMtls) {
            this.requireMtls = requireMtls;
        }

        public List<String> getApiKeys() {
            return apiKeys;
        }

        public void setApiKeys(List<String> apiKeys) {
            this.apiKeys = apiKeys;
        }

        public Jwt getJwt() {
            return jwt;
        }

        public Rbac getRbac() {
            return rbac;
        }

        public Abac getAbac() {
            return abac;
        }

        public Mtls getMtls() {
            return mtls;
        }

        public static class Jwt {
            private String secret = "change-me-jwt-secret";
            private String issuer = "";
            private String audience = "";
            private long clockSkewSeconds = 60;

            public String getSecret() {
                return secret;
            }

            public void setSecret(String secret) {
                this.secret = secret;
            }

            public String getIssuer() {
                return issuer;
            }

            public void setIssuer(String issuer) {
                this.issuer = issuer;
            }

            public String getAudience() {
                return audience;
            }

            public void setAudience(String audience) {
                this.audience = audience;
            }

            public long getClockSkewSeconds() {
                return clockSkewSeconds;
            }

            public void setClockSkewSeconds(long clockSkewSeconds) {
                this.clockSkewSeconds = clockSkewSeconds;
            }
        }

        public static class Rbac {
            private List<String> adminRoles = new ArrayList<>(List.of("admin"));
            private List<String> operatorRoles = new ArrayList<>(List.of("ops", "security", "admin"));
            private List<String> modelInvokeRoles = new ArrayList<>(List.of("user", "service", "admin"));
            private List<String> toolInvokeRoles = new ArrayList<>(List.of("user", "service", "admin"));
            private List<String> skillInvokeRoles = new ArrayList<>(List.of("user", "service", "admin"));
            private List<String> a2aInvokeRoles = new ArrayList<>(List.of("service", "admin"));
            private List<String> scanRoles = new ArrayList<>(List.of("security", "admin"));
            private List<String> policyRoles = new ArrayList<>(List.of("admin"));
            private List<String> auditRoles = new ArrayList<>(List.of("security", "admin"));

            public List<String> getAdminRoles() {
                return adminRoles;
            }

            public void setAdminRoles(List<String> adminRoles) {
                this.adminRoles = adminRoles;
            }

            public List<String> getOperatorRoles() {
                return operatorRoles;
            }

            public void setOperatorRoles(List<String> operatorRoles) {
                this.operatorRoles = operatorRoles;
            }

            public List<String> getModelInvokeRoles() {
                return modelInvokeRoles;
            }

            public void setModelInvokeRoles(List<String> modelInvokeRoles) {
                this.modelInvokeRoles = modelInvokeRoles;
            }

            public List<String> getToolInvokeRoles() {
                return toolInvokeRoles;
            }

            public void setToolInvokeRoles(List<String> toolInvokeRoles) {
                this.toolInvokeRoles = toolInvokeRoles;
            }

            public List<String> getSkillInvokeRoles() {
                return skillInvokeRoles;
            }

            public void setSkillInvokeRoles(List<String> skillInvokeRoles) {
                this.skillInvokeRoles = skillInvokeRoles;
            }

            public List<String> getA2aInvokeRoles() {
                return a2aInvokeRoles;
            }

            public void setA2aInvokeRoles(List<String> a2aInvokeRoles) {
                this.a2aInvokeRoles = a2aInvokeRoles;
            }

            public List<String> getScanRoles() {
                return scanRoles;
            }

            public void setScanRoles(List<String> scanRoles) {
                this.scanRoles = scanRoles;
            }

            public List<String> getPolicyRoles() {
                return policyRoles;
            }

            public void setPolicyRoles(List<String> policyRoles) {
                this.policyRoles = policyRoles;
            }

            public List<String> getAuditRoles() {
                return auditRoles;
            }

            public void setAuditRoles(List<String> auditRoles) {
                this.auditRoles = auditRoles;
            }
        }

        public static class Abac {
            private boolean enforceTenantMatch = true;
            private boolean enforceAgentMatch = false;
            private boolean enforceToolScope = true;
            private boolean enforceSkillScope = true;

            public boolean isEnforceTenantMatch() {
                return enforceTenantMatch;
            }

            public void setEnforceTenantMatch(boolean enforceTenantMatch) {
                this.enforceTenantMatch = enforceTenantMatch;
            }

            public boolean isEnforceAgentMatch() {
                return enforceAgentMatch;
            }

            public void setEnforceAgentMatch(boolean enforceAgentMatch) {
                this.enforceAgentMatch = enforceAgentMatch;
            }

            public boolean isEnforceToolScope() {
                return enforceToolScope;
            }

            public void setEnforceToolScope(boolean enforceToolScope) {
                this.enforceToolScope = enforceToolScope;
            }

            public boolean isEnforceSkillScope() {
                return enforceSkillScope;
            }

            public void setEnforceSkillScope(boolean enforceSkillScope) {
                this.enforceSkillScope = enforceSkillScope;
            }
        }

        public static class Mtls {
            private boolean enabled = false;
            private List<String> trustedSubjectContains = new ArrayList<>();
            private List<String> trustedIssuerContains = new ArrayList<>();
            private Map<String, String> subjectRoleMappings = new LinkedHashMap<>();

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public List<String> getTrustedSubjectContains() {
                return trustedSubjectContains;
            }

            public void setTrustedSubjectContains(List<String> trustedSubjectContains) {
                this.trustedSubjectContains = trustedSubjectContains;
            }

            public List<String> getTrustedIssuerContains() {
                return trustedIssuerContains;
            }

            public void setTrustedIssuerContains(List<String> trustedIssuerContains) {
                this.trustedIssuerContains = trustedIssuerContains;
            }

            public Map<String, String> getSubjectRoleMappings() {
                return subjectRoleMappings;
            }

            public void setSubjectRoleMappings(Map<String, String> subjectRoleMappings) {
                this.subjectRoleMappings = subjectRoleMappings;
            }
        }
    }

    public static class Provider {
        private final Model model = new Model();

        public Model getModel() {
            return model;
        }

        public static class Model {
            private String type = "mock";
            private String baseUrl = "https://api.openai.com/v1";
            private String apiKey = "";
            private int connectTimeoutMillis = 3000;
            private int readTimeoutMillis = 15000;

            public String getType() {
                return type;
            }

            public void setType(String type) {
                this.type = type;
            }

            public String getBaseUrl() {
                return baseUrl;
            }

            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            public String getApiKey() {
                return apiKey;
            }

            public void setApiKey(String apiKey) {
                this.apiKey = apiKey;
            }

            public int getConnectTimeoutMillis() {
                return connectTimeoutMillis;
            }

            public void setConnectTimeoutMillis(int connectTimeoutMillis) {
                this.connectTimeoutMillis = connectTimeoutMillis;
            }

            public int getReadTimeoutMillis() {
                return readTimeoutMillis;
            }

            public void setReadTimeoutMillis(int readTimeoutMillis) {
                this.readTimeoutMillis = readTimeoutMillis;
            }
        }
    }

    public static class Gateway {
        private String defaultTenantId = "default-tenant";
        private String defaultAgentId = "default-agent";
        private int maxModelInFlight = 200;
        private int maxToolInFlight = 500;

        public String getDefaultTenantId() {
            return defaultTenantId;
        }

        public void setDefaultTenantId(String defaultTenantId) {
            this.defaultTenantId = defaultTenantId;
        }

        public String getDefaultAgentId() {
            return defaultAgentId;
        }

        public void setDefaultAgentId(String defaultAgentId) {
            this.defaultAgentId = defaultAgentId;
        }

        public int getMaxModelInFlight() {
            return maxModelInFlight;
        }

        public void setMaxModelInFlight(int maxModelInFlight) {
            this.maxModelInFlight = maxModelInFlight;
        }

        public int getMaxToolInFlight() {
            return maxToolInFlight;
        }

        public void setMaxToolInFlight(int maxToolInFlight) {
            this.maxToolInFlight = maxToolInFlight;
        }
    }

    public static class A2A {
        private boolean signatureEnabled = true;
        private String hmacSecret = "change-me-a2a-secret";
        private long replayWindowMillis = 300_000L;
        private long nonceTtlMillis = 300_000L;
        private String transport = "http";
        private List<String> highRiskIntents = new ArrayList<>(
                List.of("execute_tool", "delete_data", "external_post", "cross_tenant_export")
        );
        private final Kafka kafka = new Kafka();

        public boolean isSignatureEnabled() {
            return signatureEnabled;
        }

        public void setSignatureEnabled(boolean signatureEnabled) {
            this.signatureEnabled = signatureEnabled;
        }

        public String getHmacSecret() {
            return hmacSecret;
        }

        public void setHmacSecret(String hmacSecret) {
            this.hmacSecret = hmacSecret;
        }

        public long getReplayWindowMillis() {
            return replayWindowMillis;
        }

        public void setReplayWindowMillis(long replayWindowMillis) {
            this.replayWindowMillis = replayWindowMillis;
        }

        public long getNonceTtlMillis() {
            return nonceTtlMillis;
        }

        public void setNonceTtlMillis(long nonceTtlMillis) {
            this.nonceTtlMillis = nonceTtlMillis;
        }

        public String getTransport() {
            return transport;
        }

        public void setTransport(String transport) {
            this.transport = transport;
        }

        public List<String> getHighRiskIntents() {
            return highRiskIntents;
        }

        public void setHighRiskIntents(List<String> highRiskIntents) {
            this.highRiskIntents = highRiskIntents;
        }

        public Kafka getKafka() {
            return kafka;
        }

        public static class Kafka {
            private boolean enabled = false;
            private boolean listenerEnabled = false;
            private String bootstrapServers = "localhost:9092";
            private String clientId = "agent-security-a2a";
            private String inboundTopic = "agent-security.a2a.inbound";
            private String outboundTopic = "agent-security.a2a.outbound";
            private String groupId = "agent-security-a2a-gateway";
            private String autoOffsetReset = "latest";

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public boolean isListenerEnabled() {
                return listenerEnabled;
            }

            public void setListenerEnabled(boolean listenerEnabled) {
                this.listenerEnabled = listenerEnabled;
            }

            public String getBootstrapServers() {
                return bootstrapServers;
            }

            public void setBootstrapServers(String bootstrapServers) {
                this.bootstrapServers = bootstrapServers;
            }

            public String getClientId() {
                return clientId;
            }

            public void setClientId(String clientId) {
                this.clientId = clientId;
            }

            public String getInboundTopic() {
                return inboundTopic;
            }

            public void setInboundTopic(String inboundTopic) {
                this.inboundTopic = inboundTopic;
            }

            public String getOutboundTopic() {
                return outboundTopic;
            }

            public void setOutboundTopic(String outboundTopic) {
                this.outboundTopic = outboundTopic;
            }

            public String getGroupId() {
                return groupId;
            }

            public void setGroupId(String groupId) {
                this.groupId = groupId;
            }

            public String getAutoOffsetReset() {
                return autoOffsetReset;
            }

            public void setAutoOffsetReset(String autoOffsetReset) {
                this.autoOffsetReset = autoOffsetReset;
            }
        }
    }

    public static class Policy {
        private String highRiskAction = "ask-user";
        private boolean adminBypass = true;
        private final BehaviorBoundary behaviorBoundary = new BehaviorBoundary();

        public String getHighRiskAction() {
            return highRiskAction;
        }

        public void setHighRiskAction(String highRiskAction) {
            this.highRiskAction = highRiskAction;
        }

        public boolean isAdminBypass() {
            return adminBypass;
        }

        public void setAdminBypass(boolean adminBypass) {
            this.adminBypass = adminBypass;
        }

        public BehaviorBoundary getBehaviorBoundary() {
            return behaviorBoundary;
        }

        public static class BehaviorBoundary {
            private boolean enabled = false;
            private List<BehaviorRule> rules = new ArrayList<>();

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public List<BehaviorRule> getRules() {
                return rules;
            }

            public void setRules(List<BehaviorRule> rules) {
                this.rules = rules;
            }
        }

        public static class BehaviorRule {
            private String name = "";
            private boolean enabled = true;
            private String action = "BLOCK";
            private int riskScore = 88;
            private String reason = "agent behavior boundary violation";

            private List<String> phases = new ArrayList<>();
            private List<String> tenantIds = new ArrayList<>();
            private List<String> agentIds = new ArrayList<>();
            private List<String> callerRoles = new ArrayList<>();

            private List<String> denyModels = new ArrayList<>();
            private List<String> denyTools = new ArrayList<>();
            private List<String> denySkills = new ArrayList<>();
            private List<String> denyA2aIntents = new ArrayList<>();
            private List<String> denyKbDocIds = new ArrayList<>();
            private List<String> denyMcpTools = new ArrayList<>();
            private List<String> payloadKeywords = new ArrayList<>();

            public String getName() {
                return name;
            }

            public void setName(String name) {
                this.name = name;
            }

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public String getAction() {
                return action;
            }

            public void setAction(String action) {
                this.action = action;
            }

            public int getRiskScore() {
                return riskScore;
            }

            public void setRiskScore(int riskScore) {
                this.riskScore = riskScore;
            }

            public String getReason() {
                return reason;
            }

            public void setReason(String reason) {
                this.reason = reason;
            }

            public List<String> getPhases() {
                return phases;
            }

            public void setPhases(List<String> phases) {
                this.phases = phases;
            }

            public List<String> getTenantIds() {
                return tenantIds;
            }

            public void setTenantIds(List<String> tenantIds) {
                this.tenantIds = tenantIds;
            }

            public List<String> getAgentIds() {
                return agentIds;
            }

            public void setAgentIds(List<String> agentIds) {
                this.agentIds = agentIds;
            }

            public List<String> getCallerRoles() {
                return callerRoles;
            }

            public void setCallerRoles(List<String> callerRoles) {
                this.callerRoles = callerRoles;
            }

            public List<String> getDenyModels() {
                return denyModels;
            }

            public void setDenyModels(List<String> denyModels) {
                this.denyModels = denyModels;
            }

            public List<String> getDenyTools() {
                return denyTools;
            }

            public void setDenyTools(List<String> denyTools) {
                this.denyTools = denyTools;
            }

            public List<String> getDenySkills() {
                return denySkills;
            }

            public void setDenySkills(List<String> denySkills) {
                this.denySkills = denySkills;
            }

            public List<String> getDenyA2aIntents() {
                return denyA2aIntents;
            }

            public void setDenyA2aIntents(List<String> denyA2aIntents) {
                this.denyA2aIntents = denyA2aIntents;
            }

            public List<String> getDenyKbDocIds() {
                return denyKbDocIds;
            }

            public void setDenyKbDocIds(List<String> denyKbDocIds) {
                this.denyKbDocIds = denyKbDocIds;
            }

            public List<String> getDenyMcpTools() {
                return denyMcpTools;
            }

            public void setDenyMcpTools(List<String> denyMcpTools) {
                this.denyMcpTools = denyMcpTools;
            }

            public List<String> getPayloadKeywords() {
                return payloadKeywords;
            }

            public void setPayloadKeywords(List<String> payloadKeywords) {
                this.payloadKeywords = payloadKeywords;
            }
        }
    }

    public static class Storage {
        private String mode = "memory";
        private final Redis redis = new Redis();
        private final Doris doris = new Doris();
        private final Mysql mysql = new Mysql();

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public Redis getRedis() {
            return redis;
        }

        public Doris getDoris() {
            return doris;
        }

        public Mysql getMysql() {
            return mysql;
        }

        public static class Redis {
            private boolean enabled = false;
            private String host = "127.0.0.1";
            private int port = 6379;
            private String password = "";
            private int database = 0;
            private int timeoutMillis = 1500;
            private int auditTtlDays = 7;
            private int auditRecentCacheSize = 5000;
            private int scanReportTtlDays = 14;
            private int scanReportCacheSize = 500;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public String getHost() {
                return host;
            }

            public void setHost(String host) {
                this.host = host;
            }

            public int getPort() {
                return port;
            }

            public void setPort(int port) {
                this.port = port;
            }

            public String getPassword() {
                return password;
            }

            public void setPassword(String password) {
                this.password = password;
            }

            public int getDatabase() {
                return database;
            }

            public void setDatabase(int database) {
                this.database = database;
            }

            public int getTimeoutMillis() {
                return timeoutMillis;
            }

            public void setTimeoutMillis(int timeoutMillis) {
                this.timeoutMillis = timeoutMillis;
            }

            public int getAuditTtlDays() {
                return auditTtlDays;
            }

            public void setAuditTtlDays(int auditTtlDays) {
                this.auditTtlDays = auditTtlDays;
            }

            public int getAuditRecentCacheSize() {
                return auditRecentCacheSize;
            }

            public void setAuditRecentCacheSize(int auditRecentCacheSize) {
                this.auditRecentCacheSize = auditRecentCacheSize;
            }

            public int getScanReportTtlDays() {
                return scanReportTtlDays;
            }

            public void setScanReportTtlDays(int scanReportTtlDays) {
                this.scanReportTtlDays = scanReportTtlDays;
            }

            public int getScanReportCacheSize() {
                return scanReportCacheSize;
            }

            public void setScanReportCacheSize(int scanReportCacheSize) {
                this.scanReportCacheSize = scanReportCacheSize;
            }
        }

        public static class Doris {
            private boolean enabled = false;
            private String jdbcUrl = "";
            private String username = "root";
            private String password = "";
            private String driverClassName = "com.mysql.cj.jdbc.Driver";
            private boolean autoCreateTables = false;
            private String auditTable = "agent_security_audit_events";
            private String reportTable = "agent_security_scan_reports";

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public String getJdbcUrl() {
                return jdbcUrl;
            }

            public void setJdbcUrl(String jdbcUrl) {
                this.jdbcUrl = jdbcUrl;
            }

            public String getUsername() {
                return username;
            }

            public void setUsername(String username) {
                this.username = username;
            }

            public String getPassword() {
                return password;
            }

            public void setPassword(String password) {
                this.password = password;
            }

            public String getDriverClassName() {
                return driverClassName;
            }

            public void setDriverClassName(String driverClassName) {
                this.driverClassName = driverClassName;
            }

            public boolean isAutoCreateTables() {
                return autoCreateTables;
            }

            public void setAutoCreateTables(boolean autoCreateTables) {
                this.autoCreateTables = autoCreateTables;
            }

            public String getAuditTable() {
                return auditTable;
            }

            public void setAuditTable(String auditTable) {
                this.auditTable = auditTable;
            }

            public String getReportTable() {
                return reportTable;
            }

            public void setReportTable(String reportTable) {
                this.reportTable = reportTable;
            }
        }

        public static class Mysql {
            private boolean enabled = false;
            private String jdbcUrl = "";
            private String username = "root";
            private String password = "";
            private String driverClassName = "com.mysql.cj.jdbc.Driver";
            private boolean autoCreateTables = false;
            private String platformConnectionTable = "agent_security_platform_connections";
            private String agentRegistrationTable = "agent_security_agent_registrations";
            private String mcpTaskTable = "agent_security_mcp_scan_tasks";
            private String mcpTaskRunTable = "agent_security_mcp_scan_task_runs";

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public String getJdbcUrl() {
                return jdbcUrl;
            }

            public void setJdbcUrl(String jdbcUrl) {
                this.jdbcUrl = jdbcUrl;
            }

            public String getUsername() {
                return username;
            }

            public void setUsername(String username) {
                this.username = username;
            }

            public String getPassword() {
                return password;
            }

            public void setPassword(String password) {
                this.password = password;
            }

            public String getDriverClassName() {
                return driverClassName;
            }

            public void setDriverClassName(String driverClassName) {
                this.driverClassName = driverClassName;
            }

            public boolean isAutoCreateTables() {
                return autoCreateTables;
            }

            public void setAutoCreateTables(boolean autoCreateTables) {
                this.autoCreateTables = autoCreateTables;
            }

            public String getPlatformConnectionTable() {
                return platformConnectionTable;
            }

            public void setPlatformConnectionTable(String platformConnectionTable) {
                this.platformConnectionTable = platformConnectionTable;
            }

            public String getAgentRegistrationTable() {
                return agentRegistrationTable;
            }

            public void setAgentRegistrationTable(String agentRegistrationTable) {
                this.agentRegistrationTable = agentRegistrationTable;
            }

            public String getMcpTaskTable() {
                return mcpTaskTable;
            }

            public void setMcpTaskTable(String mcpTaskTable) {
                this.mcpTaskTable = mcpTaskTable;
            }

            public String getMcpTaskRunTable() {
                return mcpTaskRunTable;
            }

            public void setMcpTaskRunTable(String mcpTaskRunTable) {
                this.mcpTaskRunTable = mcpTaskRunTable;
            }
        }
    }

    public static class Control {
        private boolean enabled = true;
        private int taskRunHistoryLimit = 100;
        private int tenantRunHistoryLimit = 500;
        private int overviewAuditLimit = 2000;
        private final Scheduler scheduler = new Scheduler();
        private final DifySync difySync = new DifySync();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getTaskRunHistoryLimit() {
            return taskRunHistoryLimit;
        }

        public void setTaskRunHistoryLimit(int taskRunHistoryLimit) {
            this.taskRunHistoryLimit = taskRunHistoryLimit;
        }

        public int getTenantRunHistoryLimit() {
            return tenantRunHistoryLimit;
        }

        public void setTenantRunHistoryLimit(int tenantRunHistoryLimit) {
            this.tenantRunHistoryLimit = tenantRunHistoryLimit;
        }

        public int getOverviewAuditLimit() {
            return overviewAuditLimit;
        }

        public void setOverviewAuditLimit(int overviewAuditLimit) {
            this.overviewAuditLimit = overviewAuditLimit;
        }

        public Scheduler getScheduler() {
            return scheduler;
        }

        public DifySync getDifySync() {
            return difySync;
        }

        public static class Scheduler {
            private boolean enabled = true;
            private long fixedDelayMillis = 30_000L;
            private long initialDelayMillis = 10_000L;
            private int batchSize = 20;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public long getFixedDelayMillis() {
                return fixedDelayMillis;
            }

            public void setFixedDelayMillis(long fixedDelayMillis) {
                this.fixedDelayMillis = fixedDelayMillis;
            }

            public long getInitialDelayMillis() {
                return initialDelayMillis;
            }

            public void setInitialDelayMillis(long initialDelayMillis) {
                this.initialDelayMillis = initialDelayMillis;
            }

            public int getBatchSize() {
                return batchSize;
            }

            public void setBatchSize(int batchSize) {
                this.batchSize = batchSize;
            }
        }

        public static class DifySync {
            private boolean enabled = true;
            private int connectTimeoutMillis = 3000;
            private int readTimeoutMillis = 10000;
            private int maxAppsPerSync = 100;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public int getConnectTimeoutMillis() {
                return connectTimeoutMillis;
            }

            public void setConnectTimeoutMillis(int connectTimeoutMillis) {
                this.connectTimeoutMillis = connectTimeoutMillis;
            }

            public int getReadTimeoutMillis() {
                return readTimeoutMillis;
            }

            public void setReadTimeoutMillis(int readTimeoutMillis) {
                this.readTimeoutMillis = readTimeoutMillis;
            }

            public int getMaxAppsPerSync() {
                return maxAppsPerSync;
            }

            public void setMaxAppsPerSync(int maxAppsPerSync) {
                this.maxAppsPerSync = maxAppsPerSync;
            }
        }
    }

    public static class OfflineScan {
        private boolean enabled = false;
        private long fixedDelayMillis = 300_000L;
        private long initialDelayMillis = 30_000L;
        private int recentAuditLimit = 3_000;
        private int reportTopN = 20;
        private String tenantId = "default-tenant";
        private final Graph graph = new Graph();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getFixedDelayMillis() {
            return fixedDelayMillis;
        }

        public void setFixedDelayMillis(long fixedDelayMillis) {
            this.fixedDelayMillis = fixedDelayMillis;
        }

        public long getInitialDelayMillis() {
            return initialDelayMillis;
        }

        public void setInitialDelayMillis(long initialDelayMillis) {
            this.initialDelayMillis = initialDelayMillis;
        }

        public int getRecentAuditLimit() {
            return recentAuditLimit;
        }

        public void setRecentAuditLimit(int recentAuditLimit) {
            this.recentAuditLimit = recentAuditLimit;
        }

        public int getReportTopN() {
            return reportTopN;
        }

        public void setReportTopN(int reportTopN) {
            this.reportTopN = reportTopN;
        }

        public String getTenantId() {
            return tenantId;
        }

        public void setTenantId(String tenantId) {
            this.tenantId = tenantId;
        }

        public Graph getGraph() {
            return graph;
        }

        public static class Graph {
            private boolean enabled = true;
            private int maxNodes = 1_000;
            private int maxEdges = 5_000;
            private boolean detectCycles = true;
            private final Neo4j neo4j = new Neo4j();

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public int getMaxNodes() {
                return maxNodes;
            }

            public void setMaxNodes(int maxNodes) {
                this.maxNodes = maxNodes;
            }

            public int getMaxEdges() {
                return maxEdges;
            }

            public void setMaxEdges(int maxEdges) {
                this.maxEdges = maxEdges;
            }

            public boolean isDetectCycles() {
                return detectCycles;
            }

            public void setDetectCycles(boolean detectCycles) {
                this.detectCycles = detectCycles;
            }

            public Neo4j getNeo4j() {
                return neo4j;
            }

            public static class Neo4j {
                private boolean enabled = false;
                private String uri = "bolt://localhost:7687";
                private String username = "neo4j";
                private String password = "neo4j";
                private String database = "neo4j";

                public boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(boolean enabled) {
                    this.enabled = enabled;
                }

                public String getUri() {
                    return uri;
                }

                public void setUri(String uri) {
                    this.uri = uri;
                }

                public String getUsername() {
                    return username;
                }

                public void setUsername(String username) {
                    this.username = username;
                }

                public String getPassword() {
                    return password;
                }

                public void setPassword(String password) {
                    this.password = password;
                }

                public String getDatabase() {
                    return database;
                }

                public void setDatabase(String database) {
                    this.database = database;
                }
            }
        }
    }

    public static class Hardening {
        private boolean warnOnDefaultSecrets = true;
        private boolean failFastOnDefaultSecrets = false;

        public boolean isWarnOnDefaultSecrets() {
            return warnOnDefaultSecrets;
        }

        public void setWarnOnDefaultSecrets(boolean warnOnDefaultSecrets) {
            this.warnOnDefaultSecrets = warnOnDefaultSecrets;
        }

        public boolean isFailFastOnDefaultSecrets() {
            return failFastOnDefaultSecrets;
        }

        public void setFailFastOnDefaultSecrets(boolean failFastOnDefaultSecrets) {
            this.failFastOnDefaultSecrets = failFastOnDefaultSecrets;
        }
    }
}
