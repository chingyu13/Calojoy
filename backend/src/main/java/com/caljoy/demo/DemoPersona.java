package com.caljoy.demo;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;
import com.caljoy.model.enums.StreakChallengeStatus;

// One demo user: profile, how often they log, what they eat and how they move.
// Days are counted from the day they joined (day 0).
class DemoPersona {

    enum Slot { BREAKFAST, LUNCH, SNACK, DINNER }

    // food is a FOOD_REFERENCE name, or a key of DemoPersonas.CUSTOM_FOODS
    record Portion(String food, double grams) {}

    record Meal(Slot slot, LocalTime time, List<Portion> portions) {}

    record Workout(String activity, LocalTime time, double detail1, Double detail2, String notes) {}

    // FAILED challenges break after activeDays; the others ignore it
    record Streak(long target, int startDaysAgo, StreakChallengeStatus status, int activeDays) {}

    interface Chance { double at(int day, LocalDate date); }

    interface Meals { List<Meal> on(int day, Random random); }

    // eaten calories / daily target, before skipped meals are dropped
    interface Appetite { double at(int day, Random random); }

    interface Workouts { List<Workout> on(int day, LocalDate date, Random random); }

    final String key;
    final String name;
    final Gender gender;
    final LocalDate dateOfBirth;
    final double heightCm;
    final NutritionGoal goal;
    final String city;
    final int joinedDaysAgo;

    // spread evenly from joining to today; the last one is the current weight
    List<Double> weightsKg = new ArrayList<>();
    Chance foodChance = (day, date) -> 0;
    Meals meals = (day, random) -> List.of();
    Appetite appetite = (day, random) -> 1;
    Map<Slot, Double> slotChance = new EnumMap<>(Slot.class);
    Workouts workouts = (day, date, random) -> List.of();
    List<Streak> streaks = new ArrayList<>();
    // nothing is logged today, so a live demo starts from an empty day
    boolean restsToday;
    // lifetime XP ends LEVEL_UP_GAP short of the next level
    boolean readyToLevelUp;
    // profile picture, "mood:tone:x,y" (AvatarRequest); null keeps the default face
    String avatar;

    DemoPersona(
            String key,
            String name,
            Gender gender,
            String dateOfBirth,
            double heightCm,
            double weightKg,
            NutritionGoal goal,
            String city,
            int joinedDaysAgo) {

        this.key = key;
        this.name = name;
        this.gender = gender;
        this.dateOfBirth = LocalDate.parse(dateOfBirth);
        this.heightCm = heightCm;
        this.weightsKg.add(weightKg);
        this.goal = goal;
        this.city = city;
        this.joinedDaysAgo = joinedDaysAgo;
    }

    DemoPersona weights(Double... weightsKg) {
        this.weightsKg = List.of(weightsKg);
        return this;
    }

    DemoPersona eats(Chance chance, Meals meals, Appetite appetite) {
        this.foodChance = chance;
        this.meals = meals;
        this.appetite = appetite;
        return this;
    }

    // chance that a planned meal of this slot is actually logged
    DemoPersona logs(Slot slot, double chance) {
        slotChance.put(slot, chance);
        return this;
    }

    DemoPersona moves(Workouts workouts) {
        this.workouts = workouts;
        return this;
    }

    DemoPersona streak(long target, int startDaysAgo, StreakChallengeStatus status) {
        return streak(target, startDaysAgo, status, 0);
    }

    DemoPersona streak(long target, int startDaysAgo, StreakChallengeStatus status, int activeDays) {
        streaks.add(new Streak(target, startDaysAgo, status, activeDays));
        return this;
    }

    DemoPersona avatar(String avatar) {
        this.avatar = avatar;
        return this;
    }

    DemoPersona restsToday() {
        this.restsToday = true;
        return this;
    }

    DemoPersona readyToLevelUp() {
        this.readyToLevelUp = true;
        return this;
    }
}
