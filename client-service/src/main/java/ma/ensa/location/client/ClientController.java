package ma.ensa.location.client;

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
class Customer {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(unique=true) public Long accountId;
    @Column(unique=true) public String cin;
    @Column(unique=true) public String licence;
    public String name,phone,address;
    public LocalDate birthDate,licenceExpiry,identityExpiry;
    public boolean active=true;
    public boolean pending;
}

interface Customers extends JpaRepository<Customer,Long> {
    Optional<Customer> findByAccountId(long id);
}

@RestController
class ClientController {
    private final Customers customers;
    private final Services services;
    ClientController(Customers customers, Services services) { this.customers=customers; this.services=services; }

    record Form(@NotNull @Positive Long accountId, @NotBlank @Size(max=100) String name,
                @NotBlank @Size(max=30) String cin,@NotBlank @Size(max=30) String licence,
                @NotBlank @Size(max=30) String phone,@NotBlank @Size(max=200) String address,
                @NotNull @Past LocalDate birthDate,@NotNull LocalDate licenceExpiry,
                @NotNull LocalDate identityExpiry,@NotNull Boolean active) {}

    @GetMapping("/api/clients")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    List<Customer> all() { return customers.findAll(); }

    @GetMapping("/api/clients/me")
    Optional<Customer> mine() { return customers.findByAccountId(Services.user()); }

    @PostMapping("/api/clients/me")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    Customer submit(@Valid @RequestBody Form input) {
        if (input.accountId()!=Services.user()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        Customer c=new Customer();
        c.pending=true;
        return save(c,input);
    }

    @GetMapping("/internal/clients/{id}")
    Customer get(@PathVariable long id) {
        return customers.findById(id).orElseThrow(()->new ResourceNotFoundException("Dossier inconnu"));
    }

    @GetMapping("/internal/accounts/{id}")
    Customer account(@PathVariable long id) {
        return customers.findByAccountId(id).orElseThrow(()->new ResourceNotFoundException("Dossier absent"));
    }

    @PostMapping("/api/clients")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    Customer create(@Valid @RequestBody Form input) { return save(new Customer(),input); }

    @PutMapping("/api/clients/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    Customer edit(@PathVariable long id,@Valid @RequestBody Form input) {
        var c=get(id);
        c.pending=false;
        return save(c,input);
    }

    private Customer save(Customer c,Form f) {
        services.get("auth","customers/"+f.accountId(),Map.class);
        if (c.accountId!=null && !c.accountId.equals(f.accountId()))
            throw new ConflictException("Le compte lié ne peut pas être remplacé");
        c.accountId=f.accountId();
        c.cin=f.cin().strip().toUpperCase(Locale.ROOT);
        c.licence=f.licence().strip().toUpperCase(Locale.ROOT);
        c.phone=f.phone(); c.address=f.address(); c.name=f.name();
        c.birthDate=f.birthDate(); c.licenceExpiry=f.licenceExpiry();
        c.identityExpiry=f.identityExpiry(); c.active=!c.pending && f.active();
        return customers.saveAndFlush(c);
    }
}
