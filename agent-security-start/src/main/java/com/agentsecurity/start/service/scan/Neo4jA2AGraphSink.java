package com.agentsecurity.start.service.scan;

import com.agentsecurity.common.graph.A2AGraphEdge;
import com.agentsecurity.common.graph.A2AGraphNode;
import com.agentsecurity.common.graph.A2AGraphSnapshot;
import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.neo4j.driver.SessionConfig;

import static org.neo4j.driver.Values.parameters;

public class Neo4jA2AGraphSink implements A2AGraphSink, AutoCloseable {

    private final Driver driver;
    private final String database;

    public Neo4jA2AGraphSink(String uri, String username, String password, String database) {
        this.driver = GraphDatabase.driver(uri, AuthTokens.basic(username, password));
        this.database = database == null || database.isBlank() ? "neo4j" : database;
    }

    @Override
    public String name() {
        return "neo4j";
    }

    @Override
    public void persist(A2AGraphSnapshot snapshot) {
        SessionConfig sessionConfig = SessionConfig.forDatabase(database);
        try (var session = driver.session(sessionConfig)) {
            for (A2AGraphNode node : snapshot.nodes()) {
                session.run(
                        "MERGE (a:Agent {agentId: $agentId}) "
                                + "SET a.inDegree = $inDegree, a.outDegree = $outDegree, a.updatedAt = datetime($updatedAt)",
                        parameters(
                                "agentId", node.agentId(),
                                "inDegree", node.inDegree(),
                                "outDegree", node.outDegree(),
                                "updatedAt", snapshot.createdAt().toString()
                        )
                );
            }

            for (A2AGraphEdge edge : snapshot.edges()) {
                session.run(
                        "MERGE (src:Agent {agentId: $fromAgentId}) "
                                + "MERGE (dst:Agent {agentId: $toAgentId}) "
                                + "MERGE (src)-[r:A2A_CALL {intent: $intent, toAgentId: $toAgentId}]->(dst) "
                                + "SET r.count = $count, r.maxRiskScore = $maxRiskScore, r.updatedAt = datetime($updatedAt)",
                        parameters(
                                "fromAgentId", edge.fromAgentId(),
                                "toAgentId", edge.toAgentId(),
                                "intent", edge.intent(),
                                "count", edge.count(),
                                "maxRiskScore", edge.maxRiskScore(),
                                "updatedAt", snapshot.createdAt().toString()
                        )
                );
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to persist a2a graph into neo4j", exception);
        }
    }

    @Override
    public void close() {
        driver.close();
    }
}
