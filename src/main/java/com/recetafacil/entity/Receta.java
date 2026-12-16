package com.recetafacil.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "receta")
@Getter
@Setter
@NoArgsConstructor
public class Receta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    private String medico;

    private String paciente;

    @Column(name = "fecha_receta")
    private LocalDate fechaReceta;

    @Column(name = "imagen_path")
    private String imagenPath;

    @Column(name = "respuesta_ia", columnDefinition = "TEXT")
    private String respuestaIa;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @OneToMany(mappedBy = "receta", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Medicamento> medicamentos = new ArrayList<>();

    @PrePersist
    void prePersist() {
        fechaCreacion = LocalDateTime.now();
    }

    public void agregarMedicamento(Medicamento medicamento) {
        medicamento.setReceta(this);
        medicamentos.add(medicamento);
    }
}
