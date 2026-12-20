package com.example.SIGR.exception;

import java.util.List;
import java.util.Map;

/**
 * Le NPI saisi appartient déjà à un agent actif d'un AUTRE ministère : la
 * création est suspendue tant que l'utilisateur n'a pas choisi de cumuler
 * les deux affectations ou de mettre fin à l'ancienne (HTTP 409).
 */
public class NpiExistantException extends RuntimeException {

    private final List<Map<String, String>> affectations;

    public NpiExistantException(String message, List<Map<String, String>> affectations) {
        super(message);
        this.affectations = affectations;
    }

    public List<Map<String, String>> getAffectations() {
        return affectations;
    }
}
