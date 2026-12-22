package ma.ensa.location.reservation;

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
class Booking {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    public long clientId,accountId,vehicleId;
    public String customer,vehicle,status;
    public LocalDate startDate,endDate;
    public BigDecimal price,total;
    public Long contractId;
}
interface Bookings extends JpaRepository<Booking,Long> {
    List<Booking> findByAccountId(long accountId);
    List<Booking> findByStatusIn(Collection<String> status);
}

@RestController
class ReservationController {
    private final Bookings bookings;
    private final Services services;
    ReservationController(Bookings bookings,Services services) { this.bookings=bookings; this.services=services; }

    @org.springframework.context.annotation.Bean
    @org.springframework.context.annotation.Profile("!local")
    org.springframework.boot.ApplicationRunner guardCalendar(org.springframework.jdbc.core.JdbcTemplate db) {
        return args -> {
            String product=db.execute((org.springframework.jdbc.core.ConnectionCallback<String>)
                connection->connection.getMetaData().getDatabaseProductName());
            if (!"PostgreSQL".equals(product)) return;
            db.execute("CREATE EXTENSION IF NOT EXISTS btree_gist");
            db.execute("""
                DO $$
                BEGIN
                    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='booking_period'
                                   AND conrelid='booking'::regclass) THEN
                        ALTER TABLE booking ADD CONSTRAINT booking_period EXCLUDE USING gist
                            (vehicle_id WITH =, daterange(start_date,end_date,'[)') WITH &&)
                            WHERE (status IN ('CONFIRMED','ACTIVE'));
                    END IF;
                END $$;
                """);
        };
    }

    record Customer(long id,long accountId,String name,LocalDate birthDate,LocalDate licenceExpiry,
                    LocalDate identityExpiry,boolean active) {}
    record Vehicle(long id,String brand,String model,BigDecimal price,String status,boolean utility,
                   LocalDate registration,LocalDate inspection,LocalDate insurance) {}
    record Form(Long clientId,@NotNull @Positive Long vehicleId,@NotNull LocalDate startDate,@NotNull LocalDate endDate) {}
    record Transition(long contractId,String action) {}

    private void dates(LocalDate start,LocalDate end) {
        if (start.isBefore(LocalDate.now()) || !end.isAfter(start))
            throw new BusinessRuleException("Choisissez une période future d’au moins une journée");
    }
    private boolean free(Vehicle v,LocalDate start,LocalDate end,List<Booking> busy,Long ignore) {
        if (!List.of("AVAILABLE","RENTED").contains(v.status()) ||
            v.registration().plusYears(v.utility()?7:5).isBefore(end) ||
            v.inspection().isBefore(end) || v.insurance().isBefore(end)) return false;
        return busy.stream().noneMatch(b->b.vehicleId==v.id() && !b.id.equals(ignore) &&
            ((b.startDate.isBefore(end) && start.isBefore(b.endDate)) ||
             ("ACTIVE".equals(b.status) && !b.endDate.isAfter(LocalDate.now()))));
    }
    private List<Booking> busy() { return bookings.findByStatusIn(List.of("CONFIRMED","ACTIVE")); }

    @GetMapping("/api/availability")
    List<Long> availability(@RequestParam LocalDate startDate,@RequestParam LocalDate endDate) {
        dates(startDate,endDate);
        var fleet=services.get("vehicle","vehicles",Vehicle[].class);
        var busy=busy();
        return Arrays.stream(fleet).filter(v->free(v,startDate,endDate,busy,null)).map(Vehicle::id).toList();
    }

    @GetMapping("/api/reservations")
    List<Booking> list() {
        return Services.staff()?bookings.findAll():bookings.findByAccountId(Services.user());
    }
    private Booking find(long id) {
        return bookings.findById(id).orElseThrow(()->new ResourceNotFoundException("Réservation inconnue"));
    }
    @GetMapping("/api/reservations/{id}")
    Booking detail(@PathVariable long id) {
        Booking b=find(id);
        if (!Services.staff() && b.accountId!=Services.user()) throw new ResourceNotFoundException("Réservation inconnue");
        return b;
    }

    @PostMapping("/api/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    synchronized Booking create(@Valid @RequestBody Form f) { return save(new Booking(),f); }

    @PutMapping("/api/reservations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    synchronized Booking edit(@PathVariable long id,@Valid @RequestBody Form f) {
        var b=find(id);
        checkEditable(b);
        return save(b,f);
    }

    @DeleteMapping("/api/reservations/{id}")
    synchronized Booking cancel(@PathVariable long id) {
        var b=detail(id);
        checkEditable(b);
        b.status="CANCELLED";
        return bookings.save(b);
    }
    private void checkEditable(Booking b) {
        if (!"CONFIRMED".equals(b.status) || b.startDate.isBefore(LocalDate.now()))
            throw new ConflictException("Réservation déjà commencée ou annulée");
    }
    private Customer eligible(String path,LocalDate start,LocalDate end) {
        var c=services.get("client",path,Customer.class);
        services.get("auth","customers/"+c.accountId(),Map.class);
        if (!c.active() || c.birthDate().plusYears(21).isAfter(start) ||
            c.licenceExpiry().isBefore(end) || c.identityExpiry().isBefore(end))
            throw new BusinessRuleException("Vérifiez le dossier, l’âge minimum de 21 ans et la validité des documents");
        return c;
    }
    private Booking save(Booking b,Form f) {
        dates(f.startDate(),f.endDate());
        if (Services.staff() && f.clientId()==null) throw new BusinessRuleException("Sélectionnez un client");
        var c=eligible(Services.staff()?"clients/"+f.clientId():"accounts/"+Services.user(),f.startDate(),f.endDate());
        var v=services.get("vehicle","vehicles/"+f.vehicleId(),Vehicle.class);
        if (!free(v,f.startDate(),f.endDate(),busy(),b.id)) throw new ConflictException("Ce véhicule est indisponible pour cette période");
        b.clientId=c.id(); b.accountId=c.accountId(); b.customer=c.name();
        b.vehicleId=v.id(); b.vehicle=v.brand()+" "+v.model();
        b.startDate=f.startDate(); b.endDate=f.endDate(); b.status="CONFIRMED";
        b.price=v.price(); b.total=b.price.multiply(BigDecimal.valueOf(b.endDate.toEpochDay()-b.startDate.toEpochDay()));
        return bookings.saveAndFlush(b);
    }

    @GetMapping("/internal/reservations/{id}")
    Booking internal(@PathVariable long id) { return find(id); }

    @PostMapping("/internal/reservations/{id}")
    synchronized void transition(@PathVariable long id,@RequestBody Transition t) {
        Booking b=find(id);
        if ("START".equals(t.action())) {
            if (Objects.equals(t.contractId(),b.contractId) && "ACTIVE".equals(b.status)) return;
            if (!"CONFIRMED".equals(b.status) || b.startDate.isAfter(LocalDate.now()) || !b.endDate.isAfter(LocalDate.now()))
                throw new ConflictException("Départ hors période");
            eligible("clients/"+b.clientId,b.startDate,b.endDate);
            var vehicle=services.get("vehicle","vehicles/"+b.vehicleId,Vehicle.class);
            if (!free(vehicle,b.startDate,b.endDate,busy(),id)) throw new ConflictException("Véhicule indisponible");
            b.contractId=t.contractId(); b.status="ACTIVE";
        } else if (Objects.equals(t.contractId(),b.contractId) && "ACTIVE".equals(b.status)) {
            b.status="RETURN".equals(t.action())?"CLOSED":"CONFIRMED";
            if ("CONFIRMED".equals(b.status)) b.contractId=null;
        }
        bookings.saveAndFlush(b);
    }
}
