package ma.ensa.location.vehicle;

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
class Category {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(unique=true) public String label;
    public String description;
}

@Entity
class Vehicle {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(unique=true) public String plate;
    public String brand,model,transmission,fuel;
    public int seats,km;
    public boolean utility;
    public BigDecimal price;
    public LocalDate registration,insurance,inspection;
    public String status;
    public Long contractId;
    @ManyToOne(optional=false) public Category category;
}

interface Categories extends JpaRepository<Category,Long> {}
interface Vehicles extends JpaRepository<Vehicle,Long> {}

@RestController
class VehicleController {
    private final Vehicles vehicles;
    private final Categories categories;
    VehicleController(Vehicles vehicles, Categories categories) {
        this.vehicles=vehicles; this.categories=categories;
    }

    record Group(@NotBlank @Size(max=40) String label,@Size(max=200) String description) {}
    record Form(@NotBlank @Size(max=30) String plate,@NotBlank @Size(max=50) String brand,
                @NotBlank @Size(max=60) String model,@NotNull Long categoryId,
                @NotBlank @Size(max=30) String transmission,@NotBlank @Size(max=30) String fuel,
                @Min(1) @Max(50) int seats,@PositiveOrZero int km, boolean utility,
                @NotNull @Positive @Digits(integer=8,fraction=2) BigDecimal price,
                @NotNull @PastOrPresent LocalDate registration,@NotNull LocalDate insurance,
                @NotNull LocalDate inspection,@NotNull @Pattern(regexp="AVAILABLE|MAINTENANCE|INACTIVE") String status) {}
    record Listing(Long id,String brand,String model,Category category,String transmission,
                   String fuel,int seats,BigDecimal price) {}
    record Transition(long contractId,String action,int km) {}

    @GetMapping("/api/categories")
    List<Category> groups() { return categories.findAll(); }

    @PostMapping("/api/categories")
    @PreAuthorize("hasRole('ADMIN')")
    Category addGroup(@Valid @RequestBody Group f) { return group(new Category(),f); }

    @PutMapping("/api/categories/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    Category editGroup(@PathVariable long id,@Valid @RequestBody Group f) { return group(category(id),f); }

    @DeleteMapping("/api/categories/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    void deleteGroup(@PathVariable long id) { categories.delete(category(id)); }

    private Category category(long id) {
        return categories.findById(id).orElseThrow(()->new ResourceNotFoundException("Catégorie inconnue"));
    }
    private Category group(Category c,Group f) {
        c.label=f.label().strip(); c.description=f.description();
        return categories.saveAndFlush(c);
    }

    @GetMapping("/api/vehicles/catalog")
    List<Listing> catalog() {
        return vehicles.findAll().stream().filter(v->List.of("AVAILABLE","RENTED").contains(v.status))
            .map(v->new Listing(v.id,v.brand,v.model,v.category,v.transmission,v.fuel,v.seats,v.price)).toList();
    }

    @GetMapping("/api/vehicles")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    List<Vehicle> list() { return vehicles.findAll(); }

    @GetMapping("/internal/vehicles")
    List<Vehicle> inventory() { return vehicles.findAll(); }

    @GetMapping("/internal/vehicles/{id}")
    Vehicle get(@PathVariable long id) {
        return vehicles.findById(id).orElseThrow(()->new ResourceNotFoundException("Véhicule inconnu"));
    }

    @PostMapping("/api/vehicles")
    @PreAuthorize("hasRole('ADMIN')")
    synchronized Vehicle add(@Valid @RequestBody Form f) { return save(new Vehicle(),f); }

    @PutMapping("/api/vehicles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    synchronized Vehicle edit(@PathVariable long id,@Valid @RequestBody Form f) { return save(get(id),f); }

    private Vehicle save(Vehicle v,Form f) {
        if (v.contractId!=null || f.km()<v.km) throw new ConflictException("Location en cours ou kilométrage incohérent");
        v.brand=f.brand(); v.model=f.model(); v.plate=f.plate().strip().toUpperCase(Locale.ROOT);
        v.seats=f.seats(); v.price=f.price(); v.fuel=f.fuel(); v.transmission=f.transmission();
        v.category=category(f.categoryId()); v.status=f.status(); v.utility=f.utility(); v.km=f.km();
        v.registration=f.registration(); v.insurance=f.insurance(); v.inspection=f.inspection();
        return vehicles.saveAndFlush(v);
    }

    @PostMapping("/internal/vehicles/{id}")
    synchronized void transition(@PathVariable long id,@RequestBody Transition t) {
        Vehicle v=get(id);
        if ("START".equals(t.action())) {
            if (Objects.equals(t.contractId(),v.contractId)) return;
            if (!"AVAILABLE".equals(v.status) || t.km()<v.km) throw new ConflictException("Départ impossible");
            v.status="RENTED"; v.contractId=t.contractId();
        } else if (Objects.equals(v.contractId,t.contractId())) {
            if ("RETURN".equals(t.action())) v.km=Math.max(v.km,t.km());
            v.status="AVAILABLE"; v.contractId=null;
        }
        vehicles.save(v);
    }

    @org.springframework.context.annotation.Bean
    @org.springframework.context.annotation.Profile("local")
    org.springframework.boot.ApplicationRunner demoFleet() {
        return args->{
            if (categories.count()!=0 || vehicles.count()!=0) return;
            var city=group(new Category(),new Group("Citadine","Pour les trajets en ville"));
            var suv=group(new Category(),new Group("SUV","Pour les longues distances"));
            var sedan=group(new Category(),new Group("Berline","Confort sur route"));
            seed("Dacia","Sandero",city,260,"Essence","Manuelle");
            seed("Renault","Clio",city,310,"Diesel","Automatique");
            seed("Dacia","Duster",suv,480,"Diesel","Manuelle");
            seed("Peugeot","208",city,330,"Essence","Automatique");
            seed("Hyundai","Tucson",suv,650,"Hybride","Automatique");
            seed("Toyota","Corolla",sedan,520,"Hybride","Automatique");
        };
    }
    private void seed(String brand,String model,Category c,int price,String fuel,String transmission) {
        LocalDate today=LocalDate.now();
        save(new Vehicle(),new Form("DEMO-"+model,brand,model,c.id,transmission,fuel,5,12500,false,
            BigDecimal.valueOf(price),today.minusYears(1),today.plusYears(2),today.plusYears(2),"AVAILABLE"));
    }
}
