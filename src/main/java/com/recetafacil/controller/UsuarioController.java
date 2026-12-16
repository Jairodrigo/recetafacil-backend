package com.recetafacil.controller;

import com.recetafacil.exception.ApiException;
import com.recetafacil.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Endpoint simple para verificar el token y obtener los datos del usuario logueado. */
@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioRepository usuarioRepository;

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal Long usuarioId) {
        return usuarioRepository.findById(usuarioId)
                .map(u -> Map.<String, Object>of("id", u.getId(), "nombre", u.getNombre(), "email", u.getEmail()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}
