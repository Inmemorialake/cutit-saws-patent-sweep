package co.edu.univalle.patentsweep;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.CrudRepository;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/**
 * Reglas de arquitectura del DAS V4.0 (DA-02 multicapa, DA-10 historial append-only) verificadas sobre el
 * bytecode de producción.
 */
@DisplayName("Arquitectura del DAS")
class ArquitecturaTest {

    private static final String RAIZ = "co.edu.univalle.patentsweep";
    private static final String MODELO = RAIZ + ".model..";

    private static JavaClasses clases;

    @BeforeAll
    static void importarClases() {
        clases = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(RAIZ);
    }

    @Test
    @DisplayName("Los controladores no dependen de los repositorios")
    void controladoresNoDependenDeRepositorios() {
        noClasses().that().resideInAPackage(RAIZ + ".controller..")
                .should().dependOnClassesThat().resideInAPackage(RAIZ + ".repository..")
                .because("el controlador solo valida y mapea; el acceso a datos pasa por los servicios (DA-02)")
                .check(clases);
    }

    @Test
    @DisplayName("Solo el paquete integration usa RestClient (config solo construye los beans)")
    void soloIntegracionUsaRestClient() {
        // Excepción acordada: config/RestClientConfig fabrica los beans RestClient con sus tiempos y URL base;
        // las llamadas HTTP salientes solo ocurren en la capa de integración.
        noClasses().that().resideOutsideOfPackages(RAIZ + ".integration..", RAIZ + ".config..")
                .should().dependOnClassesThat().areAssignableTo(RestClient.class)
                .because("las llamadas HTTP salientes pasan por los clientes de la capa de integración (DA-05, DA-06)")
                .check(clases);
    }

    @Test
    @DisplayName("Los controladores no exponen entidades del modelo en sus firmas públicas")
    void controladoresExponenSoloDto() {
        methods().that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                .and().arePublic()
                .should(noUsarTiposDelModeloEnLaFirma())
                .because("la API expone records DTO, nunca las entidades JPA")
                .check(clases);
    }

    @Test
    @DisplayName("Los repositorios del historial no exponen operaciones de borrado")
    void repositoriosDeHistorialNoBorran() {
        DescribedPredicate<JavaClass> repositoriosDeHistorial = DescribedPredicate.describe(
                "repositorios del historial",
                clase -> clase.getSimpleName().equals("RevisionFormulaRepository")
                        || clase.getSimpleName().equals("ConfiguracionRepository"));

        noClasses().that(repositoriosDeHistorial)
                .should().beAssignableTo(CrudRepository.class)
                .because("el historial de revisiones y de configuraciones es solo de inserción (DA-10)")
                .check(clases);
        methods().that().areDeclaredInClassesThat(repositoriosDeHistorial)
                .should().haveNameNotStartingWith("delete")
                .because("el historial de revisiones y de configuraciones es solo de inserción (DA-10)")
                .check(clases);
    }

    @Test
    @DisplayName("Las capas siguen el sentido controller → service → (integration | repository)")
    void capasEnUnSoloSentido() {
        // Excepciones acordadas (deuda técnica documentada en docs/pruebas/plan-e-informe-de-pruebas.md):
        // - controller.dto es una capa compartida de contratos: ConfiguracionService y FrecuenciaBarridoService
        //   (HU-06, HU-10 y HU-11) reciben y devuelven esos records.
        // - scheduler.BarridoRecovery usa BarridoRepository para cerrar los barridos huérfanos al arrancar.
        layeredArchitecture().consideringOnlyDependenciesInLayers()
                .layer("Controller").definedBy(RAIZ + ".controller", RAIZ + ".controller.mapper..")
                .layer("Contratos").definedBy(RAIZ + ".controller.dto..")
                .layer("Scheduler").definedBy(RAIZ + ".scheduler..")
                .layer("Service").definedBy(RAIZ + ".service..")
                .layer("Integration").definedBy(RAIZ + ".integration..")
                .layer("Repository").definedBy(RAIZ + ".repository..")
                .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
                .whereLayer("Scheduler").mayNotBeAccessedByAnyLayer()
                .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller", "Scheduler")
                .whereLayer("Integration").mayOnlyBeAccessedByLayers("Service")
                .whereLayer("Contratos").mayOnlyBeAccessedByLayers("Controller", "Service")
                .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service", "Scheduler")
                .check(clases);
    }

    private static ArchCondition<JavaMethod> noUsarTiposDelModeloEnLaFirma() {
        return new ArchCondition<>("no usar entidades de " + MODELO + " en el retorno ni en los parámetros") {
            @Override
            public void check(JavaMethod metodo, ConditionEvents eventos) {
                Set<JavaClass> tipos = new HashSet<>(metodo.getReturnType().getAllInvolvedRawTypes());
                for (JavaParameter parametro : metodo.getParameters()) {
                    tipos.addAll(parametro.getType().getAllInvolvedRawTypes());
                }
                tipos.stream()
                        .filter(tipo -> tipo.getPackageName().startsWith(RAIZ + ".model")
                                && !tipo.getPackageName().startsWith(RAIZ + ".model.enums"))
                        .forEach(tipo -> eventos.add(SimpleConditionEvent.violated(metodo,
                                metodo.getFullName() + " expone " + tipo.getName())));
            }
        };
    }
}
