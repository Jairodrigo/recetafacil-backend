package com.recetafacil.repository;

import com.recetafacil.entity.Receta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecetaRepository extends JpaRepository<Receta, Long> {

    List<Receta> findByUsuarioIdOrderByFechaCreacionDesc(Long usuarioId);

    Optional<Receta> findByIdAndUsuarioId(Long id, Long usuarioId);
}
