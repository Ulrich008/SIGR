package com.example.SIGR.entity;

/**
 * Mode de calcul des scores de maîtrise (prévention / protection) d'un
 * risque à partir de ses bonnes pratiques mises en œuvre (observation
 * IGF 1.2) :
 * - LINEAIRE : toutes les bonnes pratiques d'une catégorie ont le même
 *   poids — round(nb mises en œuvre × 3 / nb total), plafonné à 3.
 * - PONDERE : chaque bonne pratique a un poids (en %), la somme des poids
 *   d'une catégorie valant 100 — round(Σ poids mises en œuvre × 3 / 100).
 */
public enum ModeCalculMaitrise {
    LINEAIRE,
    PONDERE
}
