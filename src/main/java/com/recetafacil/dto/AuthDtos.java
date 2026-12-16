package com.recetafacil.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegistroRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 100) String nombre,
            @NotBlank(message = "El email es obligatorio") @Email(message = "Email inválido") String email,
            @NotBlank @Size(min = 6, message = "La contraseña debe tener al menos 6 caracteres") String password) {
    }

    public record LoginRequest(
            @NotBlank(message = "El email es obligatorio") String email,
            @NotBlank(message = "La contraseña es obligatoria") String password) {
    }

    public record AuthResponse(String token, Long id, String nombre, String email) {
    }
}
