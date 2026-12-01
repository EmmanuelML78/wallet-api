package io.github.emmanuelml78.walletapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase;
import io.github.emmanuelml78.walletapi.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositCommand;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.DepositMoneyUseCase.DepositResult;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase;
import io.github.emmanuelml78.walletapi.wallet.application.port.in.OpenWalletUseCase.OpenWalletCommand;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.Target;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End to end: a deposit commits an outbox row, the scheduled relay publishes it
 * to an EventBridge bus, and a rule routes it to an SQS queue, all on LocalStack.
 *
 * <p>LocalStack is pinned to 4.14.0, the last image that runs without an account
 * token; newer images require one.
 */
class EventBridgeRelayIT extends IntegrationTest {

    private static final String BUS = "wallet-events";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer(DockerImageName.parse("localstack/localstack:4.14.0"))
                    .withServices("events", "sqs");

    private static String queueUrl;

    static {
        LOCALSTACK.start();
    }

    @DynamicPropertySource
    static void eventBridge(DynamicPropertyRegistry registry) {
        // The SDK's default credentials chain reads these system properties first.
        System.setProperty("aws.accessKeyId", LOCALSTACK.getAccessKey());
        System.setProperty("aws.secretAccessKey", LOCALSTACK.getSecretKey());
        registry.add("wallet.outbox.relay.enabled", () -> "true");
        registry.add("wallet.outbox.relay.interval", () -> "200ms");
        registry.add("wallet.outbox.eventbridge.bus-name", () -> BUS);
        registry.add("wallet.outbox.eventbridge.region", LOCALSTACK::getRegion);
        registry.add("wallet.outbox.eventbridge.endpoint", () -> LOCALSTACK.getEndpoint().toString());
    }

    @BeforeAll
    static void routeTheBusToAQueue() {
        var credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey()));
        Region region = Region.of(LOCALSTACK.getRegion());
        try (EventBridgeClient events = EventBridgeClient.builder().endpointOverride(LOCALSTACK.getEndpoint())
                .region(region).credentialsProvider(credentials).build();
             SqsClient sqs = SqsClient.builder().endpointOverride(LOCALSTACK.getEndpoint())
                     .region(region).credentialsProvider(credentials).build()) {
            events.createEventBus(b -> b.name(BUS));
            queueUrl = sqs.createQueue(b -> b.queueName("wallet-activity")).queueUrl();
            String queueArn = sqs.getQueueAttributes(b -> b.queueUrl(queueUrl)
                    .attributeNames(QueueAttributeName.QUEUE_ARN)).attributes().get(QueueAttributeName.QUEUE_ARN);
            events.putRule(b -> b.name("wallet-to-activity").eventBusName(BUS)
                    .eventPattern("{\"source\":[\"wallet-api\"]}"));
            events.putTargets(b -> b.rule("wallet-to-activity").eventBusName(BUS)
                    .targets(Target.builder().id("activity-queue").arn(queueArn).build()));
        }
    }

    @Autowired RegisterUserUseCase registerUser;
    @Autowired OpenWalletUseCase openWallet;
    @Autowired DepositMoneyUseCase depositMoney;
    @Autowired JdbcTemplate jdbc;

    @Test
    void aDepositReachesTheQueueThroughEventBridge() {
        UUID owner = registerUser.register(
                new RegisterUserCommand("user-" + UUID.randomUUID() + "@example.com", "s3cretpass")).id();
        openWallet.open(new OpenWalletCommand(owner, "COP"));

        DepositResult result = depositMoney.deposit(new DepositCommand(owner, new BigDecimal("42000"), "dep-1"));
        String depositId = result.deposit().id().toString();

        JsonNode event = await().atMost(Duration.ofSeconds(20)).until(
                () -> receivedEventFor(depositId), found -> found != null);

        assertThat(event.get("source").asString()).isEqualTo("wallet-api");
        assertThat(event.get("detail-type").asString()).isEqualTo("MoneyDeposited");
        JsonNode detail = event.get("detail");
        assertThat(detail.get("amount").asString()).isEqualTo("42000.00");
        assertThat(detail.get("currency").asString()).isEqualTo("COP");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE payload ->> 'depositId' = ? AND published_at IS NOT NULL",
                Long.class, depositId)).isEqualTo(1);
    }

    private static JsonNode receivedEventFor(String depositId) {
        try (SqsClient sqs = SqsClient.builder().endpointOverride(LOCALSTACK.getEndpoint())
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
                .build()) {
            List<Message> messages = sqs.receiveMessage(b -> b.queueUrl(queueUrl)
                    .maxNumberOfMessages(10).waitTimeSeconds(1)).messages();
            return messages.stream()
                    .map(message -> JSON.readTree(message.body()))
                    .filter(event -> depositId.equals(event.path("detail").path("depositId").asString()))
                    .findFirst()
                    .orElse(null);
        }
    }
}
