package com.recetafacil.service;

import com.recetafacil.dto.ChatDtos.ChatRequest;
import com.recetafacil.dto.ChatDtos.ChatResponse;
import com.recetafacil.dto.ChatDtos.MensajeDto;
import com.recetafacil.dto.TomaDtos.AdherenciaResponse;
import com.recetafacil.entity.EstadoToma;
import com.recetafacil.entity.Medicamento;
import com.recetafacil.entity.Toma;
import com.recetafacil.repository.MedicamentoRepository;
import com.recetafacil.repository.TomaRepository;
import com.recetafacil.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Asistente de chat: envía a la IA la pregunta junto con los datos del usuario
 * (medicamentos, tomas y adherencia) para que responda solo con base en ellos.
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int MAX_HISTORIAL = 10;
    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy, HH:mm", ES);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d/MM/yyyy", ES);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", ES);

    /** Aviso fijo que debe cerrar toda respuesta con información general de un medicamento. */
    static final String AVISO_INFO_GENERAL = "ℹ️ Esta es información general. Para una respuesta más certera sobre "
            + "tu caso, consulta a tu médico o a un especialista.";

    /** Preguntas sobre para qué sirve o qué es un medicamento (llevan siempre el aviso). */
    private static final Pattern PREGUNTA_INFO_GENERAL = Pattern.compile(
            "para\\s+qu[eé]\\s+(sirve|es|se\\s+usa|me\\s+(lo|la)\\s+dieron)|qu[eé]\\s+(es|tipo\\s+de)|sirve\\s+para|qu[eé]\\s+hace",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final String REGLAS = """
            Eres el asistente de RecetaFácil, una app que ayuda a las personas a cumplir sus tratamientos.
            Reglas obligatorias:
            - Para preguntas sobre SUS recetas, horarios, dosis, duración, tomas o cumplimiento, responde SOLO
              con base en los DATOS DEL USUARIO de abajo. Si el dato no está ahí, dilo y no inventes.
            - Si pregunta para qué sirve un medicamento o qué tipo de medicamento es, puedes dar una
              descripción GENERAL y breve (ej. "es un antibiótico que se usa para infecciones bacterianas").
              No afirmes por qué se lo recetaron a ÉL: eso solo lo sabe su médico.
              En ese caso, termina SIEMPRE tu respuesta con esta frase exacta, en una línea aparte:
              "%s"
            - NO des diagnósticos, NO recomiendes medicamentos nuevos y NO cambies dosis, horarios ni duración.
            - Ante dudas sobre síntomas, efectos secundarios, interacciones, olvidos de dosis o cambios en el
              tratamiento, recomienda consultar a su médico o farmacéutico.
            - Si te preguntan algo que no tiene que ver con medicamentos, indica amablemente que solo
              puedes ayudar con sus recetas y recordatorios.
            - Responde en español, de forma breve, clara y amable (máximo unas 6 líneas). Usa texto simple,
              sin tablas ni formato Markdown complejo.
            """.formatted(AVISO_INFO_GENERAL);

    private final IaService iaService;
    private final UsuarioRepository usuarioRepository;
    private final MedicamentoRepository medicamentoRepository;
    private final TomaRepository tomaRepository;
    private final TomaService tomaService;

    public ChatResponse responder(Long usuarioId, ChatRequest req) {
        String instrucciones = REGLAS + "\n" + contextoUsuario(usuarioId);

        List<MensajeDto> historial = req.historial() == null ? List.of() : req.historial();
        List<IaService.MensajeChat> previos = historial.stream()
                .skip(Math.max(0, historial.size() - MAX_HISTORIAL))
                .map(m -> new IaService.MensajeChat("usuario".equalsIgnoreCase(m.rol()), m.texto()))
                .toList();

        String pregunta = req.pregunta().trim();
        String respuesta = iaService.responderChat(instrucciones, previos, pregunta);
        return new ChatResponse(asegurarAviso(pregunta, respuesta));
    }

    /**
     * Garantiza el aviso en preguntas de información general aunque la IA lo olvide.
     * Si la IA ya lo escribió (o una variante), no se duplica.
     */
    static String asegurarAviso(String pregunta, String respuesta) {
        boolean esInfoGeneral = PREGUNTA_INFO_GENERAL.matcher(pregunta).find();
        boolean yaTieneAviso = respuesta.contains("información general");
        return esInfoGeneral && !yaTieneAviso ? respuesta + "\n\n" + AVISO_INFO_GENERAL : respuesta;
    }

    /**
     * Resume en texto los datos del usuario para dárselos a la IA como contexto.
     * Las consultas traen las relaciones con JOIN FETCH, así no se necesita una transacción
     * abierta (que además quedaría abierta mientras se espera a la IA).
     */
    String contextoUsuario(Long usuarioId) {
        LocalDateTime ahora = LocalDateTime.now();
        StringBuilder sb = new StringBuilder("=== DATOS DEL USUARIO ===\n");
        usuarioRepository.findById(usuarioId).ifPresent(u -> sb.append("Nombre: ").append(u.getNombre()).append('\n'));
        sb.append("Fecha y hora actual: ").append(ahora.format(FECHA_HORA)).append("\n\n");

        List<Medicamento> medicamentos = medicamentoRepository.buscarPorUsuario(usuarioId);
        sb.append("MEDICAMENTOS RECETADOS:\n");
        if (medicamentos.isEmpty()) {
            sb.append("- El usuario aún no tiene recetas registradas.\n");
        }
        for (Medicamento m : medicamentos) {
            LocalDateTime fin = m.getHoraInicio().plusDays(m.getDuracionDias());
            sb.append("- ").append(m.getNombre());
            if (m.getDosis() != null) sb.append(", dosis: ").append(m.getDosis());
            sb.append(", cada ").append(m.getFrecuenciaHoras()).append(" horas por ").append(m.getDuracionDias()).append(" días");
            sb.append(" (del ").append(m.getHoraInicio().format(FECHA)).append(" al ").append(fin.format(FECHA)).append(")");
            sb.append(ahora.isAfter(fin) ? " [TRATAMIENTO TERMINADO]" : " [EN CURSO]");
            if (m.getIndicaciones() != null) sb.append(". Indicaciones: ").append(m.getIndicaciones());
            if (m.getReceta().getMedico() != null) sb.append(". Recetado por: ").append(m.getReceta().getMedico());
            sb.append('\n');
        }

        LocalDateTime hoy = LocalDate.now().atStartOfDay();
        List<Toma> tomasHoy = tomaRepository.buscarEntre(usuarioId, hoy, hoy.plusDays(1));
        sb.append("\nTOMAS DE HOY:\n");
        if (tomasHoy.isEmpty()) sb.append("- No hay tomas programadas hoy.\n");
        for (Toma t : tomasHoy) {
            sb.append("- ").append(t.getFechaHoraProgramada().format(HORA)).append(" ")
                    .append(t.getMedicamento().getNombre()).append(": ").append(describir(t, ahora)).append('\n');
        }

        List<Toma> proximas = tomaRepository.buscarPorEstadoDesde(usuarioId, EstadoToma.PENDIENTE, ahora, PageRequest.of(0, 5));
        sb.append("\nPRÓXIMAS TOMAS:\n");
        if (proximas.isEmpty()) sb.append("- No hay tomas pendientes.\n");
        for (Toma t : proximas) {
            sb.append("- ").append(t.getFechaHoraProgramada().format(FECHA_HORA)).append(": ")
                    .append(t.getMedicamento().getNombre()).append('\n');
        }

        AdherenciaResponse adherencia = tomaService.adherencia(usuarioId);
        sb.append("\nCUMPLIMIENTO (tomas cuya hora ya pasó):\n");
        if (adherencia.porcentajeGeneral() == null) {
            sb.append("- Aún no hay tomas vencidas para calcularlo.\n");
        } else {
            sb.append("- General: ").append(adherencia.porcentajeGeneral()).append("%\n");
            adherencia.medicamentos().forEach(a -> sb.append("- ").append(a.nombre()).append(": ")
                    .append(a.porcentaje()).append("% (").append(a.tomadas()).append(" tomadas, ")
                    .append(a.omitidas()).append(" omitidas, ").append(a.sinRegistrar()).append(" sin marcar)\n"));
        }
        return sb.toString();
    }

    private static String describir(Toma t, LocalDateTime ahora) {
        return switch (t.getEstado()) {
            case TOMADO -> "tomada";
            case OMITIDO -> "omitida";
            case PENDIENTE -> t.getFechaHoraProgramada().isBefore(ahora) ? "pendiente (ya pasó la hora, no marcada)" : "pendiente";
        };
    }
}
