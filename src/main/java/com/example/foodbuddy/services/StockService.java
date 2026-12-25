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
import java.util.Objects;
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
        BigDecimal quantity = QuantityUnit.normalize(request.quantity(), request.quantityUnit(), ingredient.getUnit(), false);
        return recordReceipt(member, ingredient, quantity, request.receivedOn(), request.expiresOn());
    }

    StockDtos.Batch recordReceipt(HouseholdMember member, Ingredient ingredient, BigDecimal quantity, LocalDate receivedOn, LocalDate expiresOn) {
        StockBatch batch = batches.save(new StockBatch(ingredient, receivedOn, expiresOn, quantity));
        movements.save(new StockMovement(batch, StockMovementKind.RECEIPT, quantity, "Grocery receipt", member.getProfile()));
        return batchDetails(batch, today(member.getHousehold()));
    }

    @Transactional
    public StockDtos.Batch correct(String email, Long id, StockDtos.Correction request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        StockBatch batch = lockBatch(id, member.getHousehold().getId());
        requireWholePieces(batch.getIngredient(), request.balance());
        if (batch.getRemainingQty().compareTo(request.expectedBalance()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock balance changed. Refresh the batch before correcting it.");
        }
        if (batch.getRemainingQty().compareTo(request.balance()) == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a corrected balance different from the current balance.");
        }
        BigDecimal delta = batch.changeBalance(request.balance());
        movements.save(new StockMovement(batch, StockMovementKind.CORRECTION, delta, request.reason().strip(), member.getProfile()));
        return batchDetails(batch, today(member.getHousehold()));
    }

    @Transactional
    public StockDtos.Batch discard(String email, Long id, StockDtos.Discard request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        StockBatch batch = lockBatch(id, member.getHousehold().getId());
        requireWholePieces(batch.getIngredient(), request.quantity());
        if (request.quantity().compareTo(batch.getRemainingQty()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Discard quantity exceeds the current batch balance.");
        }
        BigDecimal delta = batch.changeBalance(batch.getRemainingQty().subtract(request.quantity()));
        movements.save(new StockMovement(batch, StockMovementKind.DISCARD, delta, request.reason().strip(), member.getProfile()));
        return batchDetails(batch, today(member.getHousehold()));
    }

    @Transactional
    public StockDtos.Batch editDates(String email, Long id, StockDtos.DateEdit request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        StockBatch batch = lockBatch(id, member.getHousehold().getId());
        if (!batch.getReceivedOn().equals(request.expectedReceivedOn()) || !Objects.equals(batch.getExpiresOn(), request.expectedExpiresOn())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch dates changed. Refresh the batch before editing them.");
        }
        if (batch.getReceivedOn().equals(request.receivedOn()) && Objects.equals(batch.getExpiresOn(), request.expiresOn())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Change at least one batch date.");
        }
        StockMovement movement = StockMovement.dateEdit(batch, request.receivedOn(), request.expiresOn(), request.reason().strip(), member.getProfile());
        batch.changeDates(request.receivedOn(), request.expiresOn());
        movements.save(movement);
        return batchDetails(batch, today(member.getHousehold()));
    }

    @Transactional(readOnly = true)
    public StockDtos.StockPage<StockDtos.Movement> listMovements(String email, int page, int size) {
        Household household = households.currentMembership(email).getHousehold();
        Page<StockMovement> result = movements.findAllByBatch_Ingredient_Household_IdOrderByCreatedAtDescIdDesc(household.getId(), pagination(page, size));
        return pageResult(result.map(this::movementDetails), today(household));
    }

    private StockBatch lockBatch(Long id, Long householdId) {
        Long ingredientId = batches.findIngredientIdByBatchAndHousehold(id, householdId)
                .orElseThrow(this::batchNotFound);
        // Read the batch balance only after acquiring the same ingredient lock used by receipts.
        ingredients.lockByIdAndHouseholdId(ingredientId, householdId).orElseThrow(this::batchNotFound);
        return batches.findByIdAndIngredient_Household_Id(id, householdId).orElseThrow(this::batchNotFound);
    }

    private void requireWholePieces(Ingredient ingredient, BigDecimal quantity) {
        if (ingredient.getUnit().isFractionalPiece(quantity)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a whole number of pieces.");
        }
    }

    private ResponseStatusException batchNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock batch was not found.");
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
                .orElseThrow(this::batchNotFound);
    }

    private StockDtos.Movement movementDetails(StockMovement movement) {
        StockBatch batch = movement.getBatch();
        StockDtos.DateChange dateChange = movement.getKind() == StockMovementKind.DATE_EDIT
                ? new StockDtos.DateChange(movement.getPreviousReceivedOn(), movement.getPreviousExpiresOn(),
                movement.getUpdatedReceivedOn(), movement.getUpdatedExpiresOn()) : null;
        return new StockDtos.Movement(movement.getId(), batch.getId(), batch.getIngredient().getName(), batch.getIngredient().getUnit(),
                movement.getKind(), number(movement.getDeltaQty()), movement.getReason(), movement.getActor().getEmail(), movement.getCreatedAt(), dateChange);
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
