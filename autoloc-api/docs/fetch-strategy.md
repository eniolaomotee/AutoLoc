# Fetch and cascade strategy

This document records the association choices made in the AutoLoc domain model and the reason for each one.
The Java identifiers stay in French (`Contrat`, `Paiement`, `Agence`...) to remain consistent with the rest of the project. The English names used in the workshop are given in brackets.

## Guided association: Contrat and Paiement (Contract and Payment)

### Step 1: unidirectional, Paiement to Contrat

`Paiement` holds the owning side:

```java
@ManyToOne(fetch = FetchType.LAZY, optional = false)
private Contrat contrat;
```

- Hibernate generated the foreign-key column `contrat_id_contrat` in the `paiement` table. The name is the property name (`contrat`) followed by the referenced identifier column (`id_contrat`).
- With only this mapping, a payment can reach its contract through `paiement.getContrat()`, because the `paiement` row stores the foreign key. A contract has no field that refers to payments, so the object model offers no navigation from `Contrat` to `Paiement`. The only way to get there would be a query on the `paiement` table.
- `optional = false` makes the column `NOT NULL`: a payment cannot exist without a contract.

### Step 2: bidirectional with `mappedBy`

`Contrat` declares the inverse side:

```java
@OneToMany(mappedBy = "contrat", fetch = FetchType.LAZY)
private List<Paiement> paiements = new ArrayList<>();
```

`mappedBy = "contrat"` matches the field name in `Paiement`. After restarting, no join table and no extra column were created. The `contrat` table is unchanged, and the single foreign key stays in `paiement`. Without `mappedBy`, Hibernate would treat the collection as a second, independent association and create a `contrat_paiements` join table.

### Step 3: cascade and orphan removal

```java
@OneToMany(mappedBy = "contrat", cascade = CascadeType.ALL, orphanRemoval = true,
        fetch = FetchType.LAZY)
private List<Paiement> paiements = new ArrayList<>();
```

A payment has no life of its own outside its contract (composition), so every operation on the contract is propagated to its payments:

- Saving a contract saves the payments attached to it.
- Deleting a contract deletes its payments.
- Removing a payment from the `paiements` list deletes that row (`orphanRemoval`).

Both sides must be kept in sync, so `Contrat` exposes `addPaiement` and `removePaiement`, which update the list and call `paiement.setContrat(...)`.
These three behaviours are checked by `ContratPaiementAssociationTests`.

### Step 4: LAZY compared with EAGER

The same read, `entityManager.find(Contrat.class, id)`, was run with each setting.

With `FetchType.LAZY`, loading the contract reads only the `contrat` table:

```sql
select c1_0.id_contrat, c1_0.date_signature, c1_0.montant_total,
       c1_0.reservation_id_reservation, c1_0.valide
from contrat c1_0
where c1_0.id_contrat=?
```

A second query on `paiement` runs later, and only when `getPaiements()` is actually used:

```sql
select p1_0.contrat_id_contrat, p1_0.id_paiement, p1_0.date_paiement,
       p1_0.mode_paiement, p1_0.montant
from paiement p1_0
where p1_0.contrat_id_contrat=?
```

With `FetchType.EAGER`, every load of a contract joins the payments, whether they are needed or not:

```sql
select c1_0.id_contrat, ..., p1_0.id_paiement, p1_0.date_paiement,
       p1_0.mode_paiement, p1_0.montant
from contrat c1_0
left join paiement p1_0 on c1_0.id_contrat=p1_0.contrat_id_contrat
where c1_0.id_contrat=?
```

The final configuration is `LAZY`. Contract reads stay light, and when the payments are needed outside a transaction the right tool is an explicit fetch query (`join fetch`) or a DTO projection. Accessing the lazy collection after the persistence context is closed would throw `LazyInitializationException`.

## All associations

The UML class diagram of the model is in `uml-class-diagram.png`.

| Association | Mapping and owning side | Fetch | Cascade | Justification |
|---|---|---|---|---|
| Contrat to Paiement (Contract to Payment) | `@OneToMany` / `@ManyToOne`, `Paiement` owns the FK `contrat_id_contrat` | LAZY | ALL + orphanRemoval | Composition. Payments depend on their contract and are removed with it. Lazy because listing contracts rarely needs the payments. |
| Agence to Vehicule (Agency to Vehicle) | `@OneToMany` / `@ManyToOne`, `Vehicule` owns the FK `agence_id_agence` | LAZY | None | A vehicle is an asset with its own lifecycle. It must survive the removal of an agency and can be moved to another one. An agency can hold many vehicles, so the collection is loaded only on demand. |
| Agence to Employe (Agency to Employee) | `@OneToMany` / `@ManyToOne`, `Employe` owns the FK `agence_id_agence` | LAZY | None | Employees are managed on their own (hiring, transfer). Deleting an agency must not silently delete staff records. |
| Vehicule and Equipement (Vehicle and Equipment) | `@ManyToMany`, `Vehicule` owns the join table `vehicule_equipement`, `Equipement` is the inverse side | LAZY | None | An equipment item (GPS, child seat) is shared by many vehicles, so no operation on one vehicle may be propagated to it. A `Set` is used because a vehicle has a given equipment at most once, and Hibernate handles removals from a `Set` join table more efficiently than from a `List`. |
| Client to Reservation (Customer to Reservation) | `@OneToMany` / `@ManyToOne`, `Reservation` owns the FK `client_id_client` | LAZY | PERSIST | A new client can be saved together with a first reservation in one operation. Removal is not cascaded: reservations are business history and must not vanish with a client record. |
| Reservation to Vehicule (Reservation to Vehicle) | `@ManyToOne` only (unidirectional), `Reservation` owns the FK `vehicule_id_vehicule` | LAZY | None | The vehicle exists before and after the reservation. The default for `@ManyToOne` is EAGER, so LAZY is set explicitly to avoid loading the vehicle, then its agency, on every reservation read. |
| Reservation and Contrat (Reservation and Contract) | `@OneToOne`, `Contrat` owns the FK `reservation_id_reservation` (unique), `Reservation` is the inverse side | LAZY | ALL on the `Reservation` side | A contract only exists for its reservation (1 to 0..1), so saving or deleting the reservation applies to its contract. The FK sits in `contrat` because the contract is the optional end. |
| Vehicule to Maintenance (Vehicle to Maintenance) | `@OneToMany` / `@ManyToOne`, `Maintenance` owns the FK `vehicule_id_vehicule` | LAZY | PERSIST | A maintenance entry can be saved along with its vehicle. Removal is not cascaded so the maintenance history is not lost by accident. |

## Notes

- Every `@ManyToOne` and `@OneToOne` is declared `LAZY` explicitly, because the JPA default for these two is `EAGER`. Collections (`@OneToMany`, `@ManyToMany`) are `LAZY` by default; it is written out anyway so the choice is visible.
- `optional = false` is set on every owning side whose multiplicity is 1, which produces `NOT NULL` foreign keys.
- On the inverse side of the one-to-one (`Reservation.contrat`), Hibernate cannot always honour `LAZY` without bytecode enhancement, because it has to query `contrat` to know whether a contract exists. The owning side (`Contrat.reservation`) is lazy as expected.
- Entities use `@Getter` and `@Setter` rather than `@Data`. With bidirectional associations, a generated `toString`, `equals` or `hashCode` would walk from one side to the other and back without end.

## Generated schema

Foreign keys created by Hibernate (`ddl-auto=update`), checked in MySQL:

| Table | Foreign-key column | References |
|---|---|---|
| `paiement` | `contrat_id_contrat` | `contrat` |
| `contrat` | `reservation_id_reservation` (unique) | `reservation` |
| `vehicule` | `agence_id_agence` | `agence` |
| `employe` | `agence_id_agence` | `agence` |
| `reservation` | `client_id_client` | `client` |
| `reservation` | `vehicule_id_vehicule` | `vehicule` |
| `maintenance` | `vehicule_id_vehicule` | `vehicule` |
| `vehicule_equipement` (join table) | `vehicules_id_vehicule`, `equipements_id_equipement` | `vehicule`, `equipement` |
