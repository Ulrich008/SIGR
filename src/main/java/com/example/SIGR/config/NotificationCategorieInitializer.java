package com.example.SIGR.config;

import com.example.SIGR.entity.CategorieNotification;
import com.example.SIGR.entity.TypeNotification;
import com.example.SIGR.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Au démarrage : renseigne la catégorie (notification / alerte) des lignes
 * créées avant l'introduction de la colonne, d'après leur type.
 */
@Component
public class NotificationCategorieInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(NotificationCategorieInitializer.class);

    private final NotificationRepository repository;

    public NotificationCategorieInitializer(NotificationRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (CategorieNotification c : CategorieNotification.values()) {
            int n = repository.renseignerCategorie(c,
                    Arrays.stream(TypeNotification.values()).filter(t -> t.getCategorie() == c).toList());
            if (n > 0) log.info("{} message(s) classé(s) en {}", n, c);
        }
    }
}
