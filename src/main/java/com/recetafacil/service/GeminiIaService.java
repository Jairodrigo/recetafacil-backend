package com.recetafacil.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recetafacil.dto.RecetaDtos.AnalisisReceta;
import com.recetafacil.dto.RecetaDtos.MedicamentoIa;
import com.recetafacil.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class GeminiIaService implements IaService {

    private static final String PROMPT_RECETA = """
            Eres un asistente que transcribe recetas médicas (impresas o escritas a mano).
            Analiza la imagen y responde SOLO con un JSON válido, sin texto adicional, con este formato exacto:
            {
              "paciente": string|null,
              "medico": string|null,
              "fecha": "YYYY-MM-DD"|null,
              "medicamentos": [
                {"nombre": string, "dosis": string, "frecuencia_horas": number|null,
                 "duracion_dias": number|null, "indicaciones": string|null,
                 "confianza": "alta"|"media"|"baja"}
              ],
              "observaciones": string|null
            }
            Reglas:
            - "nombre": nombre del medicamento (y concentración si aparece, ej. "Amoxicilina 500 mg").
            - "dosis": cantidad por toma (ej. "1 tableta", "5 ml").
            - "frecuencia_horas": convierte expresiones como "cada 8 horas" -> 8, "3 veces al día" -> 8,
              "2 veces al día" -> 12, "una vez al día" -> 24.
            - "duracion_dias": convierte "por 1 semana" -> 7, "por 10 días" -> 10.
            - Si un dato no es legible o no aparece, usa null y "confianza": "baja".
            - "confianza" indica qué tan seguro estás de la lectura de ESE medicamento.
            - NO inventes medicamentos ni datos que no estén en la imagen.
            - Si la imagen no es una receta médica, devuelve "medicamentos": [] y explícalo en "observaciones".
            """;

    private static final Set<String> CONFIANZAS = Set.of("alta", "media", "baja");

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    /** Modelo principal seguido de los de respaldo, en orden. */
    private final List<String> modelos;

    public GeminiIaService(ObjectMapper objectMapper,
                           @Value("${app.gemini.api-key}") String apiKey,
                           @Value("${app.gemini.model}") String model,
                           @Value("${app.gemini.modelos-respaldo}") List<String> respaldo) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        // Si un modelo se cuelga (a veces Gemini envía las cabeceras y no el cuerpo), pasar al siguiente.
        // Un análisis normal tarda 5-15 s y una respuesta de chat 3-5 s.
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory)
                .build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.modelos = new ArrayList<>();
        this.modelos.add(model.trim());
        respaldo.stream().map(String::trim).filter(m -> !m.isEmpty() && !modelos.contains(m)).forEach(modelos::add);
    }

    @Override
    public ResultadoAnalisis analizarReceta(byte[] imagen, String mimeType) {
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(
                        Map.of("text", PROMPT_RECETA),
                        Map.of("inline_data", Map.of(
                                "mime_type", mimeType,
                                "data", Base64.getEncoder().encodeToString(imagen)))))),
                "generationConfig", Map.of(
                        "temperature", 0,
                        "responseMimeType", "application/json"));

        String texto = generarContenido(body);
        try {
            return new ResultadoAnalisis(parsearAnalisis(texto), texto);
        } catch (Exception e) {
            log.warn("Respuesta de la IA no es un JSON válido: {}", texto);
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "La IA devolvió una respuesta con formato inválido. Intenta de nuevo con una foto más clara.");
        }
    }

    @Override
    public String responderChat(String instrucciones, List<MensajeChat> historial, String pregunta) {
        List<Map<String, Object>> contents = new ArrayList<>();
        for (MensajeChat m : historial) {
            // Gemini usa los roles "user" y "model"
            contents.add(Map.of("role", m.deUsuario() ? "user" : "model", "parts", List.of(Map.of("text", m.texto()))));
        }
        contents.add(Map.of("role", "user", "parts", List.of(Map.of("text", pregunta))));

        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instrucciones))),
                "contents", contents,
                "generationConfig", Map.of("temperature", 0.3));
        return generarContenido(body).trim();
    }

    /** Llama a Gemini y devuelve el texto de la primera respuesta. */
    private String generarContenido(Map<String, Object> body) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "La IA no está configurada: falta la variable GEMINI_API_KEY en el servidor");
        }
        JsonNode respuesta = llamarConRespaldo(body);

        // Concatena las partes de texto de la primera respuesta candidata
        StringBuilder texto = new StringBuilder();
        if (respuesta != null) {
            for (JsonNode parte : respuesta.path("candidates").path(0).path("content").path("parts")) {
                if (!parte.path("thought").asBoolean(false)) {
                    texto.append(parte.path("text").asText(""));
                }
            }
        }
        if (texto.isEmpty()) {
            log.warn("Gemini no devolvió texto: {}", respuesta);
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "La IA no pudo generar una respuesta. Intenta de nuevo.");
        }
        return texto.toString();
    }

    /**
     * Prueba el modelo principal y, si está saturado, no responde o ya no existe,
     * pasa al siguiente modelo de respaldo. Los modelos de Gemini se saturan seguido.
     */
    private JsonNode llamarConRespaldo(Map<String, Object> body) {
        ApiException ultimoError = null;
        for (String modelo : modelos) {
            try {
                long inicio = System.currentTimeMillis();
                JsonNode respuesta = restClient.post()
                        .uri("/models/{model}:generateContent", modelo)
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);
                log.info("Gemini {} respondió en {} ms", modelo, System.currentTimeMillis() - inicio);
                return respuesta;
            } catch (RestClientResponseException e) {
                int codigo = e.getStatusCode().value();
                log.warn("Gemini {} respondió {}: {}", modelo, codigo, resumir(e.getResponseBodyAsString()));
                if (codigo == 400 || codigo == 401 || codigo == 403) {
                    // Petición o API key inválida: otro modelo no lo va a arreglar
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "El servicio de IA rechazó la petición (código " + codigo + "). Revisa la configuración del servidor.");
                }
                ultimoError = codigo == 429
                        ? new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Se alcanzó el límite de uso de la IA. Espera un minuto e intenta de nuevo.")
                        : new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "La IA está saturada en este momento. Intenta de nuevo en unos segundos.");
            } catch (ResourceAccessException e) {
                log.warn("Gemini {} no respondió a tiempo: {}", modelo, e.getMessage());
                ultimoError = new ApiException(HttpStatus.GATEWAY_TIMEOUT,
                        "La IA tardó demasiado en responder. Intenta de nuevo.");
            } catch (RestClientException e) {
                // Ej.: la conexión se cortó o venció el tiempo mientras se leía el cuerpo de la respuesta
                log.warn("Gemini {} falló al leer la respuesta: {}", modelo, e.getMostSpecificCause().getMessage());
                ultimoError = new ApiException(HttpStatus.BAD_GATEWAY,
                        "No se pudo obtener respuesta de la IA. Intenta de nuevo.");
            }
        }
        throw ultimoError;
    }

    private static String resumir(String s) {
        if (s == null) {
            return "";
        }
        String limpio = s.replaceAll("\\s+", " ");
        return limpio.length() > 300 ? limpio.substring(0, 300) : limpio;
    }

    /** Valida y normaliza el JSON de la IA. Lanza excepción si no es un JSON con la forma esperada. */
    private AnalisisReceta parsearAnalisis(String texto) throws Exception {
        String json = texto.trim();
        // Por si la IA envuelve el JSON en ```json ... ```
        int inicio = json.indexOf('{');
        int fin = json.lastIndexOf('}');
        if (inicio < 0 || fin <= inicio) {
            throw new IllegalArgumentException("No hay un objeto JSON");
        }
        JsonNode raiz = objectMapper.readTree(json.substring(inicio, fin + 1));
        if (!raiz.isObject()) {
            throw new IllegalArgumentException("La raíz no es un objeto");
        }

        List<MedicamentoIa> medicamentos = new ArrayList<>();
        for (JsonNode m : raiz.path("medicamentos")) {
            String nombre = texto(m, "nombre");
            if (nombre == null) {
                continue; // un medicamento sin nombre no sirve
            }
            Integer frecuencia = entero(m, "frecuencia_horas");
            Integer duracion = entero(m, "duracion_dias");
            String confianza = texto(m, "confianza");
            confianza = confianza != null && CONFIANZAS.contains(confianza.toLowerCase())
                    ? confianza.toLowerCase() : "baja";
            if (frecuencia == null || duracion == null) {
                confianza = "baja";
            }
            medicamentos.add(new MedicamentoIa(nombre, texto(m, "dosis"), frecuencia, duracion,
                    texto(m, "indicaciones"), confianza));
        }

        return new AnalisisReceta(texto(raiz, "paciente"), texto(raiz, "medico"), fecha(raiz, "fecha"),
                medicamentos, texto(raiz, "observaciones"));
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode v = nodo.get(campo);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asText().trim();
        return s.isEmpty() || s.equalsIgnoreCase("null") ? null : s;
    }

    private static Integer entero(JsonNode nodo, String campo) {
        JsonNode v = nodo.get(campo);
        if (v == null || v.isNull()) {
            return null;
        }
        if (v.isNumber()) {
            int n = (int) Math.round(v.asDouble());
            return n > 0 ? n : null;
        }
        try {
            int n = (int) Math.round(Double.parseDouble(v.asText().trim()));
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate fecha(JsonNode nodo, String campo) {
        String s = texto(nodo, campo);
        if (s == null) {
            return null;
        }
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
