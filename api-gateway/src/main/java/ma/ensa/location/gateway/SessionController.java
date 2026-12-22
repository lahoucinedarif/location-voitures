package ma.ensa.location.gateway;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/session")
class SessionController {
    @Value("${app.session.secure:true}")
    private boolean secure;

    record Session(long expiresAt) {}

    private String cookie(String value,long seconds) {
        return ResponseCookie.from(SessionCookieFilter.COOKIE,value).httpOnly(true).secure(secure)
                .sameSite("Strict").path("/api").maxAge(seconds).build().toString();
    }

    @RequestMapping(method={RequestMethod.POST,RequestMethod.GET},headers="X-Ait-Brayim-Session=1")
    ResponseEntity<Session> session(@AuthenticationPrincipal Jwt jwt, jakarta.servlet.http.HttpServletRequest request) {
        Instant expiry=jwt.getExpiresAt();
        long remaining=expiry==null ? 0 : expiry.getEpochSecond()-Instant.now().getEpochSecond();
        if (remaining<=0) return ResponseEntity.status(401).build();
        var response=ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if ("POST".equals(request.getMethod()))
            response.header(HttpHeaders.SET_COOKIE,cookie(jwt.getTokenValue(),remaining));
        return response.body(new Session(expiry.toEpochMilli()));
    }

    @DeleteMapping(headers="X-Ait-Brayim-Session=1")
    ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE,cookie("",0)).build();
    }
}
