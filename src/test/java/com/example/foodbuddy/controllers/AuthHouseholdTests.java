package com.example.foodbuddy.controllers;

import com.example.foodbuddy.repositories.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthHouseholdTests {
    private static final String PASSWORD = "a long test password";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private ProfileRepository profiles;

    @Test
    void registrationValidationLoginAndLogoutUseProtectedSessions() throws Exception {
        try (Client client = new Client()) {
            String email = email("auth");
            assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(401);
            assertThat(client.send("POST", "/api/auth/register", "{}", "application/json", false).statusCode())
                    .isEqualTo(403);
            assertThat(client.json("POST", "/api/auth/register", Map.of("email", "invalid", "password", "short")).statusCode())
                    .isEqualTo(400);
            assertThat(client.register(email).statusCode()).isEqualTo(201);
            assertThat(profiles.findByEmail(email).orElseThrow().getPasswordHash()).isNotEqualTo(PASSWORD);
            assertThat(client.register(email.toUpperCase()).statusCode()).isEqualTo(409);
            assertThat(client.login(email, "incorrect password").statusCode()).isEqualTo(401);
            assertThat(client.login(email.toUpperCase(), PASSWORD).statusCode()).isEqualTo(204);
            JsonNode account = body(client.get("/api/auth/me"));
            assertThat(account.get("email").asText()).isEqualTo(email);
            assertThat(account.get("household").isNull()).isTrue();
            assertThat(account.has("passwordHash")).isFalse();
            assertThat(client.json("POST", "/api/auth/logout", null).statusCode()).isEqualTo(204);
            assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void ownersAndMembersAreScopedAndJoinIdsCanBeRegenerated() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            owner.registerAndLogin(email("owner"));
            member.registerAndLogin(email("member"));
            outsider.registerAndLogin(email("outsider"));
            HttpResponse<String> created = owner.json("POST", "/api/households", Map.of("name", "Home", "timezone", "Asia/Kolkata"));
            assertThat(created.statusCode()).isEqualTo(201);
            JsonNode household = body(created);
            long householdId = household.get("id").asLong();
            String originalJoinId = household.get("joinId").asText();
            UUID.fromString(originalJoinId);
            String base = "/api/households/" + householdId;

            assertThat(outsider.get(base).statusCode()).isEqualTo(403);
            assertThat(outsider.json("POST", base + "/regenerate-join-id", null).statusCode()).isEqualTo(403);
            assertThat(owner.json("POST", "/api/households", Map.of("name", "Second", "timezone", "UTC")).statusCode()).isEqualTo(409);
            assertThat(owner.json("DELETE", base + "/membership", null).statusCode()).isEqualTo(409);

            JsonNode updated = body(owner.json("POST", base + "/regenerate-join-id", null));
            String newJoinId = updated.get("joinId").asText();
            assertThat(newJoinId).isNotEqualTo(originalJoinId);
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", originalJoinId)).statusCode()).isEqualTo(404);
            HttpResponse<String> joined = member.json("POST", "/api/households/join", Map.of("joinId", newJoinId));
            assertThat(joined.statusCode()).isEqualTo(200);
            assertThat(body(joined).get("role").asText()).isEqualTo("MEMBER");
            assertThat(body(joined).get("joinId").isNull()).isTrue();
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", newJoinId)).statusCode()).isEqualTo(409);
            assertThat(member.json("POST", base + "/regenerate-join-id", null).statusCode()).isEqualTo(403);
            assertThat(member.json("PATCH", base + "/timezone", Map.of("timezone", "UTC")).statusCode()).isEqualTo(403);
            assertThat(owner.json("PATCH", base + "/timezone", Map.of("timezone", "not-a-zone")).statusCode()).isEqualTo(400);
            assertThat(body(owner.json("PATCH", base + "/timezone", Map.of("timezone", "UTC"))).get("timezone").asText())
                    .isEqualTo("UTC");

            long memberId = body(member.get("/api/auth/me")).get("id").asLong();
            long outsiderId = body(outsider.get("/api/auth/me")).get("id").asLong();
            assertThat(owner.json("DELETE", base + "/members/" + outsiderId, null).statusCode()).isEqualTo(404);
            assertThat(member.json("DELETE", base + "/members/" + memberId, null).statusCode()).isEqualTo(403);
            assertThat(owner.json("DELETE", base + "/members/" + memberId, null).statusCode()).isEqualTo(204);
            assertThat(member.get(base).statusCode()).isEqualTo(403);
            assertThat(body(member.get("/api/auth/me")).get("household").isNull()).isTrue();
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", newJoinId)).statusCode()).isEqualTo(200);
            assertThat(member.json("DELETE", base + "/membership", null).statusCode()).isEqualTo(204);
            assertThat(body(member.get("/api/auth/me")).get("household").isNull()).isTrue();
        }
    }

    @Test
    void concurrentHouseholdCreationAllowsOnlyOneMembership() throws Exception {
        try (Client first = new Client(); Client second = new Client()) {
            String email = email("concurrent");
            first.registerAndLogin(email);
            assertThat(second.login(email, PASSWORD).statusCode()).isEqualTo(204);
            CompletableFuture<Integer> left = CompletableFuture.supplyAsync(() -> createFor(first));
            CompletableFuture<Integer> right = CompletableFuture.supplyAsync(() -> createFor(second));
            assertThat(java.util.List.of(left.join(), right.join())).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void ingredientsAreValidatedUniqueAndScopedToTheCurrentHousehold() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            assertThat(owner.get("/api/ingredients").statusCode()).isEqualTo(401);
            owner.registerAndLogin(email("catalog-owner"));
            member.registerAndLogin(email("catalog-member"));
            outsider.registerAndLogin(email("catalog-outsider"));
            assertThat(owner.get("/api/ingredients").statusCode()).isEqualTo(403);
            assertThat(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM")).statusCode())
                    .isEqualTo(403);

            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Catalog home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode())
                    .isEqualTo(200);
            assertThat(outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC")).statusCode())
                    .isEqualTo(201);
            assertThat(body(owner.get("/api/ingredients")).size()).isZero();

            HttpResponse<String> created = owner.json("POST", "/api/ingredients", Map.of("name", "  Rice  ", "unit", "GRAM"));
            assertThat(created.statusCode()).isEqualTo(201);
            JsonNode rice = body(created);
            long ingredientId = rice.get("id").asLong();
            assertThat(rice.get("name").asText()).isEqualTo("Rice");
            assertThat(rice.get("unit").asText()).isEqualTo("GRAM");
            assertThat(body(member.get("/api/ingredients/" + ingredientId)).get("name").asText()).isEqualTo("Rice");
            assertThat(body(member.get("/api/ingredients")).size()).isEqualTo(1);
            assertThat(outsider.get("/api/ingredients/" + ingredientId).statusCode()).isEqualTo(404);
            assertThat(body(outsider.get("/api/ingredients")).size()).isZero();

            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "rICE", "unit", "PIECE")).statusCode()).isEqualTo(409);
            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "   ", "unit", "GRAM")).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "Eggs")).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "INVALID")).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE")).statusCode()).isEqualTo(201);
            assertThat(member.json("POST", "/api/ingredients", Map.of("name", "Milk", "unit", "MILLILITRE")).statusCode()).isEqualTo(201);
            JsonNode catalog = body(owner.get("/api/ingredients"));
            assertThat(catalog.size()).isEqualTo(3);
            assertThat(catalog.get(0).get("name").asText()).isEqualTo("Eggs");
            assertThat(outsider.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM")).statusCode()).isEqualTo(201);

            assertThat(member.json("DELETE", "/api/households/" + household.get("id").asLong() + "/membership", null).statusCode())
                    .isEqualTo(204);
            assertThat(member.get("/api/ingredients").statusCode()).isEqualTo(403);
            assertThat(member.get("/api/ingredients/" + ingredientId).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void concurrentIngredientRegistrationsKeepOneCatalogEntry() throws Exception {
        try (Client owner = new Client(); Client member = new Client()) {
            owner.registerAndLogin(email("ingredient-owner"));
            member.registerAndLogin(email("ingredient-member"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Concurrent catalog", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode())
                    .isEqualTo(200);
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> registerRice(owner));
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> registerRice(member));
            assertThat(java.util.List.of(first.join(), second.join())).containsExactlyInAnyOrder(201, 409);
            assertThat(body(owner.get("/api/ingredients")).size()).isEqualTo(1);
        }
    }

    private int registerRice(Client client) {
        try {
            return client.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM")).statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private int createFor(Client client) {
        try {
            return client.json("POST", "/api/households", Map.of("name", "Concurrent home", "timezone", "UTC")).statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private JsonNode body(HttpResponse<String> response) {
        return mapper.readTree(response.body());
    }

    private String email(String prefix) {
        return prefix + "+" + UUID.randomUUID() + "@example.com";
    }

    private final class Client implements AutoCloseable {
        private final HttpClient http = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();

        HttpResponse<String> get(String path) throws Exception {
            return send("GET", path, null, null, false);
        }

        HttpResponse<String> register(String email) throws Exception {
            return json("POST", "/api/auth/register", Map.of("email", email, "password", PASSWORD));
        }

        HttpResponse<String> login(String email, String password) throws Exception {
            String form = "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8)
                    + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
            return send("POST", "/api/auth/login", form, "application/x-www-form-urlencoded", true);
        }

        void registerAndLogin(String email) throws Exception {
            assertThat(register(email).statusCode()).isEqualTo(201);
            assertThat(login(email, PASSWORD).statusCode()).isEqualTo(204);
        }

        HttpResponse<String> json(String method, String path, Object value) throws Exception {
            return send(method, path, value == null ? null : mapper.writeValueAsString(value), "application/json", true);
        }

        HttpResponse<String> send(String method, String path, String value, String contentType, boolean withCsrf) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .header("Accept", "application/json, application/problem+json");
            if (contentType != null) request.header("Content-Type", contentType);
            if (withCsrf) {
                HttpResponse<String> csrfResponse = get("/api/auth/csrf");
                assertThat(csrfResponse.statusCode()).isEqualTo(200);
                JsonNode csrf = body(csrfResponse);
                request.header(csrf.get("headerName").asText(), csrf.get("token").asText());
            }
            return http.send(request.method(method, value == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(value)).build(), HttpResponse.BodyHandlers.ofString());
        }

        @Override
        public void close() {
            http.close();
        }
    }
}
