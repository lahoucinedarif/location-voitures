package ma.ensa.location.payment;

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
class Payment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(unique=true) public String requestId;
    public long contractId;
    public BigDecimal amount;
    public String method;
    public Instant paidAt;
    public boolean pendingNotification;
}
interface Payments extends JpaRepository<Payment,Long> {
    Optional<Payment> findByRequestId(String key);
    List<Payment> findByContractId(long id);
    List<Payment> findByPendingNotificationTrue();
}

@RestController
@org.springframework.scheduling.annotation.EnableScheduling
class PaymentController {
    private final Payments payments;
    private final Services services;
    PaymentController(Payments payments,Services services) { this.payments=payments; this.services=services; }

    record Bill(BigDecimal total,String status) {}
    record Balance(BigDecimal total,BigDecimal paid,BigDecimal remaining) {}
    record Form(@Positive long contractId,@NotBlank @Size(max=80) String requestId,
                @NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal amount,
                @NotNull @Pattern(regexp="CASH|CARD|TRANSFER") String method) {}

    @GetMapping("/api/payments")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    List<Payment> list() { return payments.findAll(); }

    @GetMapping("/api/payments/contract/{id}/balance")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    Balance balance(@PathVariable long id) {
        var bill=services.get("rental","contracts/"+id,Bill.class);
        if (!List.of("CLOSED","PAID").contains(bill.status())) throw new ConflictException("Attendez le retour du véhicule");
        var paid=payments.findByContractId(id).stream().map(p->p.amount).reduce(BigDecimal.ZERO,BigDecimal::add);
        return new Balance(bill.total(),paid,bill.total().subtract(paid));
    }

    @PostMapping("/api/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    synchronized Payment recordPayment(@Valid @RequestBody Form f) {
        var previous=payments.findByRequestId(f.requestId());
        if (previous.isPresent()) {
            Payment p=previous.get();
            if (p.contractId!=f.contractId() || p.amount.compareTo(f.amount())!=0 || !p.method.equals(f.method()))
                throw new ConflictException("Référence de paiement déjà utilisée");
            return p;
        }
        int comparison=f.amount().compareTo(balance(f.contractId()).remaining());
        if (comparison>0) throw new BusinessRuleException("Le montant dépasse le solde");
        var p=new Payment();
        p.contractId=f.contractId(); p.amount=f.amount(); p.method=f.method();
        p.paidAt=Instant.now(); p.requestId=f.requestId(); p.pendingNotification=comparison==0;
        payments.saveAndFlush(p);
        if (p.pendingNotification) notifyRental(p);
        return p;
    }

    private void notifyRental(Payment p) {
        try {
            services.post("rental","contracts/"+p.contractId+"/paid",Map.of("paymentId",p.id));
            p.pendingNotification=false;
            payments.saveAndFlush(p);
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Notification en attente pour le paiement {}",p.id);
        }
    }
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=30000)
    public synchronized void retry() { payments.findByPendingNotificationTrue().forEach(this::notifyRental); }
}
