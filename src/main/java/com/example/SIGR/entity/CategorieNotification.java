package com.example.SIGR.entity;

/**
 * Deux concepts distincts :
 * - NOTIFICATION : information sur une action faite par quelqu'un et qui
 *   concerne le destinataire (transmission, avis, décision, lancement...).
 * - ALERTE : une action attendue du destinataire n'est pas faite, ou un
 *   élément du système a besoin d'une intervention, depuis plus du délai
 *   d'alerte (72 h par défaut, paramètre ALERTE_DELAI_HEURES).
 */
public enum CategorieNotification {
    NOTIFICATION,
    ALERTE
}
