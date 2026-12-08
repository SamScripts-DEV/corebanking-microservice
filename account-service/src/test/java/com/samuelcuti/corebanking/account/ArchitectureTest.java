package com.samuelcuti.corebanking.account;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.onionArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

@AnalyzeClasses(
    packagesOf = ArchitectureTest.class,
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  private static final String DOMAIN = "..account.domain..";
  private static final String APPLICATION = "..account.application..";
  private static final String APPLICATION_SERVICES = "..account.application.service..";
  private static final String APPLICATION_OUTBOUND_PORTS = "..account.application.port.out..";
  private static final String WEB_ADAPTER = "..account.infrastructure.adapter.in.web..";
  private static final String PERSISTENCE_ADAPTER =
      "..account.infrastructure.adapter.out.persistence..";
  private static final String MESSAGING_ADAPTER = "..account.infrastructure.adapter.in.messaging..";
  private static final String SPRING = "org.springframework..";
  private static final String[] SPRING_ALLOWED_IN_APPLICATION = {
    "org.springframework.data.domain..",
    "org.springframework.stereotype..",
    "org.springframework.transaction.annotation..",
    "org.springframework.context.annotation.."
  };
  private static final DescribedPredicate<JavaMethod> RETURN_A_DOMAIN_TYPE =
      describe(
          "return a domain type, even as a generic argument",
          method ->
              method.getReturnType().getAllInvolvedRawTypes().stream()
                  .anyMatch(resideInAPackage(DOMAIN)));

  @ArchTest
  static final ArchRule portsAndAdaptersAreRespected =
      onionArchitecture()
          .domainModels(DOMAIN)
          .applicationServices(APPLICATION)
          .adapter("web", WEB_ADAPTER)
          .adapter("persistence", PERSISTENCE_ADAPTER)
          .adapter("messaging", MESSAGING_ADAPTER)
          .withOptionalLayers(true)
          .because("D08: hexagonal architecture, adapters only talk to the core");

  @ArchTest
  static final ArchRule webAdapterUsesOnlyInboundPorts =
      noClasses()
          .that()
          .resideInAPackage(WEB_ADAPTER)
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(APPLICATION_OUTBOUND_PORTS, APPLICATION_SERVICES)
          .because("controllers depend on one use case interface each");

  @ArchTest
  static final ArchRule controllersNeverReturnDomainTypes =
      noMethods()
          .that()
          .areDeclaredInClassesThat()
          .areAnnotatedWith(RestController.class)
          .should(ArchCondition.from(RETURN_A_DOMAIN_TYPE))
          .because("only DTO records leave through the API");

  @ArchTest
  static final ArchRule messagingAdapterUsesOnlyInboundPorts =
      noClasses()
          .that()
          .resideInAPackage(MESSAGING_ADAPTER)
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(APPLICATION_OUTBOUND_PORTS, APPLICATION_SERVICES)
          .because("the listener must enter through the use case and its transaction boundary");

  @ArchTest
  static final ArchRule domainIsIndependentOfSpring =
      noClasses()
          .that()
          .resideInAPackage(DOMAIN)
          .should()
          .dependOnClassesThat()
          .resideInAPackage(SPRING)
          .because("the domain only uses Jakarta Persistence, Jakarta Validation and the JDK");

  @ArchTest
  static final ArchRule applicationUsesOnlyAllowedSpringPackages =
      noClasses()
          .that()
          .resideInAPackage(APPLICATION)
          .should()
          .dependOnClassesThat(
              resideInAPackage(SPRING).and(not(resideInAnyPackage(SPRING_ALLOWED_IN_APPLICATION))))
          .because("D62 and D66 only allow pagination types and transaction or bean annotations");

  @ArchTest
  static final ArchRule onlyApplicationServicesAreTransactionalClasses =
      noClasses()
          .that()
          .resideOutsideOfPackage(APPLICATION_SERVICES)
          .should()
          .beAnnotatedWith(Transactional.class)
          .because("application services own the transaction boundaries");

  @ArchTest
  static final ArchRule onlyApplicationServicesHaveTransactionalMethods =
      noMethods()
          .that()
          .areDeclaredInClassesThat()
          .resideOutsideOfPackage(APPLICATION_SERVICES)
          .should()
          .beAnnotatedWith(Transactional.class)
          .because("application services own the transaction boundaries");
}
