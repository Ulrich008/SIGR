package com.example.SIGR.repository;

import com.example.SIGR.entity.Notification;
import com.example.SIGR.entity.TypeNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, String> {

    List<Notification> findByDestinataire_MatriculeOrderByDateAlerteDesc(String matricule);

    /** Super admin : messages de tous les agents d'un ministère */
    List<Notification> findByDestinataire_Ministere_CodeOrderByDateAlerteDesc(String codeMinistere);

    List<Notification> findByDestinataire_Ministere_CodeAndCategorieOrderByDateAlerteDesc(
            String codeMinistere, com.example.SIGR.entity.CategorieNotification categorie);

    long countByDestinataire_MatriculeAndLuFalse(String matricule);

    // Notifications et alertes : deux listes et deux compteurs distincts
    List<Notification> findByDestinataire_MatriculeAndCategorieOrderByDateAlerteDesc(
            String matricule, com.example.SIGR.entity.CategorieNotification categorie);

    long countByDestinataire_MatriculeAndLuFalseAndCategorie(
            String matricule, com.example.SIGR.entity.CategorieNotification categorie);

    List<Notification> findByDestinataire_MatriculeAndLuFalseAndCategorie(
            String matricule, com.example.SIGR.entity.CategorieNotification categorie);

    /** Renseigne la catégorie des lignes antérieures à sa création (voir NotificationCategorieInitializer) */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Query("UPDATE Notification n SET n.categorie = :categorie WHERE n.categorie IS NULL AND n.type IN :types")
    int renseignerCategorie(
            @org.springframework.data.repository.query.Param("categorie") com.example.SIGR.entity.CategorieNotification categorie,
            @org.springframework.data.repository.query.Param("types") java.util.Collection<TypeNotification> types);

    Optional<Notification> findByIdAndDestinataire_Matricule(String id, String matricule);

    /**
     * Évite de recréer une notification en double pour le même agent tant
     * que la précédente (identique par type + élément concerné) n'a pas
     * été lue : le sweep planifié (voir AlerteScheduler) tourne toutes les
     * heures, sans cette vérification chaque exécution dupliquerait les
     * alertes non résolues.
     */
    boolean existsByDestinataire_MatriculeAndTypeAndCodeElementAndLuFalse(
            String matriculeDestinataire,
            TypeNotification type,
            String codeElement
    );

    List<Notification> findByDestinataire_MatriculeAndLuFalse(String matricule);

    /**
     * Marque comme lues les notifications non lues d'un élément pour les
     * types donnés (ex. « en attente de validation » d'un risque qui vient
     * d'être traité) : elles ne correspondent plus à une action à faire.
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Query("""
            UPDATE Notification n
            SET n.lu = true, n.dateLecture = :maintenant
            WHERE n.codeElement = :codeElement
              AND n.type IN :types
              AND n.lu = false
            """)
    int marquerLuesParElementEtTypes(
            @org.springframework.data.repository.query.Param("codeElement") String codeElement,
            @org.springframework.data.repository.query.Param("types") java.util.Collection<TypeNotification> types,
            @org.springframework.data.repository.query.Param("maintenant") java.time.LocalDateTime maintenant
    );

    /**
     * Purge les notifications d'un agent avant sa suppression : la colonne
     * matricule_destinataire est NOT NULL sans ON DELETE CASCADE, donc
     * supprimer un agent ayant déjà reçu une notification serait sinon
     * toujours rejeté par la contrainte de clé étrangère.
     */
    void deleteByDestinataire_Matricule(String matricule);

    /** DGI : une notification de ce type a-t-elle déjà été émise (lue ou non) depuis cette date ? */
    boolean existsByDestinataire_MatriculeAndTypeAndCodeElementAndDateAlerteAfter(
            String matricule, com.example.SIGR.entity.TypeNotification type, String codeElement,
            java.time.LocalDateTime depuis);

    long countByDestinataire_MatriculeAndTypeAndCodeElement(
            String matricule, com.example.SIGR.entity.TypeNotification type, String codeElement);
}
