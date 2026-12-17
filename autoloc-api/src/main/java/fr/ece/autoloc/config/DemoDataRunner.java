package fr.ece.autoloc.config;

import fr.ece.autoloc.domain.Agence;
import fr.ece.autoloc.domain.CategorieVehicule;
import fr.ece.autoloc.domain.StatutVehicule;
import fr.ece.autoloc.domain.Vehicule;
import fr.ece.autoloc.repository.AgenceRepository;
import fr.ece.autoloc.repository.VehiculeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Inserts a demo agency and three demo vehicles at startup.
 * Active only with the "dev" profile, and only when the vehicule table is empty.
 */
@Component
@Profile("dev")
@RequiredArgsConstructor
@Slf4j
public class DemoDataRunner implements CommandLineRunner {

    private final AgenceRepository agenceRepository;
    private final VehiculeRepository vehiculeRepository;

    @Override
    @Transactional
    public void run(String... args) {
        if (vehiculeRepository.count() > 0) {
            log.info("Demo data skipped: the vehicule table already contains data");
            return;
        }

        Agence agence = new Agence();
        agence.setNom("AutoLoc Paris Centre");
        agence.setVille("Paris");
        agence.setAdresse("10 rue de Rivoli, 75004 Paris");
        agence.setTelephone("0140000000");
        agenceRepository.save(agence);

        vehiculeRepository.saveAll(List.of(
                vehicule("AA-123-AA", "Renault", "Clio", CategorieVehicule.CITADINE, "39.90", agence),
                vehicule("BB-456-BB", "Peugeot", "508", CategorieVehicule.BERLINE, "64.50", agence),
                vehicule("CC-789-CC", "Dacia", "Duster", CategorieVehicule.SUV, "55.00", agence)));

        log.info("Demo data inserted: 1 agency and {} vehicles", vehiculeRepository.count());
    }

    private Vehicule vehicule(String immatriculation, String marque, String modele,
                              CategorieVehicule categorie, String tarifJournalier, Agence agence) {
        Vehicule vehicule = new Vehicule();
        vehicule.setImmatriculation(immatriculation);
        vehicule.setMarque(marque);
        vehicule.setModele(modele);
        vehicule.setCategorie(categorie);
        vehicule.setTarifJournalier(new BigDecimal(tarifJournalier));
        vehicule.setStatut(StatutVehicule.DISPONIBLE);
        vehicule.setAgence(agence);
        return vehicule;
    }
}
