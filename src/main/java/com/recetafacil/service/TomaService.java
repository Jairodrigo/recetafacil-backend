package com.recetafacil.service;

import com.recetafacil.dto.TomaDtos.*;
import com.recetafacil.entity.EstadoToma;
import com.recetafacil.entity.Medicamento;
import com.recetafacil.entity.Toma;
import com.recetafacil.exception.ApiException;
import com.recetafacil.repository.TomaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TomaService {

    private final TomaRepository tomaRepository;

    @Transactional(readOnly = true)
    public List<TomaResponse> hoy(Long usuarioId) {
        LocalDateTime inicio = LocalDate.now().atStartOfDay();
        return tomaRepository.buscarEntre(usuarioId, inicio, inicio.plusDays(1)).stream()
                .map(TomaService::aResponse).toList();
    }

    /** Próximas tomas pendientes (para programar notificaciones en el celular). */
    @Transactional(readOnly = true)
    public List<TomaResponse> proximas(Long usuarioId, int limite) {
        int tope = Math.max(1, Math.min(limite, 100));
        return tomaRepository.buscarPorEstadoDesde(usuarioId, EstadoToma.PENDIENTE, LocalDateTime.now(),
                        PageRequest.of(0, tope)).stream()
                .map(TomaService::aResponse).toList();
    }

    @Transactional
    public TomaResponse actualizarEstado(Long usuarioId, Long tomaId, EstadoToma estado) {
        Toma toma = tomaRepository.findByIdAndMedicamentoRecetaUsuarioId(tomaId, usuarioId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Toma no encontrada"));
        // No se puede registrar una toma antes de su hora (1 min de tolerancia por diferencias de reloj)
        if (estado != EstadoToma.PENDIENTE
                && toma.getFechaHoraProgramada().isAfter(LocalDateTime.now().plusMinutes(1))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Aún no es la hora de esta toma. Podrás marcarla desde las "
                    + toma.getFechaHoraProgramada().format(DateTimeFormatter.ofPattern("HH:mm")) + ".");
        }
        toma.setEstado(estado);
        toma.setFechaHoraRegistro(estado == EstadoToma.PENDIENTE ? null : LocalDateTime.now());
        return aResponse(toma);
    }

    /** % de adherencia = tomadas / tomas vencidas (registradas o cuya hora ya pasó). */
    @Transactional(readOnly = true)
    public AdherenciaResponse adherencia(Long usuarioId) {
        List<Toma> vencidas = tomaRepository.buscarVencidas(usuarioId, EstadoToma.PENDIENTE, LocalDateTime.now());

        Map<Medicamento, List<Toma>> porMedicamento = new LinkedHashMap<>();
        for (Toma t : vencidas) {
            porMedicamento.computeIfAbsent(t.getMedicamento(), k -> new ArrayList<>()).add(t);
        }

        int totalTomadas = 0;
        List<AdherenciaMedicamento> resultado = new ArrayList<>();
        for (var entry : porMedicamento.entrySet()) {
            Medicamento m = entry.getKey();
            List<Toma> tomas = entry.getValue();
            int tomadas = contar(tomas, EstadoToma.TOMADO);
            int omitidas = contar(tomas, EstadoToma.OMITIDO);
            totalTomadas += tomadas;
            resultado.add(new AdherenciaMedicamento(m.getId(), m.getNombre(), m.getDosis(), tomadas, omitidas,
                    tomas.size() - tomadas - omitidas, tomas.size(), porcentaje(tomadas, tomas.size())));
        }
        return new AdherenciaResponse(porcentaje(totalTomadas, vencidas.size()), resultado);
    }

    private static int contar(List<Toma> tomas, EstadoToma estado) {
        return (int) tomas.stream().filter(t -> t.getEstado() == estado).count();
    }

    private static Integer porcentaje(int parte, int total) {
        return total == 0 ? null : Math.round(parte * 100f / total);
    }

    private static TomaResponse aResponse(Toma t) {
        Medicamento m = t.getMedicamento();
        return new TomaResponse(t.getId(), m.getId(), m.getNombre(), m.getDosis(), m.getIndicaciones(),
                t.getFechaHoraProgramada(), t.getEstado(), t.getFechaHoraRegistro());
    }
}
