package ma.ensa.location.gateway;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class GatewaySecurityTest {

    @Autowired
    MockMvc mvc;

    @Test
    void refuseUneRequeteSansJeton() throws Exception {
        mvc.perform(get("/api/clients")).andExpect(status().isUnauthorized());
    }

    @Test
    void bloqueLesChangementsDeStatutMemeAvecUnJeton() throws Exception {
        mvc.perform(patch("/api/vehicles/1/status").with(jwt()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservations/1/status").with(jwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    void accepteLaPreVerificationCorsDeLInterface() throws Exception {
        mvc.perform(options("/api/clients")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
