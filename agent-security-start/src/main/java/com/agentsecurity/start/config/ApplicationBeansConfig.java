package com.agentsecurity.start.config;

import com.agentsecurity.audit.service.AuditQueryService;
import com.agentsecurity.audit.service.AuditReplayService;
import com.agentsecurity.audit.service.NoopTraceReplayExecutor;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.model.client.EchoModelProviderClient;
import com.agentsecurity.model.client.ModelProviderClient;
import com.agentsecurity.model.client.OpenAiCompatibleModelProviderClient;
import com.agentsecurity.model.service.SecureModelGatewayService;
import com.agentsecurity.policy.chain.DefaultPolicyEngine;
import com.agentsecurity.policy.chain.PolicyRuleRegistry;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.policy.rule.A2AIntentConfirmRule;
import com.agentsecurity.policy.rule.AgentBehaviorBoundaryRule;
import com.agentsecurity.policy.rule.HighRiskSkillConfirmRule;
import com.agentsecurity.policy.rule.HighRiskToolConfirmRule;
import com.agentsecurity.policy.rule.PromptInjectionBlockRule;
import com.agentsecurity.policy.rule.SensitiveDataMaskRule;
import com.agentsecurity.start.plugin.PlatformPluginRegistry;
import com.agentsecurity.start.plugin.builtin.BaselineHardeningRemediationPlugin;
import com.agentsecurity.start.plugin.builtin.DifyPlatformAdapterPlugin;
import com.agentsecurity.start.plugin.builtin.DynamicRuntimeScannerPlugin;
import com.agentsecurity.start.plugin.builtin.OpenAiCompatibleAdapterPlugin;
import com.agentsecurity.start.plugin.builtin.StaticAssetScannerPlugin;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.A2AGatewayService;
import com.agentsecurity.start.service.A2AMessagePublisher;
import com.agentsecurity.start.service.A2ASignatureService;
import com.agentsecurity.start.service.KafkaA2AMessagePublisher;
import com.agentsecurity.start.service.KnowledgeBaseSecurityService;
import com.agentsecurity.start.service.McpSecurityScannerService;
import com.agentsecurity.start.service.NoopA2AMessagePublisher;
import com.agentsecurity.start.service.OpenAiChatAdapterService;
import com.agentsecurity.start.service.PolicyRuleManagementService;
import com.agentsecurity.start.service.SkillExecutionService;
import com.agentsecurity.start.service.SkillRegistryService;
import com.agentsecurity.start.service.ToolDefinitionManagementService;
import com.agentsecurity.start.service.control.ControlCenterService;
import com.agentsecurity.start.service.control.DifyServiceCatalogSyncService;
import com.agentsecurity.start.service.control.DifyWorkspaceCatalogSyncService;
import com.agentsecurity.start.service.control.ControlTaskSchedulerService;
import com.agentsecurity.start.service.scan.A2AGraphSink;
import com.agentsecurity.start.service.scan.Neo4jA2AGraphSink;
import com.agentsecurity.start.service.scan.NoopA2AGraphSink;
import com.agentsecurity.start.service.scan.OfflineScanSchedulerService;
import com.agentsecurity.start.service.scan.OfflineScanService;
import com.agentsecurity.start.service.platform.UniversalPlatformScanService;
import com.agentsecurity.start.storage.ReplicatedAuditEventStore;
import com.agentsecurity.start.storage.ReplicatedScanReportStore;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.AgentRegistrationStore;
import com.agentsecurity.storage.api.IdempotencyStore;
import com.agentsecurity.storage.api.KnowledgeChunkStore;
import com.agentsecurity.storage.api.McpScanTaskRunStore;
import com.agentsecurity.storage.api.McpScanTaskStore;
import com.agentsecurity.storage.api.PlatformConnectionStore;
import com.agentsecurity.storage.api.ScanReportStore;
import com.agentsecurity.storage.api.SkillDefinitionStore;
import com.agentsecurity.storage.api.ToolDefinitionStore;
import com.agentsecurity.storage.doris.DorisAuditEventStore;
import com.agentsecurity.storage.doris.DorisConnectionConfig;
import com.agentsecurity.storage.doris.DorisJdbcClient;
import com.agentsecurity.storage.doris.DorisScanReportStore;
import com.agentsecurity.storage.memory.InMemoryAuditEventStore;
import com.agentsecurity.storage.memory.InMemoryAgentRegistrationStore;
import com.agentsecurity.storage.memory.InMemoryIdempotencyStore;
import com.agentsecurity.storage.memory.InMemoryKnowledgeChunkStore;
import com.agentsecurity.storage.memory.InMemoryMcpScanTaskRunStore;
import com.agentsecurity.storage.memory.InMemoryMcpScanTaskStore;
import com.agentsecurity.storage.memory.InMemoryPlatformConnectionStore;
import com.agentsecurity.storage.memory.InMemoryScanReportStore;
import com.agentsecurity.storage.memory.InMemorySkillDefinitionStore;
import com.agentsecurity.storage.memory.InMemoryToolDefinitionStore;
import com.agentsecurity.storage.redis.RedisAgentRegistrationStore;
import com.agentsecurity.storage.redis.RedisAuditEventStore;
import com.agentsecurity.storage.redis.RedisConnectionConfig;
import com.agentsecurity.storage.redis.RedisIdempotencyStore;
import com.agentsecurity.storage.redis.RedisKnowledgeChunkStore;
import com.agentsecurity.storage.redis.RedisMcpScanTaskRunStore;
import com.agentsecurity.storage.redis.RedisMcpScanTaskStore;
import com.agentsecurity.storage.redis.RedisPlatformConnectionStore;
import com.agentsecurity.storage.redis.RedisRespClient;
import com.agentsecurity.storage.redis.RedisScanReportStore;
import com.agentsecurity.storage.redis.RedisSkillDefinitionStore;
import com.agentsecurity.storage.redis.RedisToolDefinitionStore;
import com.agentsecurity.storage.mysql.MySqlAgentRegistrationStore;
import com.agentsecurity.storage.mysql.MySqlConnectionConfig;
import com.agentsecurity.storage.mysql.MySqlJdbcClient;
import com.agentsecurity.storage.mysql.MySqlMcpScanTaskRunStore;
import com.agentsecurity.storage.mysql.MySqlMcpScanTaskStore;
import com.agentsecurity.storage.mysql.MySqlPlatformConnectionStore;
import com.agentsecurity.tool.client.MockToolProviderClient;
import com.agentsecurity.tool.client.ToolProviderClient;
import com.agentsecurity.tool.registry.ToolRegistryService;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
@EnableConfigurationProperties(GatewayRuntimeProperties.class)
public class ApplicationBeansConfig {

    @Bean(destroyMethod = "close")
    public ExecutorService gatewayExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    @Bean
    public RedisRespClient redisRespClient(GatewayRuntimeProperties properties) {
        GatewayRuntimeProperties.Storage.Redis redis = properties.getStorage().getRedis();
        return new RedisRespClient(new RedisConnectionConfig(
                redis.getHost(),
                redis.getPort(),
                redis.getPassword(),
                redis.getDatabase(),
                redis.getTimeoutMillis()
        ));
    }

    @Bean
    public DorisConnectionConfig dorisConnectionConfig(GatewayRuntimeProperties properties) {
        GatewayRuntimeProperties.Storage.Doris doris = properties.getStorage().getDoris();
        return new DorisConnectionConfig(
                doris.getJdbcUrl(),
                doris.getUsername(),
                doris.getPassword(),
                doris.getDriverClassName(),
                doris.isAutoCreateTables(),
                doris.getAuditTable(),
                doris.getReportTable()
        );
    }

    @Bean
    public DorisJdbcClient dorisJdbcClient(DorisConnectionConfig dorisConnectionConfig) {
        return new DorisJdbcClient(dorisConnectionConfig);
    }

    @Bean
    public MySqlConnectionConfig mySqlConnectionConfig(GatewayRuntimeProperties properties) {
        GatewayRuntimeProperties.Storage.Mysql mysql = properties.getStorage().getMysql();
        return new MySqlConnectionConfig(
                mysql.isEnabled(),
                mysql.getJdbcUrl(),
                mysql.getUsername(),
                mysql.getPassword(),
                mysql.getDriverClassName(),
                mysql.isAutoCreateTables(),
                mysql.getPlatformConnectionTable(),
                mysql.getAgentRegistrationTable(),
                mysql.getMcpTaskTable(),
                mysql.getMcpTaskRunTable()
        );
    }

    @Bean
    public MySqlJdbcClient mySqlJdbcClient(MySqlConnectionConfig mySqlConnectionConfig) {
        return new MySqlJdbcClient(mySqlConnectionConfig);
    }

    @Bean
    public AuditEventStore auditEventStore(GatewayRuntimeProperties properties,
                                           ObjectMapper objectMapper,
                                           RedisRespClient redisRespClient,
                                           DorisConnectionConfig dorisConnectionConfig,
                                           DorisJdbcClient dorisJdbcClient) {
        String mode = storageMode(properties);
        if ("hybrid".equals(mode)) {
            AuditEventStore primary = buildDorisAuditStore(properties, objectMapper, dorisConnectionConfig, dorisJdbcClient);
            AuditEventStore secondary = buildRedisAuditStore(properties, objectMapper, redisRespClient);
            return new ReplicatedAuditEventStore(primary, secondary);
        }
        if ("redis".equals(mode)) {
            return buildRedisAuditStore(properties, objectMapper, redisRespClient);
        }
        if ("doris".equals(mode)) {
            return buildDorisAuditStore(properties, objectMapper, dorisConnectionConfig, dorisJdbcClient);
        }
        return new InMemoryAuditEventStore();
    }

    @Bean
    public ScanReportStore scanReportStore(GatewayRuntimeProperties properties,
                                           ObjectMapper objectMapper,
                                           RedisRespClient redisRespClient,
                                           DorisConnectionConfig dorisConnectionConfig,
                                           DorisJdbcClient dorisJdbcClient) {
        String mode = storageMode(properties);
        if ("hybrid".equals(mode)) {
            ScanReportStore primary = buildDorisScanReportStore(dorisConnectionConfig, dorisJdbcClient, objectMapper);
            ScanReportStore secondary = buildRedisScanReportStore(properties, redisRespClient, objectMapper);
            return new ReplicatedScanReportStore(primary, secondary);
        }
        if ("redis".equals(mode)) {
            return buildRedisScanReportStore(properties, redisRespClient, objectMapper);
        }
        if ("doris".equals(mode)) {
            return buildDorisScanReportStore(dorisConnectionConfig, dorisJdbcClient, objectMapper);
        }
        return new InMemoryScanReportStore();
    }

    @Bean
    public IdempotencyStore idempotencyStore(GatewayRuntimeProperties properties,
                                             RedisRespClient redisRespClient) {
        String mode = storageMode(properties);
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisIdempotencyStore(redisRespClient);
        }
        return new InMemoryIdempotencyStore();
    }

    @Bean
    public ToolDefinitionStore toolDefinitionStore(GatewayRuntimeProperties properties,
                                                   RedisRespClient redisRespClient,
                                                   ObjectMapper objectMapper) {
        String mode = storageMode(properties);
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisToolDefinitionStore(redisRespClient, objectMapper);
        }
        return new InMemoryToolDefinitionStore();
    }

    @Bean
    public SkillDefinitionStore skillDefinitionStore(GatewayRuntimeProperties properties,
                                                     RedisRespClient redisRespClient,
                                                     ObjectMapper objectMapper) {
        String mode = storageMode(properties);
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisSkillDefinitionStore(redisRespClient, objectMapper);
        }
        return new InMemorySkillDefinitionStore();
    }

    @Bean
    public KnowledgeChunkStore knowledgeChunkStore(GatewayRuntimeProperties properties,
                                                   RedisRespClient redisRespClient,
                                                   ObjectMapper objectMapper) {
        String mode = storageMode(properties);
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisKnowledgeChunkStore(redisRespClient, objectMapper);
        }
        return new InMemoryKnowledgeChunkStore();
    }

    @Bean
    public PlatformConnectionStore platformConnectionStore(GatewayRuntimeProperties properties,
                                                           RedisRespClient redisRespClient,
                                                           ObjectMapper objectMapper,
                                                           MySqlConnectionConfig mySqlConnectionConfig,
                                                           MySqlJdbcClient mySqlJdbcClient) {
        String mode = storageMode(properties);
        if ("mysql".equals(mode)) {
            return buildMySqlPlatformConnectionStore(mySqlConnectionConfig, mySqlJdbcClient, objectMapper);
        }
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisPlatformConnectionStore(redisRespClient, objectMapper);
        }
        return new InMemoryPlatformConnectionStore();
    }

    @Bean
    public AgentRegistrationStore agentRegistrationStore(GatewayRuntimeProperties properties,
                                                         RedisRespClient redisRespClient,
                                                         ObjectMapper objectMapper,
                                                         MySqlConnectionConfig mySqlConnectionConfig,
                                                         MySqlJdbcClient mySqlJdbcClient) {
        String mode = storageMode(properties);
        if ("mysql".equals(mode)) {
            return buildMySqlAgentRegistrationStore(mySqlConnectionConfig, mySqlJdbcClient, objectMapper);
        }
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisAgentRegistrationStore(redisRespClient, objectMapper);
        }
        return new InMemoryAgentRegistrationStore();
    }

    @Bean
    public McpScanTaskStore mcpScanTaskStore(GatewayRuntimeProperties properties,
                                             RedisRespClient redisRespClient,
                                             ObjectMapper objectMapper,
                                             MySqlConnectionConfig mySqlConnectionConfig,
                                             MySqlJdbcClient mySqlJdbcClient) {
        String mode = storageMode(properties);
        if ("mysql".equals(mode)) {
            return buildMySqlMcpScanTaskStore(mySqlConnectionConfig, mySqlJdbcClient, objectMapper);
        }
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisMcpScanTaskStore(redisRespClient, objectMapper);
        }
        return new InMemoryMcpScanTaskStore();
    }

    @Bean
    public McpScanTaskRunStore mcpScanTaskRunStore(GatewayRuntimeProperties properties,
                                                   RedisRespClient redisRespClient,
                                                   ObjectMapper objectMapper,
                                                   MySqlConnectionConfig mySqlConnectionConfig,
                                                   MySqlJdbcClient mySqlJdbcClient) {
        String mode = storageMode(properties);
        if ("mysql".equals(mode)) {
            return buildMySqlMcpScanTaskRunStore(mySqlConnectionConfig, mySqlJdbcClient, objectMapper);
        }
        if ("redis".equals(mode) || "hybrid".equals(mode)) {
            return new RedisMcpScanTaskRunStore(redisRespClient, objectMapper);
        }
        return new InMemoryMcpScanTaskRunStore();
    }

    @Bean
    public ToolRegistryService toolRegistryService(ToolDefinitionStore store) {
        ToolRegistryService service = new ToolRegistryService(store);
        service.register(new ToolDefinition(
                "weather.lookup",
                "query weather information",
                RiskLevel.LOW,
                Set.of("user", "service", "admin"),
                Set.of("city"),
                1200,
                4096
        ));
        service.register(new ToolDefinition(
                "db.query",
                "execute readonly sql",
                RiskLevel.HIGH,
                Set.of("service", "admin"),
                Set.of("sql"),
                2500,
                8192
        ));
        return service;
    }

    @Bean
    public SkillRegistryService skillRegistryService(SkillDefinitionStore store) {
        SkillRegistryService service = new SkillRegistryService(store);
        service.upsert(new SkillDefinition(
                "weather.briefing",
                "weather-briefing",
                "lookup city weather data",
                RiskLevel.LOW,
                Set.of(),
                List.of("weather.lookup"),
                Set.of("city"),
                Map.of("domain", "weather"),
                false,
                2500
        ));
        service.upsert(new SkillDefinition(
                "db.readonly.report",
                "db-readonly-report",
                "execute readonly sql queries",
                RiskLevel.HIGH,
                Set.of(),
                List.of("db.query"),
                Set.of("sql"),
                Map.of("dbScope", "readonly"),
                true,
                4000
        ));
        return service;
    }

    @Bean
    public ApiKeyAuthService apiKeyAuthService(GatewayRuntimeProperties properties,
                                               ObjectMapper objectMapper) {
        return new ApiKeyAuthService(properties, objectMapper);
    }

    @Bean
    public TraceContextFactory traceContextFactory(GatewayRuntimeProperties properties) {
        return new TraceContextFactory(properties);
    }

    @Bean
    public GatewayConcurrencyLimiter gatewayConcurrencyLimiter(GatewayRuntimeProperties properties) {
        return new GatewayConcurrencyLimiter(properties);
    }

    @Bean
    public PolicyRuleRegistry policyRuleRegistry(GatewayRuntimeProperties properties) {
        boolean blockOnHighRisk = "block".equalsIgnoreCase(properties.getPolicy().getHighRiskAction());
        boolean adminBypass = properties.getPolicy().isAdminBypass();

        PolicyRuleRegistry registry = new PolicyRuleRegistry();
        registry.register(buildBehaviorBoundaryRule(properties));
        registry.register(new PromptInjectionBlockRule());
        registry.register(new SensitiveDataMaskRule());
        registry.register(new HighRiskToolConfirmRule(blockOnHighRisk, adminBypass));
        registry.register(new HighRiskSkillConfirmRule(blockOnHighRisk, adminBypass));
        registry.register(new A2AIntentConfirmRule(blockOnHighRisk, adminBypass));
        return registry;
    }

    private AgentBehaviorBoundaryRule buildBehaviorBoundaryRule(GatewayRuntimeProperties properties) {
        GatewayRuntimeProperties.Policy.BehaviorBoundary behaviorBoundary = properties.getPolicy().getBehaviorBoundary();
        List<AgentBehaviorBoundaryRule.BehaviorRuleConfig> configs = new ArrayList<>();
        for (GatewayRuntimeProperties.Policy.BehaviorRule rule : behaviorBoundary.getRules()) {
            if (rule == null) {
                continue;
            }
            configs.add(new AgentBehaviorBoundaryRule.BehaviorRuleConfig(
                    rule.getName(),
                    rule.isEnabled(),
                    toPolicyPhases(rule.getPhases()),
                    normalizeLowerSet(rule.getTenantIds()),
                    normalizeLowerSet(rule.getAgentIds()),
                    normalizeLowerSet(rule.getCallerRoles()),
                    normalizeLowerSet(rule.getDenyModels()),
                    normalizeLowerSet(rule.getDenyTools()),
                    normalizeLowerSet(rule.getDenySkills()),
                    normalizeLowerSet(rule.getDenyA2aIntents()),
                    normalizeLowerSet(rule.getDenyKbDocIds()),
                    normalizeLowerSet(rule.getDenyMcpTools()),
                    normalizeLowerSet(rule.getPayloadKeywords()),
                    toBoundaryAction(rule.getAction()),
                    rule.getRiskScore(),
                    rule.getReason()
            ));
        }
        return new AgentBehaviorBoundaryRule(behaviorBoundary.isEnabled(), configs);
    }

    private Set<PolicyPhase> toPolicyPhases(List<String> phaseNames) {
        if (phaseNames == null || phaseNames.isEmpty()) {
            return EnumSet.noneOf(PolicyPhase.class);
        }
        Set<PolicyPhase> phases = EnumSet.noneOf(PolicyPhase.class);
        for (String phaseName : phaseNames) {
            if (phaseName == null || phaseName.isBlank()) {
                continue;
            }
            try {
                phases.add(PolicyPhase.valueOf(phaseName.trim().toUpperCase(Locale.ROOT)));
            } catch (Exception ignored) {
                // Ignore invalid phase names to keep startup resilient.
            }
        }
        return phases;
    }

    private Set<String> normalizeLowerSet(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private DecisionAction toBoundaryAction(String action) {
        if (action == null || action.isBlank()) {
            return DecisionAction.BLOCK;
        }
        String normalized = action.trim().toUpperCase(Locale.ROOT);
        return "ASK_USER".equals(normalized) || "ASK-USER".equals(normalized)
                ? DecisionAction.ASK_USER
                : DecisionAction.BLOCK;
    }

    @Bean
    public PolicyEngine policyEngine(PolicyRuleRegistry registry) {
        return new DefaultPolicyEngine(registry);
    }

    @Bean
    public PolicyRuleManagementService policyRuleManagementService(PolicyRuleRegistry policyRuleRegistry) {
        return new PolicyRuleManagementService(policyRuleRegistry);
    }

    @Bean
    public ModelProviderClient modelProviderClient(GatewayRuntimeProperties properties, ObjectMapper objectMapper) {
        String type = properties.getProvider().getModel().getType();
        if (type == null || type.isBlank()) {
            return new EchoModelProviderClient();
        }
        String normalized = type.toLowerCase(Locale.ROOT);
        if ("openai-compatible".equals(normalized) || "openai".equals(normalized)) {
            return new OpenAiCompatibleModelProviderClient(
                    properties.getProvider().getModel().getBaseUrl(),
                    properties.getProvider().getModel().getApiKey(),
                    Duration.ofMillis(properties.getProvider().getModel().getConnectTimeoutMillis()),
                    Duration.ofMillis(properties.getProvider().getModel().getReadTimeoutMillis()),
                    objectMapper
            );
        }
        return new EchoModelProviderClient();
    }

    @Bean
    public ToolProviderClient toolProviderClient() {
        return new MockToolProviderClient();
    }

    @Bean
    public ToolDefinitionManagementService toolDefinitionManagementService(ToolRegistryService toolRegistryService) {
        return new ToolDefinitionManagementService(toolRegistryService);
    }

    @Bean
    public SecureModelGatewayService secureModelGatewayService(PolicyEngine policyEngine,
                                                               AuditEventStore auditEventStore,
                                                               ModelProviderClient modelProviderClient,
                                                               ExecutorService gatewayExecutor) {
        return new SecureModelGatewayService(
                policyEngine,
                auditEventStore,
                modelProviderClient,
                gatewayExecutor,
                Duration.ofSeconds(6)
        );
    }

    @Bean
    public OpenAiChatAdapterService openAiChatAdapterService(SecureModelGatewayService secureModelGatewayService,
                                                             ObjectMapper objectMapper) {
        return new OpenAiChatAdapterService(secureModelGatewayService, objectMapper);
    }

    @Bean
    public SecureToolGatewayService secureToolGatewayService(PolicyEngine policyEngine,
                                                             AuditEventStore auditEventStore,
                                                             IdempotencyStore idempotencyStore,
                                                             ToolRegistryService toolRegistryService,
                                                             ToolProviderClient toolProviderClient,
                                                             ExecutorService gatewayExecutor) {
        return new SecureToolGatewayService(
                policyEngine,
                auditEventStore,
                idempotencyStore,
                toolRegistryService,
                toolProviderClient,
                gatewayExecutor
        );
    }

    @Bean
    public SkillExecutionService skillExecutionService(SkillRegistryService skillRegistryService,
                                                       SecureToolGatewayService secureToolGatewayService,
                                                       PolicyEngine policyEngine,
                                                       AuditEventStore auditEventStore,
                                                       IdempotencyStore idempotencyStore) {
        return new SkillExecutionService(
                skillRegistryService,
                secureToolGatewayService,
                policyEngine,
                auditEventStore,
                idempotencyStore
        );
    }

    @Bean
    public A2ASignatureService a2aSignatureService(GatewayRuntimeProperties properties,
                                                   ObjectMapper objectMapper) {
        return new A2ASignatureService(
                properties.getA2a().getHmacSecret(),
                properties.getA2a().isSignatureEnabled(),
                objectMapper
        );
    }

    @Bean
    public ProducerFactory<String, String> kafkaProducerFactory(GatewayRuntimeProperties properties) {
        Map<String, Object> configs = new HashMap<>();
        configs.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, properties.getA2a().getKafka().getBootstrapServers());
        configs.put(ProducerConfig.CLIENT_ID_CONFIG, properties.getA2a().getKafka().getClientId());
        configs.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        configs.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        configs.put(ProducerConfig.ACKS_CONFIG, "all");
        return new DefaultKafkaProducerFactory<>(configs);
    }

    @Bean
    public KafkaTemplate<String, String> kafkaTemplate(ProducerFactory<String, String> kafkaProducerFactory) {
        return new KafkaTemplate<>(kafkaProducerFactory);
    }

    @Bean
    public ConsumerFactory<String, String> kafkaConsumerFactory(GatewayRuntimeProperties properties) {
        Map<String, Object> configs = new HashMap<>();
        configs.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, properties.getA2a().getKafka().getBootstrapServers());
        configs.put(ConsumerConfig.GROUP_ID_CONFIG, properties.getA2a().getKafka().getGroupId());
        configs.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, properties.getA2a().getKafka().getAutoOffsetReset());
        configs.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        configs.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        return new DefaultKafkaConsumerFactory<>(configs);
    }

    @Bean(name = "kafkaListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> kafkaConsumerFactory) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(kafkaConsumerFactory);
        return factory;
    }

    @Bean
    public A2AMessagePublisher a2aMessagePublisher(GatewayRuntimeProperties properties,
                                                   KafkaTemplate<String, String> kafkaTemplate,
                                                   ObjectMapper objectMapper) {
        String transport = properties.getA2a().getTransport() == null
                ? "http"
                : properties.getA2a().getTransport().trim().toLowerCase(Locale.ROOT);
        if (!properties.getA2a().getKafka().isEnabled() || "http".equals(transport)) {
            return new NoopA2AMessagePublisher();
        }
        return new KafkaA2AMessagePublisher(kafkaTemplate, objectMapper, properties.getA2a().getKafka().getOutboundTopic());
    }

    @Bean
    public A2AGatewayService a2aGatewayService(PolicyEngine policyEngine,
                                               AuditEventStore auditEventStore,
                                               IdempotencyStore idempotencyStore,
                                               A2ASignatureService signatureService,
                                               A2AMessagePublisher a2aMessagePublisher,
                                               GatewayRuntimeProperties properties) {
        String transport = properties.getA2a().getTransport() == null
                ? "http"
                : properties.getA2a().getTransport().trim().toLowerCase(Locale.ROOT);
        boolean publishRequired = "kafka".equals(transport);

        return new A2AGatewayService(
                policyEngine,
                auditEventStore,
                idempotencyStore,
                signatureService,
                a2aMessagePublisher,
                properties.getA2a().getReplayWindowMillis(),
                properties.getA2a().getNonceTtlMillis(),
                publishRequired,
                properties.getA2a().getHighRiskIntents()
        );
    }

    @Bean
    public KnowledgeBaseSecurityService knowledgeBaseSecurityService(PolicyEngine policyEngine,
                                                                     AuditEventStore auditEventStore,
                                                                     KnowledgeChunkStore knowledgeChunkStore) {
        return new KnowledgeBaseSecurityService(policyEngine, auditEventStore, knowledgeChunkStore);
    }

    @Bean
    public McpSecurityScannerService mcpSecurityScannerService(PolicyEngine policyEngine,
                                                               AuditEventStore auditEventStore) {
        return new McpSecurityScannerService(policyEngine, auditEventStore);
    }

    @Bean
    public UniversalPlatformScanService universalPlatformScanService(PolicyEngine policyEngine,
                                                                     McpSecurityScannerService mcpSecurityScannerService,
                                                                     ScanReportStore scanReportStore) {
        return new UniversalPlatformScanService(policyEngine, mcpSecurityScannerService, scanReportStore);
    }

    @Bean
    public ControlCenterService controlCenterService(GatewayRuntimeProperties properties,
                                                     PlatformConnectionStore platformConnectionStore,
                                                     AgentRegistrationStore agentRegistrationStore,
                                                     AuditEventStore auditEventStore,
                                                     McpScanTaskStore mcpScanTaskStore,
                                                     McpScanTaskRunStore mcpScanTaskRunStore,
                                                     ScanReportStore scanReportStore,
                                                     McpSecurityScannerService mcpSecurityScannerService,
                                                     UniversalPlatformScanService universalPlatformScanService,
                                                     PlatformPluginRegistry platformPluginRegistry,
                                                     DifyServiceCatalogSyncService difyServiceCatalogSyncService,
                                                     DifyWorkspaceCatalogSyncService difyWorkspaceCatalogSyncService) {
        return new ControlCenterService(
                properties,
                platformConnectionStore,
                agentRegistrationStore,
                auditEventStore,
                mcpScanTaskStore,
                mcpScanTaskRunStore,
                scanReportStore,
                mcpSecurityScannerService,
                universalPlatformScanService,
                platformPluginRegistry,
                difyServiceCatalogSyncService,
                difyWorkspaceCatalogSyncService
        );
    }

    @Bean
    public DifyServiceCatalogSyncService difyServiceCatalogSyncService(GatewayRuntimeProperties properties,
                                                                       ObjectMapper objectMapper) {
        return new DifyServiceCatalogSyncService(properties, objectMapper);
    }

    @Bean
    public DifyWorkspaceCatalogSyncService difyWorkspaceCatalogSyncService(GatewayRuntimeProperties properties,
                                                                           ObjectMapper objectMapper) {
        return new DifyWorkspaceCatalogSyncService(properties, objectMapper);
    }

    @Bean
    public ControlTaskSchedulerService controlTaskSchedulerService(GatewayRuntimeProperties properties,
                                                                   ControlCenterService controlCenterService) {
        return new ControlTaskSchedulerService(properties, controlCenterService);
    }

    @Bean
    public PlatformPluginRegistry platformPluginRegistry(UniversalPlatformScanService universalPlatformScanService,
                                                         ObjectMapper objectMapper) {
        PlatformPluginRegistry registry = new PlatformPluginRegistry();
        registry.register(new DifyPlatformAdapterPlugin());
        registry.register(new OpenAiCompatibleAdapterPlugin());
        registry.register(new StaticAssetScannerPlugin(universalPlatformScanService, objectMapper));
        registry.register(new DynamicRuntimeScannerPlugin(universalPlatformScanService, objectMapper));
        registry.register(new BaselineHardeningRemediationPlugin());
        return registry;
    }

    @Bean
    public A2AGraphSink a2aGraphSink(GatewayRuntimeProperties properties) {
        GatewayRuntimeProperties.OfflineScan.Graph.Neo4j neo4j = properties.getOfflineScan().getGraph().getNeo4j();
        if (!neo4j.isEnabled()) {
            return new NoopA2AGraphSink();
        }
        return new Neo4jA2AGraphSink(
                neo4j.getUri(),
                neo4j.getUsername(),
                neo4j.getPassword(),
                neo4j.getDatabase()
        );
    }

    @Bean
    public OfflineScanService offlineScanService(GatewayRuntimeProperties properties,
                                                 ToolDefinitionStore toolDefinitionStore,
                                                 SkillDefinitionStore skillDefinitionStore,
                                                 KnowledgeChunkStore knowledgeChunkStore,
                                                 AuditEventStore auditEventStore,
                                                 ScanReportStore scanReportStore,
                                                 A2AGraphSink a2aGraphSink) {
        return new OfflineScanService(
                properties,
                toolDefinitionStore,
                skillDefinitionStore,
                knowledgeChunkStore,
                auditEventStore,
                scanReportStore,
                a2aGraphSink
        );
    }

    @Bean
    public OfflineScanSchedulerService offlineScanSchedulerService(GatewayRuntimeProperties properties,
                                                                   OfflineScanService offlineScanService) {
        return new OfflineScanSchedulerService(properties, offlineScanService);
    }

    @Bean
    public AuditQueryService auditQueryService(AuditEventStore auditEventStore) {
        return new AuditQueryService(auditEventStore);
    }

    @Bean
    public AuditReplayService auditReplayService(AuditEventStore auditEventStore) {
        return new AuditReplayService(auditEventStore, new NoopTraceReplayExecutor());
    }

    private String storageMode(GatewayRuntimeProperties properties) {
        String mode = properties.getStorage().getMode();
        if (mode == null || mode.isBlank()) {
            return "memory";
        }
        return mode.trim().toLowerCase(Locale.ROOT);
    }

    private PlatformConnectionStore buildMySqlPlatformConnectionStore(MySqlConnectionConfig mySqlConnectionConfig,
                                                                      MySqlJdbcClient mySqlJdbcClient,
                                                                      ObjectMapper objectMapper) {
        if (!mySqlConnectionConfig.enabled() || mySqlConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryPlatformConnectionStore();
        }
        return new MySqlPlatformConnectionStore(mySqlJdbcClient, mySqlConnectionConfig, objectMapper);
    }

    private AgentRegistrationStore buildMySqlAgentRegistrationStore(MySqlConnectionConfig mySqlConnectionConfig,
                                                                    MySqlJdbcClient mySqlJdbcClient,
                                                                    ObjectMapper objectMapper) {
        if (!mySqlConnectionConfig.enabled() || mySqlConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryAgentRegistrationStore();
        }
        return new MySqlAgentRegistrationStore(mySqlJdbcClient, mySqlConnectionConfig, objectMapper);
    }

    private McpScanTaskStore buildMySqlMcpScanTaskStore(MySqlConnectionConfig mySqlConnectionConfig,
                                                        MySqlJdbcClient mySqlJdbcClient,
                                                        ObjectMapper objectMapper) {
        if (!mySqlConnectionConfig.enabled() || mySqlConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryMcpScanTaskStore();
        }
        return new MySqlMcpScanTaskStore(mySqlJdbcClient, mySqlConnectionConfig, objectMapper);
    }

    private McpScanTaskRunStore buildMySqlMcpScanTaskRunStore(MySqlConnectionConfig mySqlConnectionConfig,
                                                              MySqlJdbcClient mySqlJdbcClient,
                                                              ObjectMapper objectMapper) {
        if (!mySqlConnectionConfig.enabled() || mySqlConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryMcpScanTaskRunStore();
        }
        return new MySqlMcpScanTaskRunStore(mySqlJdbcClient, mySqlConnectionConfig, objectMapper);
    }

    private AuditEventStore buildRedisAuditStore(GatewayRuntimeProperties properties,
                                                 ObjectMapper objectMapper,
                                                 RedisRespClient redisRespClient) {
        GatewayRuntimeProperties.Storage.Redis redis = properties.getStorage().getRedis();
        return new RedisAuditEventStore(
                redisRespClient,
                objectMapper,
                redis.getAuditRecentCacheSize(),
                Duration.ofDays(Math.max(1, redis.getAuditTtlDays()))
        );
    }

    private AuditEventStore buildDorisAuditStore(GatewayRuntimeProperties properties,
                                                 ObjectMapper objectMapper,
                                                 DorisConnectionConfig dorisConnectionConfig,
                                                 DorisJdbcClient dorisJdbcClient) {
        if (dorisConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryAuditEventStore();
        }
        return new DorisAuditEventStore(dorisJdbcClient, dorisConnectionConfig, objectMapper);
    }

    private ScanReportStore buildRedisScanReportStore(GatewayRuntimeProperties properties,
                                                      RedisRespClient redisRespClient,
                                                      ObjectMapper objectMapper) {
        GatewayRuntimeProperties.Storage.Redis redis = properties.getStorage().getRedis();
        return new RedisScanReportStore(
                redisRespClient,
                objectMapper,
                Duration.ofDays(Math.max(1, redis.getScanReportTtlDays())),
                redis.getScanReportCacheSize()
        );
    }

    private ScanReportStore buildDorisScanReportStore(DorisConnectionConfig dorisConnectionConfig,
                                                      DorisJdbcClient dorisJdbcClient,
                                                      ObjectMapper objectMapper) {
        if (dorisConnectionConfig.jdbcUrl().isBlank()) {
            return new InMemoryScanReportStore();
        }
        return new DorisScanReportStore(dorisJdbcClient, dorisConnectionConfig, objectMapper);
    }
}
