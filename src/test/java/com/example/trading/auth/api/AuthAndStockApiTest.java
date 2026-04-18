package com.example.trading.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:authstockapi;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "trading.auth.jwt-secret=test-secret-for-auth-and-stock-api"
})
class AuthAndStockApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserJpaRepository users;

    @Autowired
    private PortfolioJpaRepository portfolios;

    @Autowired
    private StockJpaRepository stocks;

    @Test
    void signupCreatesUserDefaultPortfolioAndAccessToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "signup@example.com",
                                  "password": "password123",
                                  "name": "Signup User"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.email").value("signup@example.com"))
                .andExpect(jsonPath("$.name").value("Signup User"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isString())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        Long userId = response.get("userId").asLong();

        assertThat(users.findByEmail("signup@example.com")).isPresent();
        assertThat(portfolios.findByUserId(userId)).isPresent();
    }

    @Test
    void signupRejectsDuplicateEmail() throws Exception {
        signup("duplicate@example.com", "password123");

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "duplicate@example.com",
                                  "password": "password123",
                                  "name": "Duplicate User"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOMAIN_RULE_VIOLATION"));
    }

    @Test
    void loginIssuesTokenForValidPasswordOnly() throws Exception {
        signup("login@example.com", "password123");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "login@example.com",
                                  "password": "wrong-password"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "login@example.com",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());
    }

    @Test
    void stockApisRequireBearerTokenAndReturnStocks() throws Exception {
        String token = signup("stock-reader@example.com", "password123");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        StockJpaEntity stock = stocks.save(new StockJpaEntity("AAA", "AAA Corp", money("123.4500"), TradingStatus.ACTIVE, now));
        stocks.save(new StockJpaEntity("BBB", "BBB Corp", money("200.0000"), TradingStatus.HALTED, now));

        mockMvc.perform(get("/stocks")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/stocks").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].stockCode").value("AAA"))
                .andExpect(jsonPath("$[1].stockCode").value("BBB"));

        mockMvc.perform(get("/stocks/{stockId}", stock.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(stock.getId()))
                .andExpect(jsonPath("$.stockCode").value("AAA"))
                .andExpect(jsonPath("$.lastTradedPrice").value(123.4500));
    }

    @Test
    void stockDetailReturnsNotFoundForMissingStock() throws Exception {
        String token = signup("missing-stock@example.com", "password123");

        mockMvc.perform(get("/stocks/{stockId}", 999999L).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private String signup(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s",
                                  "name": "Test User"
                                }
                                """
                                .formatted(email, password)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
