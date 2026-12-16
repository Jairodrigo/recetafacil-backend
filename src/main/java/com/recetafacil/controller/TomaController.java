package com.recetafacil.controller;

import com.recetafacil.dto.TomaDtos.ActualizarTomaRequest;
import com.recetafacil.dto.TomaDtos.AdherenciaResponse;
import com.recetafacil.dto.TomaDtos.TomaResponse;
import com.recetafacil.service.TomaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TomaController {

    private final TomaService tomaService;

    @GetMapping("/tomas/hoy")
    public List<TomaResponse> hoy(@AuthenticationPrincipal Long usuarioId) {
        return tomaService.hoy(usuarioId);
    }

    @GetMapping("/tomas/proximas")
    public List<TomaResponse> proximas(@AuthenticationPrincipal Long usuarioId,
                                       @RequestParam(defaultValue = "50") int limite) {
        return tomaService.proximas(usuarioId, limite);
    }

    /** Body: {"estado": "TOMADO"} u {"estado": "OMITIDO"} */
    @PatchMapping("/tomas/{id}")
    public TomaResponse actualizar(@AuthenticationPrincipal Long usuarioId, @PathVariable Long id,
                                   @Valid @RequestBody ActualizarTomaRequest req) {
        return tomaService.actualizarEstado(usuarioId, id, req.estado());
    }

    @GetMapping("/estadisticas/adherencia")
    public AdherenciaResponse adherencia(@AuthenticationPrincipal Long usuarioId) {
        return tomaService.adherencia(usuarioId);
    }
}
