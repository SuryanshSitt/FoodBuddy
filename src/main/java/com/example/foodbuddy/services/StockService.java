package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.StockDtos;
import com.example.foodbuddy.models.*;
import com.example.foodbuddy.repositories.IngredientRepository;
import com.example.foodbuddy.repositories.StockBatchRepository;
import com.example.foodbuddy.repositories.StockMovementRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class StockService {
    private final HouseholdService households;
    private final IngredientRepository ingredients;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;

    public StockService(HouseholdService households, IngredientRepository ingredients,
                        StockBatchRepository batches, StockMovementRepository movements) {
        this.households = households;
        this.ingredients = ingredients;
        this.batches = batches;
        this.movements = movements;
    }

    @Transactional
    public StockDtos.Batch receive(String email, StockDtos.Receipt request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        Household household = member.getHousehold();
        Ingredient ingredient = ingredients.lockByIdAndHouseholdId(request.ingredientId(), household.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ingredient was not found."));
        BigDecimal quantity = request.quantity();
        if (ingredient.getUnit() == IngredientUnit.PIECE && quantity.stripTrailingZeros().scale() > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a whole number of pieces.");
        }
        StockBatch batch = batches.save(new StockBatch(ingredient, request.receivedOn(), request.expiresOn(), quantity));
        movements.save(new StockMovement(batch, StockMovementKind.RECEIPT, quantity, "Grocery receipt", member.getProfile()));
        return batchDetails(batch, today(household));
    }

    @Transactional(readOnly = true)
    public StockDtos.StockPage<StockDtos.Summary> list(String email, int page, int size) {
        Household household = households.currentMembership(email).getHousehold();
        LocalDate today = today(household);
        Page<Ingredient> catalog = ingredients.findAllByHousehold_IdOrderByNormalizedNameAsc(household.getId(), pagination(page, size));
        var ids = catalog.getContent().stream().map(Ingredient::getId).toList();
        Map<Long, StockBatchRepository.Totals> totals = ids.isEmpty() ? Map.of() : batches.totalsForIngredients(ids, today).stream()
                .collect(Collectors.toMap(StockBatchRepository.Totals::getIngredientId, Function.identity()));
        Page<StockDtos.Summary> summaries = catalog.map(ingredient -> {
            StockBatchRepository.Totals total = totals.get(ingredient.getId());
            return new StockDtos.Summary(ingredient.getId(), ingredient.getName(), ingredient.getUnit(),
                    number(total == null ? BigDecimal.ZERO : total.getTotalQty()),
                    number(total == null ? BigDecimal.ZERO : total.getUsableQty()));
        });
        return pageResult(summaries, today);
    }

    @Transactional(readOnly = true)
    public StockDtos.StockPage<StockDtos.Batch> listBatches(String email, int page, int size) {
        Household household = households.currentMembership(email).getHousehold();
        LocalDate today = today(household);
        Page<StockBatch> result = batches.findAllByIngredient_Household_IdOrderByReceivedOnDescIdDesc(household.getId(), pagination(page, size));
        return pageResult(result.map(batch -> batchDetails(batch, today)), today);
    }

    @Transactional(readOnly = true)
    public StockDtos.Batch getBatch(String email, Long id) {
        Household household = households.currentMembership(email).getHousehold();
        return batches.findByIdAndIngredient_Household_Id(id, household.getId())
                .map(batch -> batchDetails(batch, today(household)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock batch was not found."));
    }

    private StockDtos.Batch batchDetails(StockBatch batch, LocalDate today) {
        Ingredient ingredient = batch.getIngredient();
        return new StockDtos.Batch(batch.getId(), ingredient.getId(), ingredient.getName(), ingredient.getUnit(),
                number(batch.getRemainingQty()), batch.getReceivedOn(), batch.getExpiresOn(), batch.isExpired(today));
    }

    private LocalDate today(Household household) {
        return LocalDate.now(ZoneId.of(household.getTimezone()));
    }

    private String number(BigDecimal quantity) {
        return quantity.stripTrailingZeros().toPlainString();
    }

    private PageRequest pagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid page number and page size from 1 to 100.");
        }
        return PageRequest.of(page, size);
    }

    private <T> StockDtos.StockPage<T> pageResult(Page<T> page, LocalDate today) {
        return new StockDtos.StockPage<>(page.getContent(), page.getNumber(), page.getTotalPages(), page.getTotalElements(), today);
    }
}
