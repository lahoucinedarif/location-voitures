package ma.ensa.location.auth;

import com.nimbusds.jose.jwk.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AuthController {
    private final Accounts accounts;
    private final RSAKey key;
    private final JwtEncoder encoder;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String dummy = passwords.encode(UUID.randomUUID().toString());

    @Value("${app.issuer}")
    private String issuer;

    AuthController(Accounts accounts, RSAKey key, JwtEncoder encoder) {
        this.accounts = accounts;
        this.key = key;
        this.encoder = encoder;
    }

    record Registration(@NotBlank @Size(max=80) String name,
                        @NotBlank @Email @Size(max=254) String email,
                        @NotBlank @Size(min=10,max=72) String password) {}
    record Login(@NotBlank @Email @Size(max=254) String email,
                 @NotBlank @Size(max=72) String password) {}
    record Profile(long id, String name, String email, String role, boolean active) {
        Profile(Account a) { this(a.id,a.name,a.email,a.role,a.active); }
    }
    record NewUser(@Valid @NotNull Registration account, @NotBlank @Pattern(regexp="ADMIN|AGENT|CLIENT") String role) {}
    record Update(@NotBlank @Pattern(regexp="ADMIN|AGENT|CLIENT") String role, @NotNull Boolean active,
                  @Size(min=10,max=72) String password) {}

    @org.springframework.context.annotation.Bean
    org.springframework.boot.ApplicationRunner bootstrap(
            @Value("${ADMIN_EMAIL:}") String email, @Value("${ADMIN_PASSWORD:}") String password) {
        return args -> {
            if (email.isBlank() && password.isBlank()) return;
            if (!email.matches("[^@ ]+@[^@ ]+[.][^@ ]+") || password.isBlank() || password.length()<12)
                throw new IllegalArgumentException("Identifiants administrateur invalides");
            if (accounts.findByEmail(email.toLowerCase(Locale.ROOT)).isEmpty())
                create(new Registration("Administration",email,password),"ADMIN");
        };
    }

    @GetMapping("/.well-known/jwks.json")
    Map<String,Object> keys() {
        return new JWKSet(key.toPublicJWK()).toJSONObject();
    }

    private void validateLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,String> register(@Valid @RequestBody Registration input) {
        return token(create(input,"CLIENT"));
    }

    private Account create(Registration input, String role) {
        validateLength(input.password());
        Account account = new Account();
        account.role = role;
        account.name = input.name().strip();
        account.email = input.email().toLowerCase(Locale.ROOT);
        account.passwordHash = passwords.encode(input.password());
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return account;
    }

    @PostMapping("/api/auth/login")
    Map<String,String> login(@Valid @RequestBody Login input) {
        validateLength(input.password());
        var account = accounts.findByEmail(input.email().toLowerCase(Locale.ROOT));
        if (!passwords.matches(input.password(), account.map(a -> a.passwordHash).orElse(dummy)) || account.isEmpty() || !account.get().active)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return token(account.get());
    }

    private Map<String,String> token(Account account) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(account.id.toString())
            .issuedAt(now).expiresAt(now.plusSeconds(1800)).claim("role", account.role).claim("rev",account.revision).build();
        return Map.of("token", encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue());
    }

    @GetMapping("/api/auth/me")
    Profile profile(@AuthenticationPrincipal Jwt jwt) {
        var a = accounts.findById(Long.valueOf(jwt.getSubject()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!a.active || !a.role.equals(jwt.getClaimAsString("role")) ||
            !Integer.toString(a.revision).equals(jwt.getClaimAsString("rev")))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new Profile(a);
    }

    record ChangePassword(@NotBlank @Size(max=72) String current,
                          @NotBlank @Size(min=10,max=72) String password) {}

    @PutMapping("/api/auth/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void changePassword(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ChangePassword f) {
        var a=byId(profile(jwt).id());
        validateLength(f.current());
        validateLength(f.password());
        if (!passwords.matches(f.current(),a.passwordHash))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Mot de passe actuel incorrect");
        a.passwordHash=passwords.encode(f.password());
        a.revision++;
        accounts.saveAndFlush(a);
    }

    private void admin(Jwt jwt) {
        if (!profile(jwt).role().equals("ADMIN")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @GetMapping("/api/users")
    List<Profile> list(@AuthenticationPrincipal Jwt jwt) {
        admin(jwt);
        return accounts.findAll().stream().map(Profile::new).toList();
    }

    @GetMapping("/api/users/{id}")
    Profile find(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        admin(jwt);
        return new Profile(byId(id));
    }

    private Account byId(long id) {
        return accounts.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    Profile add(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody NewUser input) {
        admin(jwt);
        return new Profile(create(input.account(),input.role()));
    }

    @PutMapping("/api/users/{id}")
    synchronized Profile update(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Update input) {
        admin(jwt);
        var a=byId(id);
        if (jwt.getSubject().equals(a.id.toString()) && (!input.active() || !"ADMIN".equals(input.role())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Votre compte doit rester administrateur actif");
        if (input.password()!=null) {
            validateLength(input.password());
            if (input.password().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            a.passwordHash=passwords.encode(input.password());
        }
        a.role=input.role();
        a.active=input.active();
        a.revision++;
        return new Profile(accounts.save(a));
    }

    @DeleteMapping("/api/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void deactivate(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        admin(jwt);
        update(jwt,id,new Update(byId(id).role,false,null));
    }

    @Value("${INTERNAL_SECRET:}")
    private String internalSecret;

    @GetMapping("/internal/customers/{id}")
    Profile customer(@PathVariable long id, @RequestHeader("X-Internal") String secret) {
        if (internalSecret.length()<32 || !java.security.MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8),internalSecret.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var a=byId(id);
        if (!a.active || !"CLIENT".equals(a.role)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return new Profile(a);
    }

    @GetMapping("/api/users/customers")
    List<Profile> customers(@AuthenticationPrincipal Jwt jwt) {
        if ("CLIENT".equals(profile(jwt).role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return accounts.findAll().stream().filter(a->a.active && a.role.equals("CLIENT")).map(Profile::new).toList();
    }
}
