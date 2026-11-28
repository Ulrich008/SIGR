package com.example.SIGR.dto.request;

/** DGI : création / modification d'une catégorie de risques */
public class CategorieRisqueRequest {
    public String code;
    public String libelle;
    public String description;
    public Boolean actif;
    /** Super administrateur uniquement : null = catégorie commune */
    public String codeMinistere;
    public String codeUniteSuivi;
}
