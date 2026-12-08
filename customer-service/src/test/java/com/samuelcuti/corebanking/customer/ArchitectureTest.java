package com.samuelcuti.corebanking.customer;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.onionArchitecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

@AnalyzeClasses(
    packagesOf = ArchitectureTest.class,
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  private static final String DOMAIN = "..customer.domain..";
  private static final String APPLICATION = "..customer.application..";
  private static final String APPLICATION_SERVICES = "..customer.application.service..";
  private static final String OUTBOUND_PORTS = "..customer.application.port.out..";
  private static final String WEB_ADAPTER = "..customer.infrastructure.adapter.in.web..";
  private static final String PERSISTENCE_ADAPTER =
      "..customer.infrastructure.adapter.out.persistence..";
  private static final String SECURITY_ADAPTER = "..customer.infrastructure.adapter.out.security..";
  private static final String SPRING = "org.springframework..";
  private static final String[] SPRING_ALLOWED_IN_APPLICATION = {
    "org.springframework.data.domain..",
    "org.springframework.stereotype..",
    "org.springframework.transaction.annotation..",
    "org.springframework.context.annotation.."
  };

  @ArchTest
  static final ArchRule portsAndAdaptersAreRespected =
      onionArchitecture()
          .domainModels(DOMAIN)
          .applicationServices(APPLICATION)
          .adapter("web", WEB_ADAPTER)
          .adapter("persistence", PERSISTENCE_ADAPTER)
          .adapter("security", SECURITY_ADAPTER)
          .withOptionalLayers(true)
          .because("D08: hexagonal architecture, adapters only talk to the core");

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
  static final ArchRule webAdapterUsesOnlyInboundPorts =
      noClasses()
          .that()
          .resideInAPackage(WEB_ADAPTER)
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(APPLICATION_SERVICES, OUTBOUND_PORTS)
          .because("controllers depend on one use case interface each");

  @ArchTest
  static final ArchRule controllersNeverReturnDomainTypes =
      noMethods()
          .that()
          .areDeclaredInClassesThat()
          .areAnnotatedWith(RestController.class)
          .should()
          .haveRawReturnType(resideInAPackage(DOMAIN))
          .because("only DTO records leave through the API");
}
