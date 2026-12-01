package io.github.emmanuelml78.walletapi;

import org.springframework.boot.SpringApplication;

/**
 * Runs the API against a throwaway Testcontainers PostgreSQL, with no local setup:
 * {@code ./mvnw spring-boot:test-run -Dspring-boot.run.profiles=local}.
 */
public class TestWalletApiApplication {

    public static void main(String[] args) {
        SpringApplication.from(WalletApiApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
