package com.recetafacil.service;

import com.recetafacil.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Guarda las imágenes de recetas en la carpeta local "uploads".
 * Junto a cada imagen se guarda la respuesta cruda de la IA (mismo nombre, extensión .json).
 * Los nombres tienen la forma {usuarioId}_{uuid}.{ext} para verificar el dueño.
 */
@Service
public class AlmacenamientoService {

    public static final Map<String, String> EXTENSIONES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/heic", "heic",
            "image/heif", "heif");

    private static final Pattern NOMBRE_VALIDO =
            Pattern.compile("^(\\d+)_[0-9a-f\\-]{36}\\.(jpg|png|webp|heic|heif)$");

    private final Path carpeta;

    public AlmacenamientoService(@Value("${app.uploads-dir}") String uploadsDir) throws IOException {
        this.carpeta = Path.of(uploadsDir).toAbsolutePath().normalize();
        Files.createDirectories(carpeta);
    }

    public String guardarImagen(Long usuarioId, byte[] datos, String mimeType) {
        String nombre = usuarioId + "_" + UUID.randomUUID() + "." + EXTENSIONES.get(mimeType);
        escribir(carpeta.resolve(nombre), datos);
        return nombre;
    }

    public void eliminarImagen(String nombreImagen) {
        try {
            Files.deleteIfExists(carpeta.resolve(nombreImagen));
        } catch (IOException ignored) {
            // si no se puede borrar no es grave
        }
    }

    /** Borra la imagen y la respuesta de la IA asociada. */
    public void eliminarArchivos(String nombreImagen) {
        eliminarImagen(nombreImagen);
        try {
            Files.deleteIfExists(rutaJson(nombreImagen));
        } catch (IOException ignored) {
            // si no se puede borrar no es grave
        }
    }

    public void guardarRespuestaIa(String nombreImagen, String json) {
        escribir(rutaJson(nombreImagen), json.getBytes(StandardCharsets.UTF_8));
    }

    /** Lee la respuesta de la IA asociada a la imagen, o null si no existe. */
    public String leerRespuestaIa(String nombreImagen) {
        Path ruta = rutaJson(nombreImagen);
        try {
            return Files.exists(ruta) ? Files.readString(ruta) : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] leerImagen(String nombreImagen) {
        try {
            return Files.readAllBytes(carpeta.resolve(nombreImagen));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Imagen no encontrada");
        }
    }

    /** Verifica que el nombre sea válido, pertenezca al usuario y exista. */
    public void validarPropietario(String nombreImagen, Long usuarioId) {
        var m = NOMBRE_VALIDO.matcher(nombreImagen);
        if (!m.matches() || !m.group(1).equals(String.valueOf(usuarioId))
                || !Files.exists(carpeta.resolve(nombreImagen))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La imagen indicada no es válida");
        }
    }

    public String mimeType(String nombreImagen) {
        String ext = nombreImagen.substring(nombreImagen.lastIndexOf('.') + 1);
        return EXTENSIONES.entrySet().stream()
                .filter(e -> e.getValue().equals(ext))
                .map(Map.Entry::getKey)
                .findFirst().orElse("application/octet-stream");
    }

    private Path rutaJson(String nombreImagen) {
        return carpeta.resolve(nombreImagen.substring(0, nombreImagen.lastIndexOf('.')) + ".json");
    }

    private static void escribir(Path ruta, byte[] datos) {
        try {
            Files.write(ruta, datos);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
