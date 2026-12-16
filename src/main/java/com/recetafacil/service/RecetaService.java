package com.recetafacil.service;

import com.recetafacil.dto.RecetaDtos.*;
import com.recetafacil.entity.*;
import com.recetafacil.exception.ApiException;
import com.recetafacil.repository.RecetaRepository;
import com.recetafacil.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RecetaService {

    private final RecetaRepository recetaRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlmacenamientoService almacenamiento;
    private final IaService iaService;

    /** Guarda la imagen, la analiza con IA y devuelve lo extraído (no guarda medicamentos todavía). */
    public AnalisisResponse analizar(Long usuarioId, MultipartFile imagen) {
        if (imagen == null || imagen.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Debes enviar una imagen");
        }
        String mimeType = normalizarMime(imagen.getContentType());
        if (!AlmacenamientoService.EXTENSIONES.containsKey(mimeType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Formato no soportado. Usa JPG, PNG, WEBP o HEIC");
        }
        byte[] datos;
        try {
            datos = imagen.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen");
        }

        String nombre = almacenamiento.guardarImagen(usuarioId, datos, mimeType);
        IaService.ResultadoAnalisis resultado;
        try {
            resultado = iaService.analizarReceta(datos, mimeType);
        } catch (RuntimeException e) {
            almacenamiento.eliminarImagen(nombre); // no dejar imágenes huérfanas si la IA falla
            throw e;
        }
        almacenamiento.guardarRespuestaIa(nombre, resultado.jsonCrudo());
        return new AnalisisResponse(nombre, resultado.analisis());
    }

    /** Guarda la receta confirmada por el usuario y genera todas sus tomas. */
    @Transactional
    public RecetaDetalle guardar(Long usuarioId, GuardarRecetaRequest req) {
        Receta receta = new Receta();
        receta.setUsuario(usuarioRepository.getReferenceById(usuarioId));
        receta.setMedico(vacioANull(req.medico()));
        receta.setPaciente(vacioANull(req.paciente()));
        receta.setFechaReceta(req.fechaReceta());

        if (req.imagenPath() != null && !req.imagenPath().isBlank()) {
            almacenamiento.validarPropietario(req.imagenPath(), usuarioId);
            receta.setImagenPath(req.imagenPath());
            receta.setRespuestaIa(almacenamiento.leerRespuestaIa(req.imagenPath()));
        }

        for (MedicamentoRequest m : req.medicamentos()) {
            Medicamento med = new Medicamento();
            med.setNombre(m.nombre().trim());
            med.setDosis(vacioANull(m.dosis()));
            med.setFrecuenciaHoras(m.frecuenciaHoras());
            med.setDuracionDias(m.duracionDias());
            med.setIndicaciones(vacioANull(m.indicaciones()));
            med.setHoraInicio(m.horaInicio() != null ? m.horaInicio() : req.horaInicio());
            generarTomas(med);
            receta.agregarMedicamento(med);
        }

        return aDetalle(recetaRepository.save(receta));
    }

    @Transactional(readOnly = true)
    public List<RecetaResumen> listar(Long usuarioId) {
        return recetaRepository.findByUsuarioIdOrderByFechaCreacionDesc(usuarioId).stream()
                .map(r -> new RecetaResumen(r.getId(), r.getMedico(), r.getPaciente(), r.getFechaReceta(),
                        r.getFechaCreacion(),
                        r.getMedicamentos().stream().map(Medicamento::getNombre).toList(),
                        r.getImagenPath() != null))
                .toList();
    }

    @Transactional(readOnly = true)
    public RecetaDetalle obtener(Long usuarioId, Long recetaId) {
        return aDetalle(buscar(usuarioId, recetaId));
    }

    /** Elimina la receta con sus medicamentos y tomas (cascada) y sus archivos. */
    @Transactional
    public void eliminar(Long usuarioId, Long recetaId) {
        Receta receta = buscar(usuarioId, recetaId);
        String imagen = receta.getImagenPath();
        recetaRepository.delete(receta);
        recetaRepository.flush(); // si falla el borrado en BD, no se tocan los archivos
        if (imagen != null) {
            almacenamiento.eliminarArchivos(imagen);
        }
    }

    @Transactional(readOnly = true)
    public ImagenReceta imagen(Long usuarioId, Long recetaId) {
        Receta receta = buscar(usuarioId, recetaId);
        if (receta.getImagenPath() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Esta receta no tiene imagen");
        }
        return new ImagenReceta(almacenamiento.leerImagen(receta.getImagenPath()),
                almacenamiento.mimeType(receta.getImagenPath()));
    }

    public record ImagenReceta(byte[] datos, String mimeType) {
    }

    /** Una toma cada frecuenciaHoras desde horaInicio, durante duracionDias. */
    private static void generarTomas(Medicamento med) {
        LocalDateTime fin = med.getHoraInicio().plusDays(med.getDuracionDias());
        for (LocalDateTime t = med.getHoraInicio(); t.isBefore(fin); t = t.plusHours(med.getFrecuenciaHoras())) {
            Toma toma = new Toma();
            toma.setFechaHoraProgramada(t);
            med.agregarToma(toma);
        }
    }

    private Receta buscar(Long usuarioId, Long recetaId) {
        return recetaRepository.findByIdAndUsuarioId(recetaId, usuarioId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Receta no encontrada"));
    }

    private static RecetaDetalle aDetalle(Receta r) {
        List<MedicamentoDetalle> meds = r.getMedicamentos().stream().map(m -> new MedicamentoDetalle(
                m.getId(), m.getNombre(), m.getDosis(), m.getFrecuenciaHoras(), m.getDuracionDias(),
                m.getIndicaciones(), m.getHoraInicio(), m.isActivo(), m.getTomas().size(),
                contar(m, EstadoToma.TOMADO), contar(m, EstadoToma.OMITIDO))).toList();
        return new RecetaDetalle(r.getId(), r.getMedico(), r.getPaciente(), r.getFechaReceta(),
                r.getFechaCreacion(), r.getImagenPath() != null, meds);
    }

    private static int contar(Medicamento m, EstadoToma estado) {
        return (int) m.getTomas().stream().filter(t -> t.getEstado() == estado).count();
    }

    private static String normalizarMime(String mime) {
        if (mime == null || mime.isBlank() || mime.equals("application/octet-stream")) {
            return "image/jpeg"; // algunos clientes móviles no envían el tipo
        }
        return mime.toLowerCase().equals("image/jpg") ? "image/jpeg" : mime.toLowerCase();
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
