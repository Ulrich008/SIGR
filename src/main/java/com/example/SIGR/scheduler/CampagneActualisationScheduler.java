package com.example.SIGR.scheduler;

import com.example.SIGR.services.CampagneActualisationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Déclenchement semestriel des campagnes d'actualisation (INStaD n° 4) :
 * chaque matin, rappel au CMMR en début de semestre si la campagne n'est
 * pas lancée, relances J-7 / J-1 et alerte d'échéance des campagnes en cours.
 */
@Component
public class CampagneActualisationScheduler {

    private static final Logger logger = LoggerFactory.getLogger(CampagneActualisationScheduler.class);

    private final CampagneActualisationService service;

    public CampagneActualisationScheduler(CampagneActualisationService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 0 7 * * ?")
    public void rappels() {
        try {
            service.executerRappels(LocalDate.now());
        } catch (Exception e) {
            logger.error("Erreur lors des rappels de campagnes d'actualisation", e);
        }
    }
}
