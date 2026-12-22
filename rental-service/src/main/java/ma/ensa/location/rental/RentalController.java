package ma.ensa.location.rental;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ma.ensa.location.common.Services;
import ma.ensa.location.common.error.*;

@Entity
class Contract {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(unique=true) public Long reservationId;
    public long vehicleId;
    public String vehicle,customer,status,conditionNote,extraDriver;
    public LocalDate departure,dueDate,returned;
    public int startKm,startFuel,endKm,endFuel;
    public BigDecimal deposit,price,total,damageFee,fuelFee,lateFee;
}
interface Contracts extends JpaRepository<Contract,Long> {
    List<Contract> findByStatusIn(Collection<String> states);
}

@RestController
@org.springframework.scheduling.annotation.EnableScheduling
class RentalController {
    private final Contracts contracts;
    private final Services services;
    RentalController(Contracts contracts,Services services) { this.contracts=contracts; this.services=services; }

    record Reservation(long id,long vehicleId,long clientId,String customer,String vehicle,String status,
                       BigDecimal price,BigDecimal total,LocalDate startDate,LocalDate endDate) {}
    record Driver(String name,LocalDate birthDate,LocalDate licenceExpiry,LocalDate identityExpiry,boolean active) {}
    record Start(@Positive long reservationId,@PositiveOrZero int km,@Min(0) @Max(100) int fuel,
                 @NotNull @PositiveOrZero @Digits(integer=9,fraction=2) BigDecimal deposit,Long extraClientId) {}
    record Finish(@PositiveOrZero int km,@Min(0) @Max(100) int fuel,
                  @NotNull @PositiveOrZero @Digits(integer=8,fraction=2) BigDecimal damageFee,
                  @NotNull @PositiveOrZero @Digits(integer=8,fraction=2) BigDecimal fuelFee,
                  @NotBlank @Size(max=250) String conditionNote) {}

    @GetMapping("/api/contracts")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    List<Contract> list() { return contracts.findAll(); }

    @GetMapping("/internal/contracts/{id}")
    Contract get(@PathVariable long id) {
        return contracts.findById(id).orElseThrow(()->new ResourceNotFoundException("Contrat inconnu"));
    }

    @PostMapping("/api/contracts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    synchronized Contract start(@Valid @RequestBody Start f) {
        var b=services.get("reservation","reservations/"+f.reservationId(),Reservation.class);
        var today=LocalDate.now();
        if (!"CONFIRMED".equals(b.status()) || today.isBefore(b.startDate()) || !today.isBefore(b.endDate()))
            throw new ConflictException("Le départ doit avoir lieu pendant la période réservée");
        Contract c=new Contract();
        if (f.extraClientId()!=null) {
            var d=services.get("client","clients/"+f.extraClientId(),Driver.class);
            if (f.extraClientId()==b.clientId() || !d.active() || d.birthDate().plusYears(21).isAfter(today)
                || d.licenceExpiry().isBefore(b.endDate()) || d.identityExpiry().isBefore(b.endDate()))
                throw new BusinessRuleException("Conducteur additionnel non admissible");
            c.extraDriver=d.name();
        }
        c.reservationId=b.id(); c.vehicleId=b.vehicleId(); c.customer=b.customer(); c.vehicle=b.vehicle();
        c.startKm=f.km(); c.startFuel=f.fuel(); c.deposit=f.deposit(); c.total=b.total(); c.price=b.price();
        c.departure=today; c.dueDate=b.endDate(); c.status="PENDING";
        contracts.saveAndFlush(c);
        try {
            var command=Map.of("contractId",c.id,"action","START","km",c.startKm);
            services.post("reservation","reservations/"+c.reservationId,command);
            services.post("vehicle","vehicles/"+c.vehicleId,command);
            c.status="ACTIVE";
            return contracts.saveAndFlush(c);
        } catch (RuntimeException e) {
            c.status="PENDING";
            try { synchronize(c); } catch (RuntimeException retry) { e.addSuppressed(retry); }
            throw e;
        }
    }

    @PostMapping("/api/contracts/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    synchronized Contract finish(@PathVariable long id,@Valid @RequestBody Finish f) {
        var c=get(id);
        if (!"ACTIVE".equals(c.status)) throw new ConflictException("Contrat déjà clôturé ou inactif");
        if (f.km()<c.startKm) throw new BusinessRuleException("Kilométrage inférieur au départ");
        c.returned=LocalDate.now(); c.endKm=f.km(); c.endFuel=f.fuel();
        c.damageFee=f.damageFee(); c.fuelFee=f.fuelFee(); c.conditionNote=f.conditionNote();
        long late=Math.max(0,c.returned.toEpochDay()-c.dueDate.toEpochDay());
        c.lateFee=c.price.multiply(BigDecimal.valueOf(late)).multiply(new BigDecimal("1.5"))
            .setScale(2,java.math.RoundingMode.HALF_UP);
        c.total=c.total.add(c.damageFee).add(c.fuelFee).add(c.lateFee);
        c.status="RETURNING";
        contracts.saveAndFlush(c);
        try { synchronize(c); } catch (RuntimeException ex) { return get(id); }
        return c;
    }

    // Le contrat persiste avant les appels distants. Chaque transition est rejouable par identifiant.
    private void synchronize(Contract c) {
        boolean returned="RETURNING".equals(c.status);
        var command=Map.of("contractId",c.id,"action",returned?"RETURN":"UNDO","km",c.endKm);
        services.post("vehicle","vehicles/"+c.vehicleId,command);
        services.post("reservation","reservations/"+c.reservationId,command);
        c.status=returned?"CLOSED":"CANCELLED";
        if (!returned) c.reservationId=null;
        contracts.saveAndFlush(c);
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=30000)
    public synchronized void recover() {
        for (var c:contracts.findByStatusIn(List.of("PENDING","RETURNING"))) {
            try { synchronize(c); }
            catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn("Contrat {} en attente de synchronisation",c.id);
            }
        }
    }

    @PostMapping("/internal/contracts/{id}/paid")
    synchronized void paid(@PathVariable long id) {
        var c=get(id);
        if ("CLOSED".equals(c.status)) { c.status="PAID"; contracts.saveAndFlush(c); }
    }
}
