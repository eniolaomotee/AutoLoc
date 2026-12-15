package fr.ece.autoloc.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ContratPaiementAssociationTests {

    @Autowired
    private TestEntityManager entityManager;

    private Long idContrat;

    @BeforeEach
    void persistContratWithTwoPaiements() {
        Agence agence = new Agence();
        agence.setNom("AutoLoc Paris");
        agence.setVille("Paris");
        agence.setAdresse("10 rue Sextius Michel");
        entityManager.persist(agence);

        Vehicule vehicule = new Vehicule();
        vehicule.setImmatriculation("TEST-123-AA");
        vehicule.setMarque("Peugeot");
        vehicule.setModele("208");
        vehicule.setCategorie(CategorieVehicule.CITADINE);
        vehicule.setTarifJournalier(new BigDecimal("45.00"));
        vehicule.setStatut(StatutVehicule.LOUE);
        vehicule.setAgence(agence);
        entityManager.persist(vehicule);

        Client client = new Client();
        client.setNom("Martin");
        client.setPrenom("Lea");
        client.setEmail("lea.martin@test.example");
        client.setNumPermis("TEST-PERMIS-001");
        client.setDateInscription(LocalDate.of(2026, 12, 1));
        entityManager.persist(client);

        Reservation reservation = new Reservation();
        reservation.setDateDebut(LocalDate.of(2026, 12, 10));
        reservation.setDateFin(LocalDate.of(2026, 12, 14));
        reservation.setStatut(StatutReservation.CONFIRMEE);
        reservation.setClient(client);
        reservation.setVehicule(vehicule);
        entityManager.persist(reservation);

        Contrat contrat = new Contrat();
        contrat.setDateSignature(LocalDate.of(2026, 12, 10));
        contrat.setMontantTotal(new BigDecimal("180.00"));
        contrat.setValide(true);
        contrat.setReservation(reservation);
        contrat.addPaiement(newPaiement("80.00", ModePaiement.CARTE));
        contrat.addPaiement(newPaiement("100.00", ModePaiement.VIREMENT));

        idContrat = entityManager.persistAndGetId(contrat, Long.class);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void persistingContratCascadesToItsPaiements() {
        Contrat contrat = entityManager.find(Contrat.class, idContrat);

        assertThat(contrat.getPaiements())
                .hasSize(2)
                .allSatisfy(paiement -> assertThat(paiement.getContrat()).isSameAs(contrat));
    }

    @Test
    void removingPaiementFromContratDeletesTheOrphan() {
        Contrat contrat = entityManager.find(Contrat.class, idContrat);
        Paiement orphan = contrat.getPaiements().get(0);

        contrat.removePaiement(orphan);
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.find(Paiement.class, orphan.getIdPaiement())).isNull();
        assertThat(entityManager.find(Contrat.class, idContrat).getPaiements()).hasSize(1);
    }

    @Test
    void removingContratDeletesItsPaiements() {
        Contrat contrat = entityManager.find(Contrat.class, idContrat);
        Long idPaiement = contrat.getPaiements().get(0).getIdPaiement();

        entityManager.remove(contrat);
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.find(Contrat.class, idContrat)).isNull();
        assertThat(entityManager.find(Paiement.class, idPaiement)).isNull();
    }

    private Paiement newPaiement(String montant, ModePaiement modePaiement) {
        Paiement paiement = new Paiement();
        paiement.setMontant(new BigDecimal(montant));
        paiement.setDatePaiement(LocalDate.of(2026, 12, 10));
        paiement.setModePaiement(modePaiement);
        return paiement;
    }
}
