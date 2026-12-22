package ma.ensa.location.auth;

import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

@Entity
class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, unique = true)
    String email;
    @Column(nullable = false)
    String name;
    @Column(nullable = false)
    String passwordHash;
    @Column(nullable=false, columnDefinition="varchar(16) default 'CLIENT'")
    String role = "CLIENT";
    @Column(nullable=false, columnDefinition="boolean default true")
    boolean active = true;
    @Column(nullable=false, columnDefinition="integer default 0")
    int revision;
}

interface Accounts extends JpaRepository<Account, Long> {
    Optional<Account> findByEmail(String email);
}
