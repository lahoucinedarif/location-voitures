package ma.ensa.location.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/** Only explicit, CORS-checked browser requests may use the ambient cookie. */
final class SessionCookieFilter extends OncePerRequestFilter {
    static final String HEADER = "X-Ait-Brayim-Session";
    static final String COOKIE = "ait_brayim_session";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        boolean sessionEndpoint = (request.getContextPath()+"/api/session").equals(request.getRequestURI());
        boolean browser = "1".equals(request.getHeader(HEADER));
        if (sessionEndpoint && !browser) {
            response.setStatus(403);
            return;
        }
        Cookie cookie = WebUtils.getCookie(request, COOKIE);
        if (sessionEndpoint && "GET".equals(request.getMethod()) && cookie==null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store");
            response.setStatus(204);
            return;
        }
        // Login exchanges a bearer token. Logout must work even after expiry.
        boolean useCookie = browser && cookie != null && request.getHeader(HttpHeaders.AUTHORIZATION)==null
                && (!sessionEndpoint || "GET".equals(request.getMethod()));
        if (cookie==null) {
            chain.doFilter(request,response);
            return;
        }
        String bearer = "Bearer " + cookie.getValue();
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public String getHeader(String name) {
                if (HttpHeaders.COOKIE.equalsIgnoreCase(name)) return null;
                return useCookie && HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name) ? bearer : super.getHeader(name);
            }
            @Override public Enumeration<String> getHeaders(String name) {
                if (HttpHeaders.COOKIE.equalsIgnoreCase(name)) return Collections.emptyEnumeration();
                return useCookie && HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)
                        ? Collections.enumeration(List.of(bearer)) : super.getHeaders(name);
            }
            @Override public Enumeration<String> getHeaderNames() {
                var names = Collections.list(super.getHeaderNames());
                names.removeIf(HttpHeaders.COOKIE::equalsIgnoreCase);
                if (useCookie) names.add(HttpHeaders.AUTHORIZATION);
                return Collections.enumeration(names);
            }
        },response);
    }
}
