package com.recetafacil.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    /** rol: "usuario" o "asistente". */
    public record MensajeDto(@NotNull String rol, @NotBlank @Size(max = 4000) String texto) {
    }

    public record ChatRequest(
            @NotBlank(message = "Escribe una pregunta") @Size(max = 1000, message = "La pregunta es muy larga") String pregunta,
            /* Mensajes anteriores (opcional) para mantener el hilo de la conversación. */
            @Valid List<MensajeDto> historial) {
    }

    public record ChatResponse(String respuesta) {
    }
}
