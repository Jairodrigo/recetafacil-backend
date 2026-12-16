package com.recetafacil.service;

import com.recetafacil.dto.RecetaDtos.AnalisisReceta;

import java.util.List;

/**
 * Abstracción del proveedor de IA. Para cambiar de proveedor (OpenAI, Claude, etc.)
 * basta con crear otra implementación de esta interfaz.
 */
public interface IaService {

    /** Resultado del análisis: los datos ya validados + el JSON crudo devuelto por la IA. */
    record ResultadoAnalisis(AnalisisReceta analisis, String jsonCrudo) {
    }

    /** Un mensaje previo de la conversación. */
    record MensajeChat(boolean deUsuario, String texto) {
    }

    ResultadoAnalisis analizarReceta(byte[] imagen, String mimeType);

    /**
     * Responde una pregunta del usuario.
     *
     * @param instrucciones reglas + datos del usuario (contexto)
     * @param historial     mensajes anteriores de la conversación (puede estar vacío)
     * @param pregunta      pregunta actual
     */
    String responderChat(String instrucciones, List<MensajeChat> historial, String pregunta);
}
