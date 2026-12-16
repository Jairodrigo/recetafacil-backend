package com.recetafacil.dto;

import com.recetafacil.entity.EstadoToma;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class TomaDtos {

    private TomaDtos() {
    }

    public record TomaResponse(Long id, Long medicamentoId, String medicamento, String dosis, String indicaciones,
                               LocalDateTime fechaHoraProgramada, EstadoToma estado,
                               LocalDateTime fechaHoraRegistro) {
    }

    public record ActualizarTomaRequest(@NotNull(message = "El estado es obligatorio") EstadoToma estado) {
    }

    public record AdherenciaMedicamento(Long medicamentoId, String nombre, String dosis,
                                        int tomadas, int omitidas, int sinRegistrar, int total,
                                        Integer porcentaje) {
    }

    /** porcentaje = tomadas / tomas ya vencidas (las futuras no cuentan). null si aún no hay tomas vencidas. */
    public record AdherenciaResponse(Integer porcentajeGeneral, List<AdherenciaMedicamento> medicamentos) {
    }
}
