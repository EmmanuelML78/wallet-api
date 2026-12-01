package io.github.emmanuelml78.walletapi;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Keeps the hexagonal rules honest: if someone imports Spring or JPA into the
 * domain, or makes the application layer depend on an adapter, the build fails.
 */
@AnalyzeClasses(packages = "io.github.emmanuelml78.walletapi", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String[] FRAMEWORKS = {
            "org.springframework..", "jakarta..", "org.hibernate..", "tools.jackson..", "com.fasterxml.."
    };

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("the domain must be plain Java");

    @ArchTest
    static final ArchRule applicationIsFrameworkFree = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("use cases must not know which framework runs them");

    @ArchTest
    static final ArchRule domainDoesNotDependOnOuterLayers = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..");

    @ArchTest
    static final ArchRule applicationDoesNotDependOnAdapters = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule walletDoesNotDependOnIdentity = noClasses()
            .that().resideInAPackage("..walletapi.wallet..")
            .should().dependOnClassesThat().resideInAPackage("..walletapi.identity..")
            .because("features only share code through the shared package");

    @ArchTest
    static final ArchRule identityDoesNotDependOnWallet = noClasses()
            .that().resideInAPackage("..walletapi.identity..")
            .should().dependOnClassesThat().resideInAPackage("..walletapi.wallet..");
}
