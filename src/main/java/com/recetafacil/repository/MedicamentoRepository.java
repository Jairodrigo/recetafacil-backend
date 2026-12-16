package com.recetafacil.repository;

import com.recetafacil.entity.Medicamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MedicamentoRepository extends JpaRepository<Medicamento, Long> {

    /** Medicamentos del usuario con su receta ya cargada (evita lazy loading fuera de transacción). */
    @Query("""
            SELECT m FROM Medicamento m JOIN FETCH m.receta r
            WHERE r.usuario.id = :usuarioId
            ORDER BY m.horaInicio""")
    List<Medicamento> buscarPorUsuario(@Param("usuarioId") Long usuarioId);
}
