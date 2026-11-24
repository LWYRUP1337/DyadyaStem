package com.dyadyastem;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Правила слоёв, которые проверяются при каждом {@code ./mvnw test}. Если кто-то обратится к репозиторию
 * Spring Data в обход DAO, сборка упадёт с сообщением, какой класс нарушил правило.
 */
@AnalyzeClasses(packages = "com.dyadyastem", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /** К базе данных ходят только через DAO: репозитории Spring Data видит одна JPA-реализация. */
    @ArchTest
    static final ArchRule repositoriesOnlyFromJpaDao = noClasses()
            .that().resideOutsideOfPackages("com.dyadyastem.dao.jpa..", "com.dyadyastem.repository..")
            .should().dependOnClassesThat().resideInAPackage("com.dyadyastem.repository..")
            .because("доступ к данным идёт через интерфейсы com.dyadyastem.dao (паттерн DAO)");

    /** Интерфейсы DAO не знают о своей реализации, иначе её не заменить. */
    @ArchTest
    static final ArchRule daoInterfacesDoNotDependOnJpa = noClasses()
            .that().resideInAPackage("com.dyadyastem.dao")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.dyadyastem.dao.jpa..", "com.dyadyastem.repository..", "jakarta.persistence..", "org.hibernate..")
            .because("интерфейсы DAO описывают операции, а не технологию хранения");

    /** Сервисы и контроллеры получают DAO как интерфейсы, а не конкретные JPA-классы. */
    @ArchTest
    static final ArchRule jpaDaoIsHiddenBehindInterfaces = classes()
            .that().resideInAPackage("com.dyadyastem.dao.jpa..")
            .should().onlyBeAccessed().byClassesThat().resideInAPackage("com.dyadyastem.dao.jpa..")
            .because("остальной код зависит только от интерфейсов DAO");
}
