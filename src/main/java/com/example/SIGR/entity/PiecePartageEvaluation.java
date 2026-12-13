package com.example.SIGR.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * Pièce justificative jointe au partage d'une évaluation (contrat
 * d'assurance, convention, courrier…). Stockée en base (bytea), comme les
 * preuves d'indicateurs : le déploiement n'offre pas de disque persistant.
 *
 * Le contenu n'est jamais chargé pour les listes : voir
 * PiecePartageEvaluationRepository.listerMetadonnees().
 */
@Entity
@Table(name = "piece_partage_evaluation")
public class PiecePartageEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_piece", length = 50)
    private String id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "id_partage", nullable = false)
    private PartageEvaluation partage;

    @Column(name = "nom_fichier", length = 255, nullable = false)
    private String nomFichier;

    @Column(name = "type_mime", length = 150, nullable = false)
    private String typeMime;

    @Column(name = "taille", nullable = false)
    private Long taille;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "contenu", nullable = false, columnDefinition = "bytea")
    private byte[] contenu;

    @Column(name = "date_depot", nullable = false)
    private LocalDateTime dateDepot;

    @Column(name = "depose_par", length = 50)
    private String deposePar;

    public String getId() { return id; }
    public PartageEvaluation getPartage() { return partage; }
    public PiecePartageEvaluation setPartage(PartageEvaluation v) { this.partage = v; return this; }
    public String getNomFichier() { return nomFichier; }
    public PiecePartageEvaluation setNomFichier(String v) { this.nomFichier = v; return this; }
    public String getTypeMime() { return typeMime; }
    public PiecePartageEvaluation setTypeMime(String v) { this.typeMime = v; return this; }
    public Long getTaille() { return taille; }
    public PiecePartageEvaluation setTaille(Long v) { this.taille = v; return this; }
    public byte[] getContenu() { return contenu; }
    public PiecePartageEvaluation setContenu(byte[] v) { this.contenu = v; return this; }
    public LocalDateTime getDateDepot() { return dateDepot; }
    public PiecePartageEvaluation setDateDepot(LocalDateTime v) { this.dateDepot = v; return this; }
    public String getDeposePar() { return deposePar; }
    public PiecePartageEvaluation setDeposePar(String v) { this.deposePar = v; return this; }
}
