package com.example.foodbuddy.controllers;

import com.example.foodbuddy.repositories.ProfileRepository;
import com.example.foodbuddy.models.StockMovementKind;
import com.example.foodbuddy.models.RecipeDifficulty;
import com.example.foodbuddy.dto.PantryRecipeDtos;
import com.example.foodbuddy.dto.RecipeDtos;
import com.example.foodbuddy.dto.GeneratedRecipeDtos;
import com.example.foodbuddy.integrations.gemini.GeminiRecipeClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.example.foodbuddy.repositories.StockBatchRepository;
import com.example.foodbuddy.repositories.StockMovementRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.math.BigDecimal;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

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

    @Autowired
    private StockBatchRepository stockBatches;

    @Autowired
    private StockMovementRepository stockMovements;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GeminiRecipeClient gemini;

    @Test
    void initialStockAndKilogramsPreserveExactEnteredAmounts() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("initial-stock"));
            owner.json("POST", "/api/households", Map.of("name", "Initial stock home", "timezone", "UTC"));
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            var riceResponse = owner.json("POST", "/api/ingredients", Map.of(
                    "name", "Rice", "unit", "GRAM", "initialQuantity", "0.5", "quantityUnit", "KILOGRAM", "receivedOn", today.toString()));
            assertThat(riceResponse.statusCode()).isEqualTo(201);
            long rice = body(riceResponse).get("id").asLong();
            var eggsResponse = owner.json("POST", "/api/ingredients", Map.of(
                    "name", "Eggs", "unit", "PIECE", "initialQuantity", "30", "quantityUnit", "PIECE"));
            assertThat(eggsResponse.statusCode()).isEqualTo(201);
            assertThat(owner.json("POST", "/api/ingredients", Map.of("name", "Invalid egg", "unit", "PIECE",
                    "initialQuantity", "1.5")).statusCode()).isEqualTo(400);
            assertThat(body(owner.get("/api/ingredients")).size()).isEqualTo(2);
            JsonNode stock = body(owner.get("/api/stock/batches")).get("items");
            for (JsonNode batch : stock) {
                verifyBalance(batch.get("id").asLong(), batch.get("ingredientId").asLong() == rice ? "500" : "30", 1);
            }
            long added = body(owner.json("POST", "/api/stock/batches", Map.of("ingredientId", rice, "quantity", "0.125",
                    "quantityUnit", "KILOGRAM", "receivedOn", today.toString()))).get("id").asLong();
            verifyBalance(added, "125", 1);
            assertThat(owner.json("POST", "/api/stock/batches", Map.of("ingredientId", rice, "quantity", "0.0000001",
                    "quantityUnit", "KILOGRAM", "receivedOn", today.toString())).statusCode()).isEqualTo(400);
        }
    }

    @Test
    void generatesAndCachesOnlyCookablePantrySuggestions() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("suggestions"));
            owner.json("POST", "/api/households", Map.of("name", "Suggestion home", "timezone", "UTC"));
            assertThat(body(owner.json("POST", "/api/recipes/suggestions", null)).get("status").asText()).isEqualTo("EMPTY");
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM",
                    "initialQuantity", "500", "description", "  Long-grain  white rice  "))).get("id").asLong();
            assertThat(body(owner.get("/api/ingredients/" + rice)).get("description").asText()).isEqualTo("Long-grain white rice");
            long expired = body(owner.json("POST", "/api/ingredients", Map.of("name", "Expired peas", "unit", "GRAM",
                    "initialQuantity", "100", "expiresOn", LocalDate.now(ZoneOffset.UTC).minusDays(1).toString()))).get("id").asLong();
            var macros = new GeneratedRecipeDtos.Macros(BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO);
            var valid = new PantryRecipeDtos.Draft("Rice bowl", 1, "Cook rice.", 20, RecipeDifficulty.EASY,
                    List.of(new RecipeDtos.Line(rice, new BigDecimal("200"))), macros);
            var bad = new PantryRecipeDtos.Draft("Too much rice", 1, "Cook rice.", 10, RecipeDifficulty.EASY,
                    List.of(new RecipeDtos.Line(rice, new BigDecimal("999"))), macros);
            var expiredDraft = new PantryRecipeDtos.Draft("Expired peas", 1, "Cook peas.", 15, RecipeDifficulty.EASY,
                    List.of(new RecipeDtos.Line(expired, BigDecimal.TEN)), macros);
            when(gemini.suggest(anyList())).thenAnswer(invocation -> {
                List<PantryRecipeDtos.PantryIngredient> pantry = invocation.getArgument(0);
                assertThat(pantry).extracting(PantryRecipeDtos.PantryIngredient::ingredientId).containsExactly(rice);
                assertThat(pantry.getFirst().description()).isEqualTo("Long-grain white rice");
                return List.of(valid, bad, expiredDraft);
            });
            JsonNode result = suggestionsReady(owner);
            assertThat(result.get("recipes").size()).isEqualTo(1);
            assertThat(result.get("recipes").get(0).get("baseServings").asInt()).isEqualTo(1);
            assertThat(result.get("recipes").get(0).get("cookingMinutes").asInt()).isEqualTo(20);
            assertThat(result.get("recipes").get(0).get("difficulty").asText()).isEqualTo("EASY");
            long recipeId = result.get("recipes").get(0).get("id").asLong();
            assertThat(body(owner.get("/api/recipes/" + recipeId + "/macros")).get("complete").asBoolean()).isTrue();
            assertThat(body(owner.get("/api/recipes/" + recipeId + "/availability?people=2")).get("readyToCook").asBoolean()).isTrue();
            JsonNode group = body(owner.get("/api/recipes/" + recipeId + "/availability?people=3"));
            assertThat(group.get("readyToCook").asBoolean()).isFalse();
            assertThat(group.get("ingredients").get(0).get("requiredQuantity").asText()).isEqualTo("600");
            assertThat(group.get("ingredients").get(0).get("missingQuantity").asText()).isEqualTo("100");
            assertThat(body(owner.get("/api/recipes/" + recipeId + "/macros?people=3"))
                    .get("selected").get("protein").asText()).isEqualTo("30.0");
            assertThat(suggestionsReady(owner).get("recipes").get(0).get("id").asLong()).isEqualTo(recipeId);
            verify(gemini, times(1)).suggest(anyList());
            receiveBatch(owner, rice, "100", LocalDate.now(ZoneOffset.UTC), null);
            assertThat(suggestionsReady(owner).get("recipes").size()).isEqualTo(1);
            verify(gemini, times(2)).suggest(anyList());
            assertThat(body(owner.get("/api/ingredients")).size()).isEqualTo(2);
        }
    }

    private JsonNode suggestionsReady(Client owner) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            JsonNode response = body(owner.json("POST", "/api/recipes/suggestions", null));
            if ("READY".equals(response.get("status").asText())) return response;
            assertThat(response.get("status").asText()).isEqualTo("GENERATING");
            Thread.sleep(50);
        }
        throw new AssertionError("Background recipe generation did not complete");
    }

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

    @Test
    void groceryReceiptsKeepSeparateBatchesAndRejectInvalidOrForeignStock() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            assertThat(owner.get("/api/stock").statusCode()).isEqualTo(401);
            owner.registerAndLogin(email("stock-owner"));
            member.registerAndLogin(email("stock-member"));
            outsider.registerAndLogin(email("stock-outsider"));
            assertThat(owner.get("/api/stock").statusCode()).isEqualTo(403);
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Pantry home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode()).isEqualTo(200);
            assertThat(outsider.json("POST", "/api/households", Map.of("name", "Other pantry", "timezone", "UTC")).statusCode()).isEqualTo(201);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long eggs = body(owner.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE"))).get("id").asLong();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);

            CompletableFuture<Long> first = CompletableFuture.supplyAsync(() -> receiveBatch(owner, rice, "150", today, today.plusDays(2)));
            CompletableFuture<Long> second = CompletableFuture.supplyAsync(() -> receiveBatch(member, rice, "500", today, today.plusDays(10)));
            long firstId = first.join();
            long secondId = second.join();
            assertThat(firstId).isNotEqualTo(secondId);
            JsonNode stock = body(owner.get("/api/stock"));
            assertThat(stock.get("items").size()).isEqualTo(2);
            JsonNode riceSummary = stock.get("items").get(1);
            assertThat(riceSummary.get("ingredientName").asText()).isEqualTo("Rice");
            assertThat(riceSummary.get("totalQty").asText()).isEqualTo("650");
            assertThat(riceSummary.get("usableQty").asText()).isEqualTo("650");
            assertThat(stock.get("items").get(0).get("usableQty").asText()).isEqualTo("0");
            assertThat(body(owner.get("/api/stock?page=0&size=1")).get("totalPages").asInt()).isEqualTo(2);
            assertThat(body(member.get("/api/stock/batches?page=0&size=1")).get("totalElements").asInt()).isEqualTo(2);
            assertThat(owner.get("/api/stock?page=-1").statusCode()).isEqualTo(400);
            assertThat(outsider.get("/api/stock/batches/" + firstId).statusCode()).isEqualTo(404);
            assertThat(body(outsider.get("/api/stock/batches")).get("items").size()).isZero();
            assertThat(outsider.json("POST", "/api/stock/batches", receipt(rice, "1", today, null)).statusCode()).isEqualTo(404);

            for (String invalid : java.util.List.of("-100", "0", "0.0001", "10000000000000")) {
                assertThat(owner.json("POST", "/api/stock/batches", receipt(rice, invalid, today, null)).statusCode()).isEqualTo(400);
            }
            assertThat(owner.json("POST", "/api/stock/batches", receipt(eggs, "1.5", today, null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/stock/batches", Map.of("ingredientId", rice, "quantity", "10")).statusCode()).isEqualTo(400);
            assertThat(body(owner.get("/api/stock/batches")).get("totalElements").asInt()).isEqualTo(2);
            assertThatThrownBy(() -> jdbc.update("update stock_batches set remaining_qty = ? where id = ?", new BigDecimal("-1"), firstId))
                    .isInstanceOf(DataIntegrityViolationException.class);
            reconcileReceipt(firstId, "150", body(owner.get("/api/auth/me")).get("id").asLong());
            reconcileReceipt(secondId, "500", body(member.get("/api/auth/me")).get("id").asLong());
            long eggsBatch = receiveBatch(owner, eggs, "2", today, null);
            reconcileReceipt(eggsBatch, "2", body(owner.get("/api/auth/me")).get("id").asLong());
        }
    }

    @Test
    void pantryExcludesExpiredStockAndIncludesExpiryTodayAndUndatedStock() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("expiry-owner"));
            assertThat(owner.json("POST", "/api/households", Map.of("name", "Expiry pantry", "timezone", "UTC")).statusCode()).isEqualTo(201);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            long expired = receiveBatch(owner, rice, "150", today, today.minusDays(1));
            long fresh = receiveBatch(owner, rice, "500", today, today.plusDays(7));
            long undated = receiveBatch(owner, rice, "50", today, null);
            JsonNode summary = body(owner.get("/api/stock")).get("items").get(0);
            assertThat(summary.get("totalQty").asText()).isEqualTo("700");
            assertThat(summary.get("usableQty").asText()).isEqualTo("550");
            assertThat(body(owner.get("/api/stock/batches/" + expired)).get("expired").asBoolean()).isTrue();
            assertThat(body(owner.get("/api/stock/batches/" + undated)).get("expiresOn").isNull()).isTrue();
            long expiresToday = receiveBatch(owner, rice, "0.125", today, today);
            JsonNode todaySummary = body(owner.get("/api/stock")).get("items").get(0);
            assertThat(todaySummary.get("usableQty").asText()).isEqualTo("550.125");
            assertThat(body(owner.get("/api/stock/batches/" + expiresToday)).get("expired").asBoolean()).isFalse();
            long actor = body(owner.get("/api/auth/me")).get("id").asLong();
            reconcileReceipt(expired, "150", actor);
            reconcileReceipt(fresh, "500", actor);
            reconcileReceipt(undated, "50", actor);
            reconcileReceipt(expiresToday, "0.125", actor);
        }
    }

    @Test
    void stockCorrectionsDiscardsAndDateEditsPreserveAnAuditableBalance() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            owner.registerAndLogin(email("history-owner"));
            member.registerAndLogin(email("history-member"));
            outsider.registerAndLogin(email("history-outsider"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "History home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode()).isEqualTo(200);
            assertThat(outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC")).statusCode()).isEqualTo(201);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long eggs = body(owner.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE"))).get("id").asLong();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            long riceBatch = receiveBatch(owner, rice, "150", today, null);
            long eggsBatch = receiveBatch(owner, eggs, "2", today, null);
            String base = "/api/stock/batches/" + riceBatch;
            String corrections = base + "/corrections";
            String discards = base + "/discards";
            String dates = base + "/dates";

            assertThat(outsider.json("POST", corrections, correction("120", "150", "Counted again")).statusCode()).isEqualTo(404);
            assertThat(outsider.json("POST", discards, Map.of("quantity", "10", "reason", "Waste")).statusCode()).isEqualTo(404);
            assertThat(body(outsider.get("/api/stock/movements")).get("totalElements").asLong()).isZero();
            assertThat(owner.json("POST", corrections, correction("120", "150", "  ")).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", corrections, correction("-1", "150", "Counted again")).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", corrections, correction("150", "150", "No change")).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/stock/batches/" + eggsBatch + "/corrections", correction("1.5", "2", "Counted again")).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/stock/batches/" + eggsBatch + "/discards", Map.of("quantity", "0.5", "reason", "Broken")).statusCode()).isEqualTo(400);
            verifyBalance(riceBatch, "150", 1);
            verifyBalance(eggsBatch, "2", 1);

            assertThat(body(owner.json("POST", corrections, correction("120", "150", "Counted again"))).get("remainingQty").asText()).isEqualTo("120");
            assertThat(member.json("POST", corrections, correction("140", "150", "Stale count")).statusCode()).isEqualTo(409);
            assertThat(body(member.json("POST", discards, Map.of("quantity", "20", "reason", "Spilled"))).get("remainingQty").asText()).isEqualTo("100");
            assertThat(member.json("POST", discards, Map.of("quantity", "101", "reason", "Too much")).statusCode()).isEqualTo(409);
            assertThat(body(owner.json("POST", corrections, correction("130", "100", "Recount"))).get("remainingQty").asText()).isEqualTo("130");
            assertThat(body(member.json("POST", discards, Map.of("quantity", "130", "reason", "Discard rest"))).get("remainingQty").asText()).isEqualTo("0");
            verifyBalance(riceBatch, "0", 5);
            assertThat(body(owner.get(base)).get("remainingQty").asText()).isEqualTo("0");
            assertThat(body(owner.json("POST", corrections, correction("10", "0", "Found remaining rice"))).get("remainingQty").asText()).isEqualTo("10");

            Map<String, Object> dateEdit = Map.of("receivedOn", today.minusDays(1).toString(), "expiresOn", today.minusDays(1).toString(),
                    "expectedReceivedOn", today.toString(), "reason", "Corrected package dates");
            assertThat(outsider.json("PATCH", dates, dateEdit).statusCode()).isEqualTo(404);
            JsonNode updated = body(member.json("PATCH", dates, dateEdit));
            assertThat(updated.get("expired").asBoolean()).isTrue();
            assertThat(member.json("PATCH", dates, dateEdit).statusCode()).isEqualTo(409);
            verifyBalance(riceBatch, "10", 7);
            JsonNode stock = body(owner.get("/api/stock")).get("items").get(1);
            assertThat(stock.get("totalQty").asText()).isEqualTo("10");
            assertThat(stock.get("usableQty").asText()).isEqualTo("0");

            JsonNode history = body(owner.get("/api/stock/movements?page=0&size=2"));
            assertThat(history.get("totalElements").asLong()).isEqualTo(8);
            assertThat(history.get("totalPages").asInt()).isEqualTo(4);
            JsonNode latest = history.get("items").get(0);
            assertThat(latest.get("kind").asText()).isEqualTo("DATE_EDIT");
            assertThat(latest.get("deltaQty").asText()).isEqualTo("0");
            assertThat(latest.get("reason").asText()).isEqualTo("Corrected package dates");
            assertThat(latest.get("actorEmail").asText()).isEqualTo(body(member.get("/api/auth/me")).get("email").asText());
            assertThat(latest.get("dateChange").get("receivedBefore").asText()).isEqualTo(today.toString());
            assertThat(latest.get("dateChange").get("expiryBefore").isNull()).isTrue();
            assertThat(latest.get("dateChange").get("expiryAfter").asText()).isEqualTo(today.minusDays(1).toString());
        }
    }

    @Test
    void competingDiscardsDoNotOverdrawTheBatch() throws Exception {
        try (Client owner = new Client(); Client member = new Client()) {
            owner.registerAndLogin(email("discard-owner"));
            member.registerAndLogin(email("discard-member"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Discard home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode()).isEqualTo(200);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long batch = receiveBatch(owner, rice, "100", LocalDate.now(ZoneOffset.UTC), null);
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> discardFor(owner, batch));
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> discardFor(member, batch));
            assertThat(java.util.List.of(first.join(), second.join())).containsExactlyInAnyOrder(200, 409);
            verifyBalance(batch, "20", 2);
        }
    }

    private int discardFor(Client client, long batch) {
        try {
            return client.json("POST", "/api/stock/batches/" + batch + "/discards", Map.of("quantity", "80", "reason", "Discarded"))
                    .statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, Object> correction(String balance, String expected, String reason) {
        return Map.of("balance", balance, "expectedBalance", expected, "reason", reason);
    }

    private void verifyBalance(long batch, String expected, int movementCount) {
        var history = stockMovements.findAllByBatch_Id(batch);
        assertThat(history).hasSize(movementCount);
        BigDecimal sum = history.stream().map(movement -> movement.getDeltaQty()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo(expected);
        assertThat(stockBatches.findById(batch).orElseThrow().getRemainingQty()).isEqualByComparingTo(sum);
    }

    @Test
    void createsViewsEditsAndArchivesHouseholdRecipesWithoutChangingStock() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            assertThat(owner.get("/api/recipes").statusCode()).isEqualTo(401);
            owner.registerAndLogin(email("recipe-owner"));
            member.registerAndLogin(email("recipe-member"));
            outsider.registerAndLogin(email("recipe-outsider"));
            assertThat(owner.get("/api/recipes").statusCode()).isEqualTo(403);
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Recipe home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode()).isEqualTo(200);
            assertThat(outsider.json("POST", "/api/households", Map.of("name", "Other recipes", "timezone", "UTC")).statusCode()).isEqualTo(201);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long peas = body(owner.json("POST", "/api/ingredients", Map.of("name", "Peas", "unit", "GRAM"))).get("id").asLong();
            long eggs = body(owner.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE"))).get("id").asLong();
            long foreign = body(outsider.json("POST", "/api/ingredients", Map.of("name", "Other ingredient", "unit", "GRAM"))).get("id").asLong();
            long batch = receiveBatch(owner, rice, "650", LocalDate.now(ZoneOffset.UTC), null);
            var lines = java.util.List.of(recipeLine(rice, "200"), recipeLine(peas, "100"));

            assertThat(owner.json("POST", "/api/recipes", recipeRequest("  ", "2", lines, null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "0", lines, null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "1.5", lines, null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(), null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(recipeLine(rice, "0")), null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(recipeLine(rice, "0.0001")), null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(recipeLine(eggs, "1.5")), null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(recipeLine(rice, "10"), recipeLine(rice, "20")), null)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", "/api/recipes", recipeRequest("Invalid", "2", java.util.List.of(recipeLine(foreign, "10")), null)).statusCode()).isEqualTo(404);
            assertThat(body(owner.get("/api/recipes")).get("totalElements").asLong()).isZero();

            HttpResponse<String> created = owner.json("POST", "/api/recipes", recipeRequest("Rice and peas", "2", lines, null));
            assertThat(created.statusCode()).isEqualTo(201);
            JsonNode recipe = body(created);
            long id = recipe.get("id").asLong();
            String base = "/api/recipes/" + id;
            assertThat(recipe.get("baseServings").asInt()).isEqualTo(2);
            assertThat(recipe.get("revision").asLong()).isEqualTo(1);
            assertThat(recipe.get("ingredients").get(0).get("ingredientId").asLong()).isEqualTo(rice);
            assertThat(recipe.get("ingredients").get(0).get("quantity").asText()).isEqualTo("200");
            assertThat(recipe.get("ingredients").get(1).get("quantity").asText()).isEqualTo("100");
            assertThat(body(member.get(base)).get("title").asText()).isEqualTo("Rice and peas");
            assertThat(outsider.get(base).statusCode()).isEqualTo(404);
            assertThat(body(outsider.get("/api/recipes")).get("totalElements").asLong()).isZero();
            assertThat(outsider.json("PUT", base, recipeRequest("Foreign edit", "3", lines, 1L)).statusCode()).isEqualTo(404);

            var revisedLines = java.util.List.of(recipeLine(rice, "300"), recipeLine(peas, "150"));
            HttpResponse<String> updated = member.json("PUT", base, recipeRequest("Rice and peas for three", "3", revisedLines, 1L));
            assertThat(updated.statusCode()).isEqualTo(200);
            JsonNode persisted = body(owner.get(base));
            assertThat(persisted.get("revision").asLong()).isEqualTo(2);
            assertThat(persisted.get("ingredients").size()).isEqualTo(2);
            assertThat(persisted.get("ingredients").get(0).get("quantity").asText()).isEqualTo("300");
            assertThat(owner.json("PUT", base, recipeRequest("Stale edit", "2", lines, 1L)).statusCode()).isEqualTo(409);
            assertThat(outsider.json("POST", base + "/archive", Map.of("expectedRevision", 2)).statusCode()).isEqualTo(404);
            assertThat(owner.json("POST", base + "/archive", Map.of("expectedRevision", 1)).statusCode()).isEqualTo(409);
            assertThat(body(owner.json("POST", base + "/archive", Map.of("expectedRevision", 2))).get("archived").asBoolean()).isTrue();
            assertThat(body(owner.get("/api/recipes")).get("totalElements").asLong()).isZero();
            assertThat(body(owner.get("/api/recipes?includeArchived=true")).get("items").get(0).get("archived").asBoolean()).isTrue();
            assertThat(body(member.get(base)).get("ingredients").size()).isEqualTo(2);
            assertThat(member.json("PUT", base, recipeRequest("Archived edit", "2", lines, 3L)).statusCode()).isEqualTo(409);
            verifyBalance(batch, "650", 1);
        }
    }

    @Test
    void concurrentRecipeEditsAllowOnlyTheCurrentRevisionToChange() throws Exception {
        try (Client owner = new Client(); Client member = new Client()) {
            owner.registerAndLogin(email("revision-owner"));
            member.registerAndLogin(email("revision-member"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Revision home", "timezone", "UTC")));
            assertThat(member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText())).statusCode()).isEqualTo(200);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            var lines = java.util.List.of(recipeLine(rice, "200"));
            long id = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "2", lines, null))).get("id").asLong();
            CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> updateRecipe(owner, id, "First edit", lines));
            CompletableFuture<Integer> second = CompletableFuture.supplyAsync(() -> updateRecipe(member, id, "Second edit", lines));
            assertThat(java.util.List.of(first.join(), second.join())).containsExactlyInAnyOrder(200, 409);
            assertThat(body(owner.get("/api/recipes/" + id)).get("revision").asLong()).isEqualTo(2);
        }
    }

    @Test
    void managesPrivateEffectiveDatedGoalsAndCalculatesDailyProgress() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client personal = new Client(); Client anonymous = new Client()) {
            owner.registerAndLogin(email("goal-owner"));
            member.registerAndLogin(email("goal-member"));
            personal.registerAndLogin(email("goal-personal"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Goal home", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            LocalDate tomorrow = today.plusDays(1);
            LocalDate yesterday = today.minusDays(1);
            String profilePath = "/api/profiles/me";
            String goalsPath = profilePath + "/nutrient-goals";
            String diaryPath = "/api/intake?date=" + today;
            assertThat(anonymous.get(profilePath).statusCode()).isEqualTo(401);
            assertThat(body(owner.get(profilePath)).get("goals").isNull()).isTrue();
            assertThat(body(owner.get(diaryPath)).get("progress").get("protein").get("status").asText()).isEqualTo("UNSET");
            assertThat(owner.json("PUT", goalsPath, goalRequest(yesterday, "60", "200", "50")).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", goalsPath, goalRequest(today, "0", "200", "50")).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", goalsPath, goalRequest(today, "-1", "200", "50")).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", goalsPath, goalRequest(today, "0.0001", "200", "50")).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", goalsPath, goalRequest(today, "10000000000000", "200", "50")).statusCode()).isEqualTo(400);
            assertThat(owner.send("PUT", goalsPath, mapper.writeValueAsString(goalRequest(today, "60", "200", "50")),
                    "application/json", false).statusCode()).isEqualTo(403);
            var saved = owner.json("PUT", goalsPath, goalRequest(today, "60", "200", "50"));
            assertThat(saved.statusCode()).isEqualTo(200);
            JsonNode profile = body(saved);
            assertThat(profile.get("goals").get("effectiveDate").asText()).isEqualTo(today.toString());
            assertThat(profile.get("goals").get("targets").get("protein").asText()).isEqualTo("60");
            assertThat(profile.get("goals").get("targets").get("carbohydrate").asText()).isEqualTo("200");
            assertThat(profile.get("goals").get("targets").get("fat").asText()).isEqualTo("50");
            assertThat(profile.get("goalHistory").size()).isEqualTo(1);
            assertThat(body(member.get(profilePath)).get("goals").isNull()).isTrue();
            assertThat(personal.json("PUT", goalsPath, goalRequest(today, "12", null, null)).statusCode()).isEqualTo(200);
            assertThat(body(personal.get(profilePath + "?timezone=UTC")).get("goals").get("targets").get("protein").asText()).isEqualTo("12");
            assertThat(body(owner.get(profilePath)).get("goals").get("targets").get("protein").asText()).isEqualTo("60");
            assertThat(body(owner.get(profilePath + "?date=" + yesterday)).get("goals").isNull()).isTrue();

            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long recipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "2",
                    java.util.List.of(recipeLine(rice, "200")), null))).get("id").asLong();
            assertThat(owner.json("PUT", "/api/recipes/" + recipe + "/macros", macroRequest("20", "80", "12", 1)).statusCode()).isEqualTo(200);
            long entry = body(owner.json("POST", "/api/intake", intakeRequest(recipe, 2, "1.5", today))).get("id").asLong();
            JsonNode progress = body(owner.get(diaryPath)).get("progress");
            assertThat(progress.get("effectiveDate").asText()).isEqualTo(today.toString());
            assertThat(progress.get("protein").get("consumed").asText()).isEqualTo("15.0");
            assertThat(progress.get("protein").get("remaining").asText()).isEqualTo("45.0");
            assertThat(progress.get("protein").get("percentage").asText()).isEqualTo("25.0");
            assertThat(progress.get("carbohydrate").get("remaining").asText()).isEqualTo("140.0");
            assertThat(progress.get("fat").get("remaining").asText()).isEqualTo("41.0");
            assertThat(body(member.get(diaryPath)).get("progress").get("protein").get("status").asText()).isEqualTo("UNSET");

            long extra = body(owner.json("POST", "/api/intake", intakeRequest(recipe, 2, "5", today))).get("id").asLong();
            JsonNode updated = body(owner.json("PUT", goalsPath, goalRequest(today, "60", "200", null)));
            assertThat(updated.get("goalHistory").size()).isEqualTo(1);
            JsonNode exceeded = body(owner.get(diaryPath)).get("progress");
            assertThat(exceeded.get("protein").get("consumed").asText()).isEqualTo("65.0");
            assertThat(exceeded.get("protein").get("above").asText()).isEqualTo("5.0");
            assertThat(exceeded.get("protein").get("status").asText()).isEqualTo("EXCEEDED");
            assertThat(exceeded.get("protein").get("percentage").asText()).isEqualTo("108.3");
            assertThat(exceeded.get("fat").get("consumed").asText()).isEqualTo("39.0");
            assertThat(exceeded.get("fat").get("target").isNull()).isTrue();
            assertThat(exceeded.get("fat").get("percentage").isNull()).isTrue();
            assertThat(exceeded.get("fat").get("status").asText()).isEqualTo("UNSET");

            JsonNode scheduled = body(owner.json("PUT", goalsPath, goalRequest(tomorrow, "70", "200", null)));
            assertThat(scheduled.get("goalHistory").size()).isEqualTo(2);
            assertThat(scheduled.get("goals").get("targets").get("protein").asText()).isEqualTo("60");
            assertThat(body(owner.get(profilePath + "?date=" + tomorrow)).get("goals").get("targets").get("protein").asText()).isEqualTo("70");
            JsonNode future = body(owner.get("/api/intake?date=" + tomorrow)).get("progress");
            assertThat(future.get("effectiveDate").asText()).isEqualTo(tomorrow.toString());
            assertThat(future.get("protein").get("consumed").asText()).isEqualTo("0.0");
            assertThat(future.get("protein").get("remaining").asText()).isEqualTo("70.0");
            assertThat(body(owner.get(diaryPath)).get("progress").get("protein").get("target").asText()).isEqualTo("60");
            assertThat(owner.json("PUT", goalsPath, goalRequest(today, "60", "210", null)).statusCode()).isEqualTo(200);
            assertThat(body(owner.get(profilePath + "?date=" + tomorrow)).get("goals").get("targets").get("carbohydrate").asText()).isEqualTo("200");
            assertThat(body(owner.get(profilePath)).get("goalHistory").size()).isEqualTo(2);

            assertThat(owner.json("PUT", "/api/intake/" + entry, intakeCorrection("1", today, 1, "UTC")).statusCode()).isEqualTo(200);
            JsonNode reached = body(owner.get(diaryPath)).get("progress").get("protein");
            assertThat(reached.get("status").asText()).isEqualTo("MET");
            assertThat(reached.get("percentage").asText()).isEqualTo("100.0");
            assertThat(owner.json("DELETE", "/api/intake/" + extra + "?expectedRevision=1", null).statusCode()).isEqualTo(204);
            assertThat(body(owner.get(diaryPath)).get("progress").get("protein").get("remaining").asText()).isEqualTo("50.0");
        }
    }

    private Map<String, Object> goalRequest(LocalDate date, String protein, String carbohydrate, String fat) {
        Map<String, Object> request = new java.util.HashMap<>();
        request.put("effectiveDate", date.toString());
        request.put("protein", protein);
        request.put("carbohydrate", carbohydrate);
        request.put("fat", fat);
        request.put("timezone", "UTC");
        return request;
    }

    @Test
    void logsPersonalPortionsFromReviewedNutritionAndPreservesTheirOriginalSnapshot() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client(); Client anonymous = new Client()) {
            owner.registerAndLogin(email("diary-owner"));
            member.registerAndLogin(email("diary-member"));
            outsider.registerAndLogin(email("diary-outsider"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Diary home", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC"));
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            LocalDate yesterday = today.minusDays(1);
            String day = "/api/intake?date=" + today;
            assertThat(anonymous.get(day).statusCode()).isEqualTo(401);
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long batch = receiveBatch(owner, rice, "500", today, null);
            var lines = java.util.List.of(recipeLine(rice, "200"));
            long recipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "2", lines, null))).get("id").asLong();
            String recipePath = "/api/recipes/" + recipe;
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 1, "1", today)).statusCode()).isEqualTo(409);
            assertThat(owner.json("PUT", recipePath + "/macros", macroRequest("20", "80", "12", 1)).statusCode()).isEqualTo(200);
            assertThat(owner.json("POST", recipePath + "/cook", cookRequest(4, 2, UUID.randomUUID().toString())).statusCode()).isEqualTo(200);
            assertThat(body(owner.get(day)).get("entries").size()).isZero();
            assertThat(body(member.get(day)).get("entries").size()).isZero();
            verifyBalance(batch, "100", 2);
            assertThat(outsider.json("POST", "/api/intake", intakeRequest(recipe, 2, "1", today)).statusCode()).isEqualTo(404);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 1, "1", today)).statusCode()).isEqualTo(409);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 2, "0", today)).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 2, "-1", today)).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 2, "0.0001", today)).statusCode()).isEqualTo(400);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 2, "1", today.plusDays(2))).statusCode()).isEqualTo(400);

            var logged = member.json("POST", "/api/intake", intakeRequest(recipe, 2, "1.5", today));
            assertThat(logged.statusCode()).isEqualTo(201);
            JsonNode original = body(logged);
            long entryId = original.get("id").asLong();
            String entryPath = "/api/intake/" + entryId;
            assertThat(original.get("dishName").asText()).isEqualTo("Rice");
            assertThat(original.get("baseServings").asInt()).isEqualTo(2);
            assertThat(original.get("snapshotBaseTotals").get("protein").asText()).isEqualTo("20");
            assertThat(original.get("totals").get("protein").asText()).isEqualTo("15.0");
            assertThat(original.get("totals").get("carbohydrate").asText()).isEqualTo("60.0");
            assertThat(original.get("totals").get("fat").asText()).isEqualTo("9.0");
            assertThat(body(member.get(day)).get("totals").get("protein").asText()).isEqualTo("15.0");
            assertThat(body(owner.get(day)).get("entries").size()).isZero();
            assertThat(body(outsider.get(day)).get("entries").size()).isZero();
            assertThat(owner.json("PUT", entryPath, intakeCorrection("1", today, 1, "UTC")).statusCode()).isEqualTo(404);
            assertThat(owner.json("DELETE", entryPath + "?expectedRevision=1", null).statusCode()).isEqualTo(404);
            assertThat(outsider.json("DELETE", entryPath + "?expectedRevision=1", null).statusCode()).isEqualTo(404);

            assertThat(owner.json("PUT", recipePath + "/macros", macroRequest("24", "80", "12", 2)).statusCode()).isEqualTo(200);
            JsonNode newer = body(member.json("POST", "/api/intake", intakeRequest(recipe, 3, "1.5", today)));
            assertThat(newer.get("totals").get("protein").asText()).isEqualTo("18.0");
            assertThat(body(member.get(day)).get("totals").get("protein").asText()).isEqualTo("33.0");
            assertThat(body(member.get(day)).get("entries").get(1)).isEqualTo(original);
            assertThat(owner.json("PUT", recipePath, recipeRequest("Renamed rice", "3", lines, 3L)).statusCode()).isEqualTo(200);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 4, "1", today)).statusCode()).isEqualTo(409);
            assertThat(owner.json("PUT", recipePath + "/macros", macroRequest("36", "120", "18", 4)).statusCode()).isEqualTo(200);
            assertThat(owner.json("POST", recipePath + "/archive", Map.of("expectedRevision", 5)).statusCode()).isEqualTo(200);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 6, "1", today)).statusCode()).isEqualTo(409);

            assertThat(member.json("PUT", entryPath, intakeCorrection("1", today.plusDays(2), 1, "UTC")).statusCode()).isEqualTo(400);
            JsonNode corrected = body(member.json("PUT", entryPath, intakeCorrection("1", today, 1, "UTC")));
            assertThat(corrected.get("dishName").asText()).isEqualTo("Rice");
            assertThat(corrected.get("baseServings").asInt()).isEqualTo(2);
            assertThat(corrected.get("totals").get("protein").asText()).isEqualTo("10.0");
            assertThat(corrected.get("totals").get("carbohydrate").asText()).isEqualTo("40.0");
            assertThat(corrected.get("totals").get("fat").asText()).isEqualTo("6.0");
            assertThat(body(member.get(day)).get("totals").get("protein").asText()).isEqualTo("28.0");
            assertThat(member.json("PUT", entryPath, intakeCorrection("2", today, 1, "UTC")).statusCode()).isEqualTo(409);
            assertThat(member.json("PUT", entryPath, intakeCorrection("1", yesterday, 2, "UTC")).statusCode()).isEqualTo(200);
            assertThat(body(member.get(day)).get("totals").get("protein").asText()).isEqualTo("18.0");
            assertThat(body(member.get("/api/intake?date=" + yesterday)).get("totals").get("protein").asText()).isEqualTo("10.0");
            assertThat(member.json("DELETE", entryPath + "?expectedRevision=2", null).statusCode()).isEqualTo(409);
            assertThat(member.json("DELETE", entryPath + "?expectedRevision=3", null).statusCode()).isEqualTo(204);
            assertThat(body(member.get("/api/intake?date=" + yesterday)).get("totals").get("protein").asText()).isEqualTo("0.0");

            assertThat(member.json("DELETE", "/api/households/" + household.get("id").asLong() + "/membership", null).statusCode()).isEqualTo(204);
            assertThat(body(member.get(day)).get("entries").size()).isEqualTo(1);
            assertThat(member.json("POST", "/api/intake", intakeRequest(recipe, 6, "1", today)).statusCode()).isEqualTo(403);
            long newerId = newer.get("id").asLong();
            assertThat(member.json("PUT", "/api/intake/" + newerId, intakeCorrection("1", yesterday, 1, "UTC")).statusCode()).isEqualTo(200);
            assertThat(body(member.get(day)).get("entries").size()).isZero();
            assertThat(body(member.get("/api/intake?date=" + yesterday)).get("totals").get("protein").asText()).isEqualTo("12.0");
            verifyBalance(batch, "100", 2);
        }
    }

    @Test
    void sumsExactSnapshotFractionsBeforeDisplayingDailyTotals() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("diary-precision"));
            owner.json("POST", "/api/households", Map.of("name", "Precision home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long recipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "3",
                    java.util.List.of(recipeLine(rice, "100")), null))).get("id").asLong();
            assertThat(owner.json("PUT", "/api/recipes/" + recipe + "/macros", macroRequest("0.05", "1", "0", 1)).statusCode()).isEqualTo(200);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            for (int count = 0; count < 3; count++) {
                var response = owner.json("POST", "/api/intake", intakeRequest(recipe, 2, "1", today));
                assertThat(response.statusCode()).isEqualTo(201);
                assertThat(body(response).get("totals").get("protein").asText()).isEqualTo("0.0");
                assertThat(body(response).get("totals").get("carbohydrate").asText()).isEqualTo("0.3");
            }
            JsonNode diary = body(owner.get("/api/intake?date=" + today));
            assertThat(diary.get("totals").get("protein").asText()).isEqualTo("0.1");
            assertThat(diary.get("totals").get("carbohydrate").asText()).isEqualTo("1.0");
            assertThat(diary.get("totals").get("fat").asText()).isEqualTo("0.0");
        }
    }

    private Map<String, Object> intakeRequest(long recipeId, long revision, String portions, LocalDate date) {
        return Map.of("recipeId", recipeId, "expectedRecipeRevision", revision, "portions", portions, "consumptionDate", date.toString());
    }

    private Map<String, Object> intakeCorrection(String portions, LocalDate date, long revision, String timezone) {
        return Map.of("portions", portions, "consumptionDate", date.toString(), "expectedRevision", revision, "timezone", timezone);
    }

    @Test
    void savesIncompleteAndCompleteDishMacrosScalesAndRequiresReconfirmation() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            owner.registerAndLogin(email("macro-owner"));
            member.registerAndLogin(email("macro-member"));
            outsider.registerAndLogin(email("macro-outsider"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Nutrition home", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            var lines = java.util.List.of(recipeLine(rice, "200"));
            long id = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "2", lines, null))).get("id").asLong();
            String recipePath = "/api/recipes/" + id;
            String path = recipePath + "/macros";
            assertThat(outsider.get(path).statusCode()).isEqualTo(404);
            assertThat(outsider.json("PUT", path, macroRequest("20", "80", "12", 1)).statusCode()).isEqualTo(404);
            JsonNode empty = body(owner.get(path));
            assertThat(empty.get("complete").asBoolean()).isFalse();
            assertThat(empty.get("base").get("protein").isNull()).isTrue();
            assertThat(empty.get("people").asInt()).isEqualTo(2);
            assertThat(owner.json("PUT", path, macroRequest("-1", "80", "12", 1)).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", path, macroRequest("1.0001", "80", "12", 1)).statusCode()).isEqualTo(400);
            assertThat(owner.json("PUT", path, macroRequest("10000000000000", "80", "12", 1)).statusCode()).isEqualTo(400);
            assertThat(owner.get(path + "?people=0").statusCode()).isEqualTo(400);
            assertThat(owner.get(path + "?people=1.5").statusCode()).isEqualTo(400);
            var saved = member.json("PUT", path, macroRequest("20", "80", "12", 1));
            assertThat(saved.statusCode()).isEqualTo(200);
            JsonNode complete = body(saved);
            assertThat(complete.get("recipeRevision").asLong()).isEqualTo(2);
            assertThat(complete.get("complete").asBoolean()).isTrue();
            assertThat(complete.get("estimated").asBoolean()).isFalse();
            JsonNode four = body(owner.get(path + "?people=4"));
            assertThat(four.get("baseDisplay").get("protein").asText()).isEqualTo("20.0");
            assertThat(four.get("perServing").get("protein").asText()).isEqualTo("10.0");
            assertThat(four.get("perServing").get("carbohydrate").asText()).isEqualTo("40.0");
            assertThat(four.get("perServing").get("fat").asText()).isEqualTo("6.0");
            assertThat(four.get("selected").get("protein").asText()).isEqualTo("40.0");
            assertThat(four.get("selected").get("carbohydrate").asText()).isEqualTo("160.0");
            assertThat(four.get("selected").get("fat").asText()).isEqualTo("24.0");
            assertThat(owner.json("PUT", path, macroRequest("21", "80", "12", 1)).statusCode()).isEqualTo(409);

            JsonNode incomplete = body(owner.json("PUT", path, macroRequest("20", "80", null, 2)));
            assertThat(incomplete.get("complete").asBoolean()).isFalse();
            assertThat(incomplete.get("perServing").get("fat").isNull()).isTrue();
            JsonNode zero = body(member.json("PUT", path, macroRequest("20", "80", "0", 3)));
            assertThat(zero.get("complete").asBoolean()).isTrue();
            assertThat(zero.get("base").get("fat").asText()).isEqualTo("0");
            assertThat(zero.get("perServing").get("fat").asText()).isEqualTo("0.0");

            assertThat(owner.json("PUT", recipePath, recipeRequest("Rice for four", "4", lines, 4L)).statusCode()).isEqualTo(200);
            JsonNode stale = body(member.get(path + "?people=4"));
            assertThat(stale.get("complete").asBoolean()).isFalse();
            assertThat(stale.get("needsReview").asBoolean()).isTrue();
            assertThat(stale.get("reviewedBaseServings").asInt()).isEqualTo(2);
            assertThat(stale.get("base").get("protein").asText()).isEqualTo("20");
            assertThat(stale.get("perServing").isNull()).isTrue();
            assertThat(stale.get("selected").isNull()).isTrue();
            JsonNode reviewed = body(member.json("PUT", path + "?people=8", macroRequest("40", "160", "0", 5)));
            assertThat(reviewed.get("complete").asBoolean()).isTrue();
            assertThat(reviewed.get("reviewedBaseServings").asInt()).isEqualTo(4);
            assertThat(reviewed.get("selected").get("protein").asText()).isEqualTo("80.0");
            assertThat(owner.json("PUT", recipePath, recipeRequest("More rice", "4",
                    java.util.List.of(recipeLine(rice, "250")), 6L)).statusCode()).isEqualTo(200);
            assertThat(body(owner.get(path)).get("needsReview").asBoolean()).isTrue();
            assertThat(body(member.json("PUT", path, macroRequest("45", "170", "0", 7))).get("complete").asBoolean()).isTrue();
            assertThat(owner.json("POST", recipePath + "/archive", Map.of("expectedRevision", 8)).statusCode()).isEqualTo(200);
            assertThat(owner.json("PUT", path, macroRequest("50", "170", "0", 9)).statusCode()).isEqualTo(409);
            assertThat(body(owner.get(path)).get("base").get("protein").asText()).isEqualTo("45");
        }
    }

    @Test
    void concurrentMacroEditsRejectAStaleRecipeRevision() throws Exception {
        try (Client owner = new Client(); Client member = new Client()) {
            owner.registerAndLogin(email("macro-concurrent-owner"));
            member.registerAndLogin(email("macro-concurrent-member"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Concurrent macros", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long id = body(owner.json("POST", "/api/recipes", recipeRequest("Rice", "2",
                    java.util.List.of(recipeLine(rice, "200")), null))).get("id").asLong();
            String path = "/api/recipes/" + id + "/macros";
            var first = CompletableFuture.supplyAsync(() -> saveMacroFor(owner, path, "20"));
            var second = CompletableFuture.supplyAsync(() -> saveMacroFor(member, path, "24"));
            assertThat(java.util.List.of(first.join(), second.join())).containsExactlyInAnyOrder(200, 409);
            JsonNode profile = body(owner.get(path));
            assertThat(profile.get("recipeRevision").asLong()).isEqualTo(2);
            assertThat(profile.get("base").get("protein").asText()).isIn("20", "24");
        }
    }

    private int saveMacroFor(Client client, String path, String protein) {
        try {
            return client.json("PUT", path, macroRequest(protein, "80", "12", 1)).statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, Object> macroRequest(String protein, String carbohydrate, String fat, long revision) {
        Map<String, Object> request = new java.util.HashMap<>();
        request.put("protein", protein);
        request.put("carbohydrate", carbohydrate);
        request.put("fat", fat);
        request.put("expectedRevision", revision);
        return request;
    }

    @Test
    void confirmsCookingAtomicallyAndReturnsOriginalReceiptOnRetry() throws Exception {
        try (Client owner = new Client(); Client member = new Client(); Client outsider = new Client()) {
            owner.registerAndLogin(email("cook-owner"));
            member.registerAndLogin(email("cook-member"));
            outsider.registerAndLogin(email("cook-outsider"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Cooking home", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long peas = body(owner.json("POST", "/api/ingredients", Map.of("name", "Peas", "unit", "GRAM"))).get("id").asLong();
            long eggs = body(owner.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE"))).get("id").asLong();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            long lateRice = receiveBatch(owner, rice, "500", today, today.plusDays(10));
            long earlyRice = receiveBatch(owner, rice, "150", today, today.plusDays(2));
            long expiredRice = receiveBatch(owner, rice, "1000", today.minusDays(2), today.minusDays(1));
            long peaBatch = receiveBatch(owner, peas, "250", today, null);
            long eggBatch = receiveBatch(owner, eggs, "3", today, null);
            var lines = java.util.List.of(recipeLine(rice, "200"), recipeLine(peas, "100"));
            long id = body(owner.json("POST", "/api/recipes", recipeRequest("Rice and peas", "2", lines, null))).get("id").asLong();
            String path = "/api/recipes/" + id + "/cook";
            String key = UUID.randomUUID().toString();
            assertThat(outsider.json("POST", path, cookRequest(4, 1, key)).statusCode()).isEqualTo(404);
            assertThat(owner.json("POST", path, cookRequest(4, 2, key)).statusCode()).isEqualTo(409);
            assertThat(owner.json("POST", path, cookRequest(6, 1, key)).statusCode()).isEqualTo(409);
            assertThat(owner.json("POST", path, Map.of("people", 1.5, "expectedRevision", 1, "requestKey", key)).statusCode()).isEqualTo(400);
            assertThat(owner.json("POST", path, Map.of("people", 4, "requestKey", key)).statusCode()).isEqualTo(400);
            long eggRecipe = body(owner.json("POST", "/api/recipes", recipeRequest("Egg recipe", "2",
                    java.util.List.of(recipeLine(eggs, "1")), null))).get("id").asLong();
            assertThat(owner.json("POST", "/api/recipes/" + eggRecipe + "/cook", cookRequest(1, 1, key)).statusCode()).isEqualTo(409);
            verifyBalance(earlyRice, "150", 1);
            verifyBalance(lateRice, "500", 1);
            verifyBalance(peaBatch, "250", 1);
            verifyBalance(eggBatch, "3", 1);

            HttpResponse<String> confirmed = member.json("POST", path, cookRequest(4, 1, key));
            assertThat(confirmed.statusCode()).isEqualTo(200);
            JsonNode receipt = body(confirmed);
            assertThat(receipt.get("people").asInt()).isEqualTo(4);
            JsonNode riceLine = receipt.get("ingredients").get(0);
            assertThat(riceLine.get("consumedQuantity").asText()).isEqualTo("400");
            assertThat(riceLine.get("remainingUsableQuantity").asText()).isEqualTo("250");
            assertThat(riceLine.get("batches").get(0).get("batchId").asLong()).isEqualTo(earlyRice);
            assertThat(riceLine.get("batches").get(0).get("consumedQuantity").asText()).isEqualTo("150");
            assertThat(riceLine.get("batches").get(1).get("batchId").asLong()).isEqualTo(lateRice);
            assertThat(riceLine.get("batches").get(1).get("consumedQuantity").asText()).isEqualTo("250");
            assertThat(receipt.get("ingredients").get(1).get("consumedQuantity").asText()).isEqualTo("200");
            assertThat(receipt.get("ingredients").get(1).get("remainingUsableQuantity").asText()).isEqualTo("50");
            verifyBalance(earlyRice, "0", 2);
            verifyBalance(lateRice, "250", 2);
            verifyBalance(peaBatch, "50", 2);
            verifyBalance(expiredRice, "1000", 1);
            assertThat(stockMovements.findAllByBatch_Id(earlyRice)).anySatisfy(movement -> {
                assertThat(movement.getKind()).isEqualTo(StockMovementKind.COOKING);
                assertThat(movement.getCookingSession().getId()).isEqualTo(receipt.get("id").asLong());
                assertThat(movement.getActor().getEmail()).contains("cook-member");
            });
            assertThat(body(owner.json("POST", path, cookRequest(4, 1, key)))).isEqualTo(receipt);
            assertThat(owner.json("POST", path, cookRequest(2, 1, key)).statusCode()).isEqualTo(409);
            assertThat(owner.json("POST", "/api/recipes/" + eggRecipe + "/cook", cookRequest(4, 1, key)).statusCode()).isEqualTo(409);
            assertThat(owner.json("PUT", "/api/recipes/" + id, recipeRequest("Edited rice", "2", lines, 1L)).statusCode()).isEqualTo(200);
            assertThat(owner.json("POST", "/api/stock/batches/" + lateRice + "/corrections", correction("300", "250", "Counted again")).statusCode()).isEqualTo(200);
            assertThat(body(member.json("POST", path, cookRequest(4, 1, key)))).isEqualTo(receipt);
            assertThat(owner.json("POST", path, cookRequest(4, 1, UUID.randomUUID().toString())).statusCode()).isEqualTo(409);
            verifyBalance(lateRice, "300", 3);
            verifyBalance(earlyRice, "0", 2);
            verifyBalance(peaBatch, "50", 2);
        }
    }

    @Test
    void cookingRollsBackEveryDeductionAndRequestReservationWhenAMovementFails() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("cook-rollback"));
            owner.json("POST", "/api/households", Map.of("name", "Rollback home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long peas = body(owner.json("POST", "/api/ingredients", Map.of("name", "Peas", "unit", "GRAM"))).get("id").asLong();
            long riceBatch = receiveBatch(owner, rice, "200", LocalDate.now(ZoneOffset.UTC), null);
            long peaBatch = receiveBatch(owner, peas, "100", LocalDate.now(ZoneOffset.UTC), null);
            long id = body(owner.json("POST", "/api/recipes", recipeRequest("Rice and peas", "2",
                    java.util.List.of(recipeLine(rice, "200"), recipeLine(peas, "100")), null))).get("id").asLong();
            String key = UUID.randomUUID().toString();
            String path = "/api/recipes/" + id + "/cook";
            // Deliberately fail the second cooking movement after the first deduction was written.
            jdbc.execute("ALTER TABLE stock_movements ADD CONSTRAINT test_cook_failure CHECK (kind <> 'COOKING' OR batch_id <> " + peaBatch + ")");
            try {
                assertThat(owner.json("POST", path, cookRequest(2, 1, key)).statusCode()).isEqualTo(500);
                verifyBalance(riceBatch, "200", 1);
                verifyBalance(peaBatch, "100", 1);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cooking_sessions WHERE request_key = ?", Long.class, key)).isZero();
            } finally {
                jdbc.execute("ALTER TABLE stock_movements DROP CONSTRAINT test_cook_failure");
            }
            assertThat(owner.json("POST", path, cookRequest(2, 1, key)).statusCode()).isEqualTo(200);
            verifyBalance(riceBatch, "0", 2);
            verifyBalance(peaBatch, "0", 2);
        }
    }

    @Test
    void concurrentCooksCompeteForStockAndConcurrentRetriesDeductOnlyOnce() throws Exception {
        try (Client owner = new Client(); Client member = new Client()) {
            owner.registerAndLogin(email("cook-concurrent-owner"));
            member.registerAndLogin(email("cook-concurrent-member"));
            JsonNode household = body(owner.json("POST", "/api/households", Map.of("name", "Concurrent cooking", "timezone", "UTC")));
            member.json("POST", "/api/households/join", Map.of("joinId", household.get("joinId").asText()));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long batch = receiveBatch(owner, rice, "100", LocalDate.now(ZoneOffset.UTC), null);
            var lines = java.util.List.of(recipeLine(rice, "100"));
            long firstRecipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice one", "1", lines, null))).get("id").asLong();
            long secondRecipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice two", "1", lines, null))).get("id").asLong();
            var first = CompletableFuture.supplyAsync(() -> cookFor(owner, firstRecipe, UUID.randomUUID().toString()));
            var second = CompletableFuture.supplyAsync(() -> cookFor(member, secondRecipe, UUID.randomUUID().toString()));
            assertThat(java.util.List.of(first.join().statusCode(), second.join().statusCode())).containsExactlyInAnyOrder(200, 409);
            verifyBalance(batch, "0", 2);

            long newBatch = receiveBatch(owner, rice, "100", LocalDate.now(ZoneOffset.UTC), null);
            String sharedKey = UUID.randomUUID().toString();
            var retryOne = CompletableFuture.supplyAsync(() -> cookFor(owner, firstRecipe, sharedKey));
            var retryTwo = CompletableFuture.supplyAsync(() -> cookFor(member, firstRecipe, sharedKey));
            assertThat(retryOne.join().statusCode()).isEqualTo(200);
            assertThat(retryTwo.join().statusCode()).isEqualTo(200);
            assertThat(body(retryOne.join())).isEqualTo(body(retryTwo.join()));
            verifyBalance(newBatch, "0", 2);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cooking_sessions WHERE request_key = ?", Long.class, sharedKey)).isEqualTo(1);
        }
    }

    private HttpResponse<String> cookFor(Client client, long recipe, String key) {
        try {
            return client.json("POST", "/api/recipes/" + recipe + "/cook", cookRequest(1, 1, key));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, Object> cookRequest(int people, long revision, String key) {
        return Map.of("people", people, "expectedRevision", revision, "requestKey", key);
    }

    @Test
    void previewsRecipeScalingAndExpiryOrderedStockWithoutMutatingBalances() throws Exception {
        try (Client owner = new Client(); Client outsider = new Client()) {
            owner.registerAndLogin(email("preview-owner"));
            outsider.registerAndLogin(email("preview-outsider"));
            owner.json("POST", "/api/households", Map.of("name", "Preview home", "timezone", "UTC"));
            outsider.json("POST", "/api/households", Map.of("name", "Other home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            long peas = body(owner.json("POST", "/api/ingredients", Map.of("name", "Peas", "unit", "GRAM"))).get("id").asLong();
            long eggs = body(owner.json("POST", "/api/ingredients", Map.of("name", "Eggs", "unit", "PIECE"))).get("id").asLong();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            long expired = receiveBatch(owner, rice, "1000", today.minusDays(2), today.minusDays(1));
            long undated = receiveBatch(owner, rice, "50", today, null);
            long later = receiveBatch(owner, rice, "450", today, today.plusDays(2));
            long first = receiveBatch(owner, rice, "150", today, today);
            long tied = receiveBatch(owner, rice, "50", today, today);
            long peaBatch = receiveBatch(owner, peas, "250", today, null);
            long eggBatch = receiveBatch(owner, eggs, "2", today, null);
            var lines = java.util.List.of(recipeLine(rice, "200"), recipeLine(peas, "100"));
            long recipe = body(owner.json("POST", "/api/recipes", recipeRequest("Rice and peas", "2", lines, null))).get("id").asLong();
            String path = "/api/recipes/" + recipe + "/availability";
            assertThat(outsider.get(path + "?people=2").statusCode()).isEqualTo(404);
            for (String invalid : java.util.List.of("0", "-1", "1.5", "abc", "2147483648", "")) {
                var response = owner.get(path + "?people=" + invalid);
                assertThat(response.statusCode()).isEqualTo(400);
                assertThat(body(response).get("fieldErrors").get(0).get("field").asText()).isEqualTo("people");
            }
            JsonNode one = body(owner.get(path + "?people=1"));
            assertThat(one.get("ingredients").get(0).get("requiredQuantity").asText()).isEqualTo("100");
            assertThat(one.get("ingredients").get(1).get("requiredQuantity").asText()).isEqualTo("50");
            JsonNode four = body(owner.get(path + "?people=4"));
            assertThat(four.get("readyToCook").asBoolean()).isTrue();
            JsonNode riceLine = four.get("ingredients").get(0);
            assertThat(riceLine.get("requiredQuantity").asText()).isEqualTo("400");
            assertThat(riceLine.get("usableQuantity").asText()).isEqualTo("700");
            JsonNode deductions = riceLine.get("deductions");
            assertThat(deductions.size()).isEqualTo(3);
            assertThat(deductions.get(0).get("batchId").asLong()).isEqualTo(first);
            assertThat(deductions.get(1).get("batchId").asLong()).isEqualTo(tied);
            assertThat(deductions.get(2).get("batchId").asLong()).isEqualTo(later);
            assertThat(deductions.get(2).get("quantity").asText()).isEqualTo("200");
            JsonNode six = body(owner.get(path + "?people=6"));
            assertThat(six.get("readyToCook").asBoolean()).isFalse();
            assertThat(six.get("ingredients").get(1).get("missingQuantity").asText()).isEqualTo("50");
            JsonNode seven = body(owner.get(path + "?people=7"));
            assertThat(seven.get("ingredients").get(0).get("deductions").get(3).get("batchId").asLong()).isEqualTo(undated);
            JsonNode three = body(owner.get(path + "?people=3"));
            assertThat(three.get("ingredients").get(0).get("requiredQuantity").asText()).isEqualTo("300");
            assertThat(body(owner.get("/api/recipes/" + recipe)).get("baseServings").asInt()).isEqualTo(2);

            long eggRecipe = body(owner.json("POST", "/api/recipes", recipeRequest("Egg recipe", "2",
                    java.util.List.of(recipeLine(eggs, "1")), null))).get("id").asLong();
            JsonNode half = body(owner.get("/api/recipes/" + eggRecipe + "/availability?people=1"));
            assertThat(half.get("readyToCook").asBoolean()).isFalse();
            assertThat(half.get("suggestedPeople").asInt()).isEqualTo(2);
            assertThat(half.get("ingredients").get(0).get("requiredQuantity").asText()).isEqualTo("0.5");
            assertThat(half.get("ingredients").get(0).get("deductions").size()).isZero();
            long fractionalRecipe = body(owner.json("POST", "/api/recipes", recipeRequest("Fractional recipe", "3",
                    java.util.List.of(recipeLine(rice, "1"), recipeLine(eggs, "1")), null))).get("id").asLong();
            JsonNode fractional = body(owner.get("/api/recipes/" + fractionalRecipe + "/availability?people=1"));
            assertThat(fractional.get("ingredients").get(0).get("requiredQuantity").asText()).isEqualTo("0.334");
            assertThat(fractional.get("ingredients").get(1).get("requiredQuantity").asText()).isEqualTo("1/3");
            verifyBalance(expired, "1000", 1);
            verifyBalance(undated, "50", 1);
            verifyBalance(later, "450", 1);
            verifyBalance(first, "150", 1);
            verifyBalance(tied, "50", 1);
            verifyBalance(peaBatch, "250", 1);
            verifyBalance(eggBatch, "2", 1);
        }
    }

    @Test
    void reviewedGeneratedRecipeCreatesIngredientsAndMacrosAtomically() throws Exception {
        try (Client owner = new Client()) {
            owner.registerAndLogin(email("generated-owner"));
            assertThat(owner.json("POST", "/api/recipes/generate", Map.of("dishName", "Rice", "baseServings", 2)).statusCode()).isEqualTo(403);
            owner.json("POST", "/api/households", Map.of("name", "Generated home", "timezone", "UTC"));
            long rice = body(owner.json("POST", "/api/ingredients", Map.of("name", "Rice", "unit", "GRAM"))).get("id").asLong();
            var request = new java.util.HashMap<String, Object>();
            request.put("title", "Rice and peas");
            request.put("baseServings", 2);
            request.put("instructions", "Cook together.");
            request.put("macros", Map.of("protein", 12.5, "carbohydrate", 55, "fat", 0));
            request.put("ingredients", java.util.List.of(Map.of("name", "Peas", "unit", "GRAM", "quantity", 100),
                    Map.of("name", "rice", "unit", "PIECE", "quantity", 2)));
            assertThat(owner.json("POST", "/api/recipes/generated", request).statusCode()).isEqualTo(409);
            assertThat(body(owner.get("/api/ingredients")).size()).isEqualTo(1);
            request.put("ingredients", java.util.List.of(Map.of("name", "rice", "unit", "GRAM", "quantity", 200),
                    Map.of("name", "Peas", "unit", "GRAM", "quantity", 100)));
            var response = owner.json("POST", "/api/recipes/generated", request);
            assertThat(response.statusCode()).isEqualTo(201);
            JsonNode recipe = body(response);
            assertThat(recipe.get("ingredients").get(0).get("ingredientId").asLong()).isEqualTo(rice);
            assertThat(body(owner.get("/api/ingredients")).size()).isEqualTo(2);
            String path = "/api/recipes/" + recipe.get("id").asLong();
            assertThat(body(owner.get(path)).get("macros").get("protein").asDouble()).isEqualTo(12.5);
            JsonNode nutrition = body(owner.get(path + "/macros"));
            assertThat(nutrition.get("estimated").asBoolean()).isTrue();
            assertThat(nutrition.get("base").get("protein").asText()).isEqualTo("12.5");
            long peas = recipe.get("ingredients").get(1).get("ingredientId").asLong();
            assertThat(owner.json("PUT", path, recipeRequest("Rice and peas", "3",
                    java.util.List.of(recipeLine(rice, "200"), recipeLine(peas, "100")), 1L)).statusCode()).isEqualTo(200);
            assertThat(body(owner.get(path)).get("macros").get("needsReview").asBoolean()).isTrue();
            assertThat(body(owner.get(path + "/macros")).get("selected").isNull()).isTrue();
        }
    }

    private int updateRecipe(Client client, long id, String title, java.util.List<Map<String, Object>> lines) {
        try {
            return client.json("PUT", "/api/recipes/" + id, recipeRequest(title, "2", lines, 1L)).statusCode();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, Object> recipeLine(long ingredient, String quantity) {
        return Map.of("ingredientId", ingredient, "quantity", quantity);
    }

    private Map<String, Object> recipeRequest(String title, String servings, java.util.List<Map<String, Object>> lines, Long revision) {
        Map<String, Object> request = new java.util.HashMap<>();
        request.put("title", title);
        request.put("baseServings", servings);
        request.put("instructions", "Cook the rice and peas.");
        request.put("ingredients", lines);
        if (revision != null) request.put("expectedRevision", revision);
        return request;
    }

    private Map<String, Object> receipt(long ingredientId, String quantity, LocalDate received, LocalDate expiry) {
        Map<String, Object> request = new java.util.HashMap<>();
        request.put("ingredientId", ingredientId);
        request.put("quantity", quantity);
        request.put("receivedOn", received.toString());
        if (expiry != null) request.put("expiresOn", expiry.toString());
        return request;
    }

    private long receiveBatch(Client client, long ingredientId, String quantity, LocalDate received, LocalDate expiry) {
        try {
            HttpResponse<String> response = client.json("POST", "/api/stock/batches", receipt(ingredientId, quantity, received, expiry));
            assertThat(response.statusCode()).isEqualTo(201);
            return body(response).get("id").asLong();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void reconcileReceipt(long batchId, String quantity, long actorId) {
        var movementList = stockMovements.findAllByBatch_Id(batchId);
        assertThat(movementList).hasSize(1);
        assertThat(movementList.getFirst().getKind()).isEqualTo(StockMovementKind.RECEIPT);
        assertThat(movementList.getFirst().getActor().getId()).isEqualTo(actorId);
        BigDecimal sum = movementList.stream().map(movement -> movement.getDeltaQty()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo(quantity);
        assertThat(stockBatches.findById(batchId).orElseThrow().getRemainingQty()).isEqualByComparingTo(sum);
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
