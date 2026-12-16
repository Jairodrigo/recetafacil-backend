package com.recetafacil.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "medicamento")
@Getter
@Setter
@NoArgsConstructor
public class Medicamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receta_id")
    private Receta receta;

    @Column(nullable = false)
    private String nombre;

    private String dosis;

    @Column(name = "frecuencia_horas", nullable = false)
    private Integer frecuenciaHoras;

    @Column(name = "duracion_dias", nullable = false)
    private Integer duracionDias;

    @Column(length = 500)
    private String indicaciones;

    @Column(name = "hora_inicio", nullable = false)
    private LocalDateTime horaInicio;

    @Column(nullable = false)
    private boolean activo = true;

    @OneToMany(mappedBy = "medicamento", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Toma> tomas = new ArrayList<>();

    public void agregarToma(Toma toma) {
        toma.setMedicamento(this);
        tomas.add(toma);
    }
}
