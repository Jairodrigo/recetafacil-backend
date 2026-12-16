package com.recetafacil.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class RecetaDtos {

    private RecetaDtos() {
    }

    // ---------- Resultado del análisis de la IA ----------

    public record MedicamentoIa(String nombre, String dosis, Integer frecuenciaHoras, Integer duracionDias,
                                String indicaciones, String confianza) {
    }

    public record AnalisisReceta(String paciente, String medico, LocalDate fecha,
                                 List<MedicamentoIa> medicamentos, String observaciones) {
    }

    /** Respuesta de POST /api/recetas/analizar. imagenPath se reenvía al guardar la receta. */
    public record AnalisisResponse(String imagenPath, AnalisisReceta analisis) {
    }

    // ---------- Guardar receta confirmada ----------

    public record MedicamentoRequest(
            @NotBlank(message = "El nombre del medicamento es obligatorio") @Size(max = 255) String nombre,
            @Size(max = 255) String dosis,
            @NotNull(message = "Indica cada cuántas horas") @Min(value = 1, message = "Mínimo cada 1 hora")
            @Max(value = 168, message = "Máximo cada 168 horas") Integer frecuenciaHoras,
            @NotNull(message = "Indica la duración en días") @Min(value = 1, message = "Mínimo 1 día")
            @Max(value = 365, message = "Máximo 365 días") Integer duracionDias,
            @Size(max = 500) String indicaciones,
            /* Opcional: si no se envía se usa la horaInicio de la receta. */
            LocalDateTime horaInicio) {
    }

    public record GuardarRecetaRequest(
            String imagenPath,
            @Size(max = 255) String medico,
            @Size(max = 255) String paciente,
            LocalDate fechaReceta,
            @NotNull(message = "Indica la hora de la primera toma") LocalDateTime horaInicio,
            @NotEmpty(message = "Agrega al menos un medicamento") @Valid List<MedicamentoRequest> medicamentos) {
    }

    // ---------- Consultas ----------

    public record RecetaResumen(Long id, String medico, String paciente, LocalDate fechaReceta,
                                LocalDateTime fechaCreacion, List<String> medicamentos, boolean tieneImagen) {
    }

    public record MedicamentoDetalle(Long id, String nombre, String dosis, Integer frecuenciaHoras,
                                     Integer duracionDias, String indicaciones, LocalDateTime horaInicio,
                                     boolean activo, int totalTomas, int tomadas, int omitidas) {
    }

    public record RecetaDetalle(Long id, String medico, String paciente, LocalDate fechaReceta,
                                LocalDateTime fechaCreacion, boolean tieneImagen,
                                List<MedicamentoDetalle> medicamentos) {
    }
}
