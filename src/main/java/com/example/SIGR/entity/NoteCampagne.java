package com.example.SIGR.entity;

import jakarta.persistence.*;

/**
 * Note du SGM, élément déclencheur d'une campagne d'actualisation.
 * Stockée à part pour ne pas charger le fichier avec chaque campagne.
 */
@Entity
@Table(name = "campagne_note")
public class NoteCampagne {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_note", updatable = false, nullable = false)
    private String id;

    @Column(name = "contenu", nullable = false, columnDefinition = "bytea")
    private byte[] contenu;

    public String getId() { return id; }

    public byte[] getContenu() { return contenu; }

    public NoteCampagne setContenu(byte[] contenu) {
        this.contenu = contenu;
        return this;
    }
}
