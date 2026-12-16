package com.recetafacil.controller;

import com.recetafacil.dto.RecetaDtos.*;
import com.recetafacil.service.RecetaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/recetas")
@RequiredArgsConstructor
public class RecetaController {

    private final RecetaService recetaService;

    /** multipart/form-data con el campo "imagen". */
    @PostMapping(value = "/analizar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AnalisisResponse analizar(@AuthenticationPrincipal Long usuarioId,
                                     @RequestParam("imagen") MultipartFile imagen) {
        return recetaService.analizar(usuarioId, imagen);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecetaDetalle guardar(@AuthenticationPrincipal Long usuarioId,
                                 @Valid @RequestBody GuardarRecetaRequest req) {
        return recetaService.guardar(usuarioId, req);
    }

    @GetMapping
    public List<RecetaResumen> listar(@AuthenticationPrincipal Long usuarioId) {
        return recetaService.listar(usuarioId);
    }

    @GetMapping("/{id}")
    public RecetaDetalle obtener(@AuthenticationPrincipal Long usuarioId, @PathVariable Long id) {
        return recetaService.obtener(usuarioId, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@AuthenticationPrincipal Long usuarioId, @PathVariable Long id) {
        recetaService.eliminar(usuarioId, id);
    }

    @GetMapping("/{id}/imagen")
    public ResponseEntity<byte[]> imagen(@AuthenticationPrincipal Long usuarioId, @PathVariable Long id) {
        RecetaService.ImagenReceta img = recetaService.imagen(usuarioId, id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(img.mimeType())).body(img.datos());
    }
}
