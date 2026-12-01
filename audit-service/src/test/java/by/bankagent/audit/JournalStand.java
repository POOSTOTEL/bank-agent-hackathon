package by.bankagent.audit;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import by.bankagent.contracts.audit.AuditServiceApi;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * The service with its real surroundings: PostgreSQL initialized by the script of the stand (roles,
 * schemas, rights of grafana_reader) and Kafka with the audit topics. The containers are started once
 * for all test classes. The journal cannot be cleaned between tests, so every test writes events of
 * its own client, chat or trace.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(JournalStand.FixedClock.class)
public abstract class JournalStand {

    /** Fixed time of the service under test. Accepted events lie between 2026-11-14 and the end of January 2027. */
    public static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    public static final String GRAFANA_READER_PASSWORD = "grafana-reader-test";

    private static final String AUDIT_PASSWORD = "audit-test";
    private static final String UNUSED_ROLE_PASSWORD = "unused-test";
    private static final Path INIT_SCRIPT = Path.of("..", "infra", "postgres", "init", "01-roles-and-schemas.sql");
    private static final int TOPIC_PARTITIONS = 6;

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("bankagent")
            .withUsername("postgres")
            .withPassword("postgres-test")
            .withEnv("FACADE_DB_PASSWORD", UNUSED_ROLE_PASSWORD)
            .withEnv("AGENT_DB_PASSWORD", UNUSED_ROLE_PASSWORD)
            .withEnv("PAYMENT_DB_PASSWORD", UNUSED_ROLE_PASSWORD)
            .withEnv("RETRIEVAL_DB_PASSWORD", UNUSED_ROLE_PASSWORD)
            .withEnv("AUDIT_DB_PASSWORD", AUDIT_PASSWORD)
            .withEnv("GRAFANA_READER_DB_PASSWORD", GRAFANA_READER_PASSWORD)
            .withCopyFileToContainer(MountableFile.forHostPath(INIT_SCRIPT),
                    "/docker-entrypoint-initdb.d/01-roles-and-schemas.sql");

    protected static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.3.2");

    static {
        POSTGRES.start();
        KAFKA.start();
        createAuditTopics();
    }

    @DynamicPropertySource
    static void connectToContainers(DynamicPropertyRegistry registry) {
        registry.add("POSTGRES_HOST", POSTGRES::getHost);
        registry.add("POSTGRES_PORT", () -> POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT));
        registry.add("DB_PASSWORD", () -> AUDIT_PASSWORD);
        registry.add("KAFKA_BOOTSTRAP_SERVERS", KAFKA::getBootstrapServers);
    }

    private static void createAuditTopics() {
        Map<String, Object> config = Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        try (Admin admin = Admin.create(config)) {
            admin.createTopics(List.of(
                    new NewTopic(AuditServiceApi.TOPIC, TOPIC_PARTITIONS, (short) 1),
                    new NewTopic(AuditServiceApi.DEAD_LETTER_TOPIC, TOPIC_PARTITIONS, (short) 1)))
                    .all().get(1, TimeUnit.MINUTES);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while creating the audit topics", interrupted);
        } catch (Exception failure) {
            throw new IllegalStateException("Audit topics were not created", failure);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
