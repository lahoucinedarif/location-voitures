package ma.ensa.location.common;

import jakarta.servlet.http.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.*;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ma.ensa.location.common.error.*;

/** Appels directs entre services et vérification des sessions, y compris après révocation. */
public class Services implements WebMvcConfigurer, HandlerInterceptor {
    private final RestClient http;
    private final String secret;
    private final Environment env;
    private final Map<String,Integer> ports = Map.of("auth",8081,"client",8082,
            "vehicle",8083,"reservation",8084,"rental",8085,"payment",8086);

    public Services(Environment env, @Value("${INTERNAL_SECRET}") String secret) {
        if (secret.length()<32) throw new IllegalArgumentException("INTERNAL_SECRET trop court");
        this.secret = secret;
        this.env = env;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(12000);
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    private String base(String service) {
        int port = ports.get(service);
        if (env.matchesProfiles("local") && port!=8081) port+=10;
        return env.getProperty(service.toUpperCase(java.util.Locale.ROOT)+"_URL","http://127.0.0.1:"+port);
    }

    @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getServletPath().startsWith("/internal/") ||
                String.valueOf(request.getAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)).startsWith("/internal/")) {
            String provided=request.getHeader("X-Internal");
            if (provided==null || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),
                    provided.getBytes(StandardCharsets.UTF_8))) throw new AccessDeniedException("Interne");
        } else if (SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof Jwt jwt) {
            call("auth","/api/auth/me",null,Map.class,jwt.getTokenValue());
        }
        return true;
    }

    public <T> T get(String service, String path, Class<T> type) {
        return call(service,"/internal/"+path,null,type,null);
    }

    public void post(String service, String path, Object body) {
        call(service,"/internal/"+path,body,Void.class,null);
    }

    private <T> T call(String service, String path, Object body, Class<T> type, String token) {
        try {
            var req=http.method(body==null ? HttpMethod.GET : HttpMethod.POST).uri(base(service)+path);
            if (token!=null) req.headers(h->h.setBearerAuth(token));
            else req.header("X-Internal",secret);
            if (body!=null) req.body(body);
            return req.retrieve().body(type);
        } catch (HttpClientErrorException e) {
            throw new ResponseStatusException(e.getStatusCode(), switch(e.getStatusCode().value()) {
                case 401 -> "Session expirée";
                case 404 -> "Référence introuvable ("+service+")";
                case 409 -> "Opération incompatible avec l’état actuel ("+service+")";
                default -> "Vérifiez les informations du dossier ("+service+")";
            });
        } catch (RestClientException e) {
            throw new ServiceUnavailableException("Service indisponible : "+service,e);
        }
    }

    public static long user() {
        var jwt=(Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return Long.parseLong(jwt.getSubject());
    }
    public static boolean staff() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
            .anyMatch(a->a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_AGENT"));
    }
}
