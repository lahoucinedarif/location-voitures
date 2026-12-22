package ma.ensa.location.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:test","spring.datasource.password=",
    "eureka.client.enabled=false","spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
class AuthTest {
    @Autowired MockMvc mvc;

    @Test void clientLifecycle() throws Exception {
        String input = """
            {"email":"test@example.org","name":"Test","password":"example-12345"}
            """;
        mvc.perform(post("/api/auth/register").contentType("application/json").content(input))
            .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(input))
            .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").contentType("application/json").content(input.replace("12345","54321")))
            .andExpect(status().isUnauthorized());
        var response = mvc.perform(post("/api/auth/login").contentType("application/json").content(input.replace("\"name\":\"Test\",","")))
            .andExpect(status().isOk()).andReturn().getResponse();
        var token = new ObjectMapper().readTree(response.getContentAsString()).get("token").asString();
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("CLIENT"))
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(get("/.well-known/jwks.json")).andExpect(jsonPath("$.keys[0].n").exists())
            .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }
}
