package com.example.SIGR.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * Image rattachée à un élément du référentiel : logo d'un ministère ou
 * photo d'un agent (graphe de l'organisation du tableau de bord).
 *
 * Table séparée pour ne jamais charger les images avec les listes de
 * ministères ou d'agents ; stockage en base (bytea), le déploiement
 * n'offrant pas de disque persistant. Les images sont réduites à l'envoi.
 */
@Entity
@Table(name = "image_referentiel",
       uniqueConstraints = @UniqueConstraint(name = "uk_image_type_cle", columnNames = {"type_image", "cle"}))
public class ImageReferentiel {

    public enum Type { LOGO_MINISTERE, PHOTO_AGENT }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_image", length = 50)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_image", length = 30, nullable = false)
    private Type type;

    /** Code du ministère ou matricule de l'agent */
    @Column(name = "cle", length = 100, nullable = false)
    private String cle;

    @Column(name = "type_mime", length = 50, nullable = false)
    private String typeMime;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "contenu", nullable = false, columnDefinition = "bytea")
    private byte[] contenu;

    @Column(name = "modifie_le", nullable = false)
    private LocalDateTime modifieLe;

    @Column(name = "modifie_par", length = 50)
    private String modifiePar;

    public String getId() { return id; }
    public Type getType() { return type; }
    public ImageReferentiel setType(Type type) { this.type = type; return this; }
    public String getCle() { return cle; }
    public ImageReferentiel setCle(String cle) { this.cle = cle; return this; }
    public String getTypeMime() { return typeMime; }
    public ImageReferentiel setTypeMime(String typeMime) { this.typeMime = typeMime; return this; }
    public byte[] getContenu() { return contenu; }
    public ImageReferentiel setContenu(byte[] contenu) { this.contenu = contenu; return this; }
    public LocalDateTime getModifieLe() { return modifieLe; }
    public ImageReferentiel setModifieLe(LocalDateTime modifieLe) { this.modifieLe = modifieLe; return this; }
    public String getModifiePar() { return modifiePar; }
    public ImageReferentiel setModifiePar(String modifiePar) { this.modifiePar = modifiePar; return this; }
}
