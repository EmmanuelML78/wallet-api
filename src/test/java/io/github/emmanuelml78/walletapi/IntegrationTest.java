package io.github.emmanuelml78.walletapi;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

/** Base class for tests that boot the whole application against PostgreSQL. */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "wallet.security.jwt.secret=integration-test-secret-0123456789abcdef")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {
}
