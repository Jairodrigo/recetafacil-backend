package com.recetafacil.repository;

import com.recetafacil.entity.EstadoToma;
import com.recetafacil.entity.Toma;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TomaRepository extends JpaRepository<Toma, Long> {

    Optional<Toma> findByIdAndMedicamentoRecetaUsuarioId(Long id, Long usuarioId);

    @Query("""
            SELECT t FROM Toma t JOIN FETCH t.medicamento m
            WHERE m.receta.usuario.id = :usuarioId AND m.activo = true
              AND t.fechaHoraProgramada >= :desde AND t.fechaHoraProgramada < :hasta
            ORDER BY t.fechaHoraProgramada""")
    List<Toma> buscarEntre(@Param("usuarioId") Long usuarioId,
                           @Param("desde") LocalDateTime desde,
                           @Param("hasta") LocalDateTime hasta);

    @Query("""
            SELECT t FROM Toma t JOIN FETCH t.medicamento m
            WHERE m.receta.usuario.id = :usuarioId AND m.activo = true
              AND t.estado = :estado AND t.fechaHoraProgramada > :desde
            ORDER BY t.fechaHoraProgramada""")
    List<Toma> buscarPorEstadoDesde(@Param("usuarioId") Long usuarioId,
                                    @Param("estado") EstadoToma estado,
                                    @Param("desde") LocalDateTime desde,
                                    Pageable pageable);

    /** Tomas que ya "vencieron": las registradas o las pendientes cuya hora ya pasó. */
    @Query("""
            SELECT t FROM Toma t JOIN FETCH t.medicamento m
            WHERE m.receta.usuario.id = :usuarioId
              AND (t.estado <> :pendiente OR t.fechaHoraProgramada <= :ahora)""")
    List<Toma> buscarVencidas(@Param("usuarioId") Long usuarioId,
                              @Param("pendiente") EstadoToma pendiente,
                              @Param("ahora") LocalDateTime ahora);
}
