package com.recetafacil.service;

import com.recetafacil.dto.AuthDtos.AuthResponse;
import com.recetafacil.dto.AuthDtos.LoginRequest;
import com.recetafacil.dto.AuthDtos.RegistroRequest;
import com.recetafacil.entity.Usuario;
import com.recetafacil.exception.ApiException;
import com.recetafacil.repository.UsuarioRepository;
import com.recetafacil.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse registrar(RegistroRequest req) {
        String email = req.email().trim().toLowerCase();
        if (usuarioRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese email");
        }
        Usuario usuario = new Usuario();
        usuario.setNombre(req.nombre().trim());
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(req.password()));
        usuarioRepository.save(usuario);
        return respuesta(usuario);
    }

    public AuthResponse login(LoginRequest req) {
        Usuario usuario = usuarioRepository.findByEmail(req.email().trim().toLowerCase())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPassword()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos"));
        return respuesta(usuario);
    }

    private AuthResponse respuesta(Usuario u) {
        return new AuthResponse(jwtService.generarToken(u.getId(), u.getEmail()), u.getId(), u.getNombre(), u.getEmail());
    }
}
