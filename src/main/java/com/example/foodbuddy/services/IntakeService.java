package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.IntakeDtos;
import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.models.*;
import com.example.foodbuddy.repositories.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;

@Service
public class IntakeService {
    private final HouseholdService households;
    private final HouseholdMemberRepository members;
    private final ProfileRepository profiles;
    private final RecipeRepository recipes;
    private final DishMacroRepository macros;
    private final IntakeEntryRepository entries;
    private final NutrientGoalService goals;

    public IntakeService(HouseholdService households, HouseholdMemberRepository members, ProfileRepository profiles,
                         RecipeRepository recipes, DishMacroRepository macros, IntakeEntryRepository entries, NutrientGoalService goals) {
        this.households = households;
        this.members = members;
        this.profiles = profiles;
        this.recipes = recipes;
        this.macros = macros;
        this.entries = entries;
        this.goals = goals;
    }

    @Transactional
    public IntakeDtos.Entry create(String email, IntakeDtos.Create request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        Household household = member.getHousehold();
        validateDate(request.consumptionDate(), household.getTimezone());
        Recipe recipe = recipes.lockByIdAndHouseholdId(request.recipeId(), household.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe was not found."));
        if (recipe.isArchived() || recipe.getRevision() != request.expectedRecipeRevision().longValueExact()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recipe changed or was archived. Reload it before logging a portion.");
        }
        DishMacro macro = macros.findById(recipe.getId()).filter(DishMacro::isComplete)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Complete and review the recipe nutrition before logging a portion."));
        IntakeEntry entry = entries.save(new IntakeEntry(member.getProfile(), recipe, macro, request.portions(), request.consumptionDate()));
        return details(entry, IntakeNutrition.from(entry, entry.getPortions()));
    }

    @Transactional(readOnly = true)
    public IntakeDtos.Day list(String email, LocalDate date) {
        Profile profile = profiles.findByEmail(email).orElseThrow(this::unauthorized);
        var dayEntries = entries.findAllByProfile_IdAndConsumptionDateOrderByIdDesc(profile.getId(), date);
        var details = new ArrayList<IntakeDtos.Entry>();
        IntakeNutrition daily = IntakeNutrition.zero();
        for (IntakeEntry entry : dayEntries) {
            IntakeNutrition consumed = IntakeNutrition.from(entry, entry.getPortions());
            daily = daily.add(consumed);
            details.add(details(entry, consumed));
        }
        return new IntakeDtos.Day(date, details, daily.display(), goals.progress(profile.getId(), date, daily));
    }

    @Transactional
    public IntakeDtos.Entry update(String email, Long id, IntakeDtos.Update request) {
        Profile profile = profiles.lockByEmail(email).orElseThrow(this::unauthorized);
        IntakeEntry entry = ownedEntry(profile, id, request.expectedRevision().longValueExact());
        String timezone = members.findByProfile_Id(profile.getId()).map(member -> member.getHousehold().getTimezone())
                .orElse(request.timezone());
        validateDate(request.consumptionDate(), timezone);
        entry.correct(request.portions(), request.consumptionDate());
        return details(entry, IntakeNutrition.from(entry, entry.getPortions()));
    }

    @Transactional
    public void delete(String email, Long id, long expectedRevision) {
        Profile profile = profiles.lockByEmail(email).orElseThrow(this::unauthorized);
        entries.delete(ownedEntry(profile, id, expectedRevision));
    }

    private IntakeEntry ownedEntry(Profile profile, Long id, long expectedRevision) {
        IntakeEntry entry = entries.findByIdAndProfile_Id(id, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diary entry was not found."));
        if (entry.getRevision() != expectedRevision) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Diary entry changed. Reload the latest diary before editing it.");
        }
        return entry;
    }

    private void validateDate(LocalDate date, String timezone) {
        ZoneId zone;
        try {
            if (timezone == null || timezone.isBlank()) throw new DateTimeException("Missing timezone");
            zone = ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid local timezone.");
        }
        if (date.isAfter(LocalDate.now(zone))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Consumption date cannot be in the future.");
        }
    }

    private IntakeDtos.Entry details(IntakeEntry entry, IntakeNutrition consumed) {
        MacroDtos.Totals base = new MacroDtos.Totals(number(entry.getBaseProtein()), number(entry.getBaseCarbohydrate()), number(entry.getBaseFat()));
        return new IntakeDtos.Entry(entry.getId(), entry.getRecipe().getId(), entry.getRecipeRevision(), entry.getDishName(),
                entry.getBaseServings(), number(entry.getPortions()), entry.getConsumptionDate(), entry.getRevision(), base,
                IntakeNutrition.from(entry, BigDecimal.ONE).display(), consumed.display());
    }

    private String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again.");
    }
}
