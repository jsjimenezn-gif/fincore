package pe.fincore.notification_service;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Un guardián automático de la arquitectura hexagonal: si alguien rompe una regla, la prueba falla.
 * El dominio es el corazón del negocio y no debe saber nada de Spring, de la base de datos ni del resto.
 */
class ArquitecturaTest {

    private static final JavaClasses CLASES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("pe.fincore.notification_service");

    @Test
    void elDominioNoDependeDeNadaDeAfuera() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..",
                        "org.springframework..", "jakarta..", "com.fasterxml..", "tools.jackson..")
                .because("el dominio debe poder entenderse y probarse sin ningún marco de trabajo")
                .check(CLASES);
    }

    @Test
    void laAplicacionNoDependeDeLaInfraestructuraNiDeSpring() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "org.springframework..", "jakarta..")
                .because("los casos de uso hablan con el exterior solo a través de puertos (interfaces)")
                .check(CLASES);
    }

    @Test
    void losRepositoriosDelDominioSonInterfaces() {
        classes().that().resideInAPackage("..domain.ports..").and().haveSimpleNameEndingWith("Repository")
                .should().beInterfaces()
                .because("el dominio define QUÉ necesita; la infraestructura decide CÓMO se hace")
                .check(CLASES);
    }
}
