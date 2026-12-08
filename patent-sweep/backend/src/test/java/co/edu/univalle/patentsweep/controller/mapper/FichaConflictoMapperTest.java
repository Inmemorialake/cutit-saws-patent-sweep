package co.edu.univalle.patentsweep.controller.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.patentsweep.controller.dto.FichaConflictoDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoVigenciaPatente;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FichaConflictoMapperTest {

    private static final LocalDateTime DETECCION = LocalDateTime.of(2026, 10, 15, 10, 30);
    private static final LocalDateTime DESCARTE = LocalDateTime.of(2026, 10, 16, 9, 0);

    private final ConflictoMapper mapper = new ConflictoMapper();

    @Test
    @DisplayName("Un conflicto DETECTADO trae la patente completa y los datos del descarte en null")
    void deberiaMapearConflictoDetectado() {
        FichaConflictoDTO ficha = mapper.aFicha(conflicto(EstadoConflicto.DETECTADO, "1. Primera\n2. Segunda"));

        assertThat(ficha.conflictoId()).isEqualTo("100001");
        assertThat(ficha.formulaId()).isEqualTo("form-001");
        assertThat(ficha.versionFormula()).isEqualTo("2");
        assertThat(ficha.patenteId()).isEqualTo("PAT-998822");
        assertThat(ficha.tituloPatente()).hasSize(60);
        assertThat(ficha.tipoProducto()).isEqualTo("Aleación metálica");
        assertThat(ficha.estadoPatente()).isEqualTo(EstadoVigenciaPatente.CONCEDIDA);
        assertThat(ficha.estadoConflicto()).isEqualTo(EstadoConflicto.DETECTADO);
        assertThat(ficha.fechaDeteccion()).isEqualTo(DETECCION);
        assertThat(ficha.fechaSolicitud()).isEqualTo(LocalDate.of(2018, 3, 10));
        assertThat(ficha.fechaConcesion()).isEqualTo(LocalDate.of(2020, 6, 22));
        assertThat(ficha.fechaVencimiento()).isEqualTo(LocalDate.of(2038, 3, 10));
        assertThat(ficha.jurisdiccion()).isEqualTo("US");
        assertThat(ficha.resumen()).isEqualTo("Aleación a base de hierro");
        assertThat(ficha.reivindicaciones()).containsExactly("1. Primera", "2. Segunda");
        assertThat(ficha.motivoDescarte()).isNull();
        assertThat(ficha.usuarioDescarte()).isNull();
        assertThat(ficha.fechaDescarte()).isNull();
        assertThat(ficha.formulaEvaluada()).isNull();
        assertThat(ficha.mensaje()).isEqualTo("Detalle de la patente obtenido correctamente");
    }

    @Test
    @DisplayName("La ficha mapea la foto de fórmula histórica guardada en la revisión")
    void deberiaMapearLaFormulaEvaluada() {
        Conflicto conflicto = conflicto(EstadoConflicto.DETECTADO, null);
        conflicto.setRevision(RevisionFormula.builder().parametros(Map.of(
                "formula", Map.of(
                        "nombre", "Aleación de prueba",
                        "aplicacionTecnica", "Corte industrial",
                        "estado", "APROBADA",
                        "componentes", List.of(Map.of(
                                "skuMaterial", "mat-001",
                                "nombreMaterial", "Hierro",
                                "porcentaje", BigDecimal.valueOf(60),
                                "cantidad", BigDecimal.valueOf(2),
                                "unidadMedida", "kg")))))
                .build());

        FichaConflictoDTO ficha = mapper.aFicha(conflicto);

        assertThat(ficha.formulaEvaluada().nombre()).isEqualTo("Aleación de prueba");
        assertThat(ficha.formulaEvaluada().aplicacionTecnica()).isEqualTo("Corte industrial");
        assertThat(ficha.formulaEvaluada().estado()).isEqualTo("APROBADA");
        assertThat(ficha.formulaEvaluada().componentes()).containsExactly(
                new FichaConflictoDTO.ComponenteFormulaDTO(
                        "mat-001", "Hierro", BigDecimal.valueOf(60), BigDecimal.valueOf(2), "kg"));
    }

    @Test
    @DisplayName("La ficha también reconoce la foto guardada por el barrido automático")
    void deberiaMapearFotoFormulaDelBarrido() {
        Conflicto conflicto = conflicto(EstadoConflicto.DETECTADO, null);
        conflicto.setRevision(RevisionFormula.builder().parametros(Map.of(
                "fotoFormula", Map.of(
                        "nombre", "Fórmula de barrido",
                        "componentes", List.of())))
                .build());

        assertThat(mapper.aFicha(conflicto).formulaEvaluada().nombre()).isEqualTo("Fórmula de barrido");
    }

    @Test
    @DisplayName("Un conflicto DESCARTADO trae motivo, usuario y fecha del descarte")
    void deberiaMapearLosDatosDelDescarte() {
        FichaConflictoDTO ficha = mapper.aFicha(conflicto(EstadoConflicto.DESCARTADO, null));

        assertThat(ficha.motivoDescarte()).isEqualTo("La patente protege otra aleación");
        assertThat(ficha.usuarioDescarte()).isEqualTo("jperez");
        assertThat(ficha.fechaDescarte()).isEqualTo(DESCARTE);
        assertThat(ficha.reivindicaciones()).isEmpty();
    }

    @Test
    @DisplayName("Las reivindicaciones vacías o en blanco se omiten")
    void deberiaOmitirReivindicacionesVacias() {
        FichaConflictoDTO ficha = mapper.aFicha(conflicto(EstadoConflicto.DETECTADO, " 1. Única \r\n\n   "));

        assertThat(ficha.reivindicaciones()).containsExactly("1. Única");
        assertThat(mapper.aFicha(conflicto(EstadoConflicto.DETECTADO, "   ")).reivindicaciones()).isEmpty();
    }

    private static Conflicto conflicto(EstadoConflicto estado, String reivindicaciones) {
        Patente patente = Patente.builder().codigoPatente("PAT-998822").titulo("T".repeat(80))
                .tipoProducto("Aleación metálica").estadoVigencia(EstadoVigenciaPatente.CONCEDIDA)
                .fechaSolicitud(LocalDate.of(2018, 3, 10)).fechaConcesion(LocalDate.of(2020, 6, 22))
                .fechaVencimiento(LocalDate.of(2038, 3, 10)).jurisdiccion("US")
                .resumen("Aleación a base de hierro").reivindicaciones(reivindicaciones).build();
        return Conflicto.builder().conflictoId(100001L).formulaId("form-001").versionFormula("2")
                .patente(patente).estado(estado)
                .fechaDeteccion(DETECCION)
                .motivoDescarte("La patente protege otra aleación")
                .usuarioDescarte(Usuario.builder().username("jperez").build())
                .fechaDescarte(DESCARTE)
                .build();
    }
}
