package com.example.SIGR.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * Pièce justificative (preuve) de la mise en œuvre d'une action de
 * mitigation, téléversée depuis la fenêtre d'un indicateur de performance
 * (observation IGF 1.4). Le fichier est stocké en base (bytea) : le
 * déploiement Dokku n'offre pas de disque persistant.
 *
 * Le contenu n'est jamais chargé pour les listes : voir
 * PreuveIndicateurRepository.listerMetadonnees().
 */
@Entity
@Table(name = "preuve_indicateur")
public class PreuveIndicateur {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id_preuve", length = 50)
    private String id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "id_indicateur", nullable = false)
    private IndicateurPerformance indicateur;

    @Column(name = "nom_fichier", length = 255, nullable = false)
    private String nomFichier;

    @Column(name = "type_mime", length = 150, nullable = false)
    private String typeMime;

    @Column(name = "taille", nullable = false)
    private Long taille;

    @Column(name = "description", length = 500)
    private String description;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "contenu", nullable = false, columnDefinition = "bytea")
    private byte[] contenu;

    @Column(name = "date_depot", nullable = false)
    private LocalDateTime dateDepot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "depose_par", referencedColumnName = "matricule_agent")
    private Agent deposePar;

    public String getId() { return id; }
    public PreuveIndicateur setId(String id) { this.id = id; return this; }

    public IndicateurPerformance getIndicateur() { return indicateur; }
    public PreuveIndicateur setIndicateur(IndicateurPerformance indicateur) { this.indicateur = indicateur; return this; }

    public String getNomFichier() { return nomFichier; }
    public PreuveIndicateur setNomFichier(String nomFichier) { this.nomFichier = nomFichier; return this; }

    public String getTypeMime() { return typeMime; }
    public PreuveIndicateur setTypeMime(String typeMime) { this.typeMime = typeMime; return this; }

    public Long getTaille() { return taille; }
    public PreuveIndicateur setTaille(Long taille) { this.taille = taille; return this; }

    public String getDescription() { return description; }
    public PreuveIndicateur setDescription(String description) { this.description = description; return this; }

    public byte[] getContenu() { return contenu; }
    public PreuveIndicateur setContenu(byte[] contenu) { this.contenu = contenu; return this; }

    public LocalDateTime getDateDepot() { return dateDepot; }
    public PreuveIndicateur setDateDepot(LocalDateTime dateDepot) { this.dateDepot = dateDepot; return this; }

    public Agent getDeposePar() { return deposePar; }
    public PreuveIndicateur setDeposePar(Agent deposePar) { this.deposePar = deposePar; return this; }
}
