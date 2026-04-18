package com.example.trading.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

class ArchitectureRulesTest {

    private final JavaClasses productionClasses = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.example.trading");

    @Test
    void domainPackagesDoNotDependOnFrameworks() {
        noClasses()
                .that()
                .resideInAPackage("..domain..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "org.hibernate..",
                        "org.springframework.kafka..",
                        "org.springframework.data.redis..")
                .allowEmptyShould(true)
                .check(productionClasses);
    }

    @Test
    void controllersLiveInApiPackages() {
        classes()
                .that()
                .areAnnotatedWith(RestController.class)
                .or()
                .areAnnotatedWith(Controller.class)
                .should()
                .resideInAPackage("..api..")
                .check(productionClasses);
    }

    @Test
    void applicationLayerDoesNotDependOnApiLayer() {
        noClasses()
                .that()
                .resideInAPackage("..application..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..api..")
                .allowEmptyShould(true)
                .check(productionClasses);
    }

    @Test
    void moduleApiDoesNotDependOnModuleInfrastructure() {
        noClasses()
                .that()
                .resideInAPackage("com.example.trading..api..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("com.example.trading..infrastructure..")
                .check(productionClasses);
    }
}
