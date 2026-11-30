package com.caljoy.demo;

import static com.caljoy.model.enums.Gender.FEMALE;
import static com.caljoy.model.enums.Gender.MALE;
import static com.caljoy.model.enums.NutritionGoal.INCREASE_MUSCLE;
import static com.caljoy.model.enums.NutritionGoal.LOSE_WEIGHT;
import static com.caljoy.model.enums.NutritionGoal.NUTRITION_BALANCE;
import static com.caljoy.model.enums.StreakChallengeStatus.COMPLETED;
import static com.caljoy.model.enums.StreakChallengeStatus.FAILED;
import static com.caljoy.model.enums.StreakChallengeStatus.ONGOING;
import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.caljoy.demo.DemoPersona.Meal;
import com.caljoy.demo.DemoPersona.Portion;
import com.caljoy.demo.DemoPersona.Slot;
import com.caljoy.demo.DemoPersona.Workout;

// The demo cast. Everyone signs in with <key>@demo.calojoy.test / 123456.
// The walkthrough accounts leave today empty so the live demo starts fresh; Jeannie is
// one 10-day challenge day and about 20 XP away from her next level.
final class DemoPersonas {

    private DemoPersonas() {}

    // Foods missing from FOOD_REFERENCE: kcal, protein, carbs, fat per 100 g
    static final Map<String, double[]> CUSTOM_FOODS = Map.ofEntries(
        Map.entry("Bubble milk tea", new double[] {70, 0.6, 12.5, 2.0}),
        Map.entry("Roti", new double[] {264, 9.6, 46, 4.4}),
        Map.entry("Chicken tikka masala", new double[] {148, 12.5, 5.5, 8.6}),
        Map.entry("Paneer", new double[] {321, 25, 3.6, 25}),
        Map.entry("Masala chai", new double[] {45, 1.8, 6.5, 1.5}),
        Map.entry("Miso soup", new double[] {40, 3, 4, 1.2}),
        Map.entry("Onigiri", new double[] {176, 3.5, 37, 1.5}),
        Map.entry("Gyudon", new double[] {165, 7, 20, 6}),
        Map.entry("Choco Robot", new double[] {540, 7, 58, 31}),
        Map.entry("Meat on the bone", new double[] {250, 26, 0, 16}),
        Map.entry("Dorayaki", new double[] {284, 6.5, 58, 3.3}),
        Map.entry("Diet Coke", new double[] {0.4, 0, 0.1, 0}),
        Map.entry("Hunny", new double[] {304, 0.3, 82.4, 0}),
        Map.entry("Feastables bar", new double[] {560, 7, 50, 37}),
        Map.entry("Tacos", new double[] {226, 9, 20, 12}),
        Map.entry("Big Mac", new double[] {257, 12, 20, 15}),
        Map.entry("Cola", new double[] {42, 0, 10.6, 0}),
        Map.entry("Christmas cookie", new double[] {480, 5, 65, 22}),
        Map.entry("Krabby Patty", new double[] {250, 13, 24, 11})
    );

    static List<DemoPersona> all() {
        return List.of(
            // ---- walkthrough personas ----
            new DemoPersona("jeannie", "Jeannie", FEMALE, "2001-03-15", 163, 53, NUTRITION_BALANCE, "Sydney", 56)
                .eats((d, date) -> 0.95, DemoPersonas::balancedWithBoba, (d, r) -> around(r, 1.0, 0.07))
                .moves((d, date, r) -> {
                    List<Workout> day = new ArrayList<>();
                    if (on(date, MONDAY)) {
                        day.add(workout("pickleball", "10:00", 90, 4.0, "Monday pickleball"));
                    }
                    if (on(date, WEDNESDAY, SATURDAY) && chance(r, 0.6)) {
                        double km = between(r, 3.0, 5.0);
                        day.add(workout("walking", "18:30", km, km * 12));
                    }
                    return day;
                })
                .streak(25, 50, COMPLETED)
                .streak(10, 9, ONGOING)
                .restsToday()
                .readyToLevelUp(),

            new DemoPersona("kelvin", "Kelvin", MALE, "1999-08-02", 172, 75, INCREASE_MUSCLE, "Sydney", 42)
                .eats((d, date) -> 0.85, DemoPersonas::gym, (d, r) -> around(r, 1.0, 0.1))
                .logs(Slot.DINNER, 0.65)
                .moves((d, date, r) -> {
                    if (!on(date, TUESDAY, THURSDAY)) {
                        return List.of();
                    }
                    return List.of(
                        workout("treadmill", "18:40", between(r, 2.0, 3.0), (double) between(r, 15, 20)),
                        workout("weight_training", "19:00", between(r, 16, 20), (double) between(r, 8, 12))
                    );
                })
                .streak(10, 30, COMPLETED)
                .restsToday(),

            new DemoPersona("harish", "Harish", MALE, "1998-11-20", 170, 78, INCREASE_MUSCLE, "Sydney", 49)
                .eats((d, date) -> 0.9, DemoPersonas::indian, (d, r) -> around(r, 1.02, 0.08))
                .moves((d, date, r) -> {
                    if (on(date, MONDAY, WEDNESDAY, FRIDAY)
                            || (on(date, SATURDAY) && chance(r, 0.5))) {
                        return List.of(workout(
                            "weight_training", on(date, SATURDAY) ? "09:00" : "07:00",
                            between(r, 18, 22), (double) between(r, 8, 12)));
                    }
                    return List.of();
                })
                .streak(10, 40, COMPLETED)
                .streak(25, 9, ONGOING)
                .restsToday(),

            new DemoPersona("winston", "Winston", MALE, "2000-05-09", 175, 80, LOSE_WEIGHT, "Sydney", 42)
                .weights(84.0, 82.5, 81.0, 80.0)
                .eats((d, date) -> 0.8, DemoPersonas::western,
                    (d, r) -> around(r, 1.3 - 0.3 * Math.min(1, d / 35.0), 0.08))
                .moves((d, date, r) -> {
                    boolean planned = on(date, TUESDAY, SATURDAY) || (d > 21 && on(date, THURSDAY));
                    if (!planned || !chance(r, 0.7)) {
                        return List.of();
                    }
                    if (chance(r, 0.4)) {
                        double km = between(r, 4.0, 6.0);
                        return List.of(workout("walking", "07:00", km, km * 12));
                    }
                    double km = between(r, 3.0, 5.0);
                    return List.of(workout("jogging", "07:00", km, km * 7));
                })
                .streak(10, 20, FAILED, 4)
                .restsToday(),

            // ---- everyone else ----
            new DemoPersona("lebron", "LeBron James", MALE, "1984-12-30", 206, 113, INCREASE_MUSCLE, "Los Angeles", 70)
                .avatar("proud:purple:0,0")
                .eats((d, date) -> 0.9, DemoPersonas::tacoTuesday, (d, r) -> around(r, 1.0, 0.08))
                .moves((d, date, r) -> {
                    List<Workout> day = new ArrayList<>();
                    if (on(date, SUNDAY)) {
                        day.add(workout("yoga", "09:00", 45, null, "Recovery day"));
                        return day;
                    }
                    day.add(workout("basketball", "10:00", between(r, 90, 120), (double) between(r, 20, 35)));
                    if (on(date, MONDAY, WEDNESDAY, FRIDAY)) {
                        day.add(workout("weight_training", "16:00", between(r, 16, 20), (double) between(r, 8, 12)));
                    }
                    return day;
                })
                .streak(25, 40, COMPLETED)
                .streak(50, 12, ONGOING),

            new DemoPersona("jordan", "Michael Jordan", MALE, "1963-02-17", 198, 98, NUTRITION_BALANCE, "Chicago", 90)
                .avatar("focused:coral:0,0")
                .eats((d, date) -> 0.5, DemoPersonas::balanced, (d, r) -> around(r, 1.05, 0.1))
                .moves((d, date, r) -> {
                    if (on(date, SATURDAY, SUNDAY) || (on(date, WEDNESDAY) && chance(r, 0.6))) {
                        return List.of(workout("golf", "07:30", 18, (double) between(r, 230, 280), "One more round"));
                    }
                    return on(date, TUESDAY, THURSDAY)
                        ? List.of(workout("basketball", "06:00", 60, (double) between(r, 10, 25)))
                        : List.of();
                }),

            new DemoPersona("doraemon", "Doraemon", MALE, "2012-09-03", 129.3, 129.3, LOSE_WEIGHT, "Tokyo", 200)
                .avatar("excited:blue:0,0")
                .eats((d, date) -> 0.95, DemoPersonas::dorayaki, (d, r) -> around(r, 1.4, 0.1)),

            new DemoPersona("ronald", "Ronald McDonald", MALE, "1963-01-01", 180, 85, LOSE_WEIGHT, "Chicago", 60)
                .avatar("excited:#e4002b:0,0")
                .eats((d, date) -> 0.9, DemoPersonas::happyMeal, (d, r) -> around(r, 1.25, 0.1))
                .moves((d, date, r) -> {
                    if (on(date, SATURDAY, SUNDAY) && chance(r, 0.7)) {
                        return List.of(workout("dancing", "14:00", between(r, 30, 60), null, "Birthday party"));
                    }
                    return chance(r, 0.2)
                        ? List.of(workout("walking", "12:30", between(r, 1.0, 2.0), 20.0, "To the drive-thru"))
                        : List.of();
                })
                .streak(10, 20, FAILED, 3),

            new DemoPersona("trump", "Donald Trump", MALE, "1946-06-14", 190, 102, LOSE_WEIGHT, "Washington DC", 70)
                .avatar("proud:#ffa94d:0,0")
                .eats((d, date) -> 0.9, DemoPersonas::fastFood, (d, r) -> around(r, 1.35, 0.1))
                .moves((d, date, r) -> on(date, SATURDAY, SUNDAY) && chance(r, 0.7)
                    ? List.of(workout("golf", "09:00", 18, 240.0))
                    : List.of()),

            new DemoPersona("santa", "Santa Claus", MALE, "1823-12-24", 175, 120, LOSE_WEIGHT, "Helsinki", 100)
                .avatar("calm:#d42426:0,0")
                .eats((d, date) -> 0.8, DemoPersonas::cookiesAndMilk, (d, r) -> around(r, 1.3, 0.1))
                .moves((d, date, r) -> {
                    if (d % 7 == 4) {
                        double km = between(r, 15.0, 20.0);
                        return List.of(workout("walking", "22:00", km, km * 13, "Delivery practice"));
                    }
                    return on(date, SUNDAY) && chance(r, 0.5)
                        ? List.of(workout("skiing", "10:00", between(r, 5.0, 10.0), 60.0))
                        : List.of();
                }),

            new DemoPersona("mario", "Mario", MALE, "1981-07-09", 155, 89, NUTRITION_BALANCE, "New York", 50)
                .avatar("excited:#e52521:0,0")
                .eats((d, date) -> 0.8, DemoPersonas::pastaAndMushrooms, (d, r) -> around(r, 1.05, 0.08))
                .moves((d, date, r) -> {
                    List<Workout> day = new ArrayList<>();
                    if (chance(r, 0.85)) {
                        day.add(workout("jump_rope", "08:00", between(r, 500, 800), 10.0, "Wahoo!"));
                    }
                    if (on(date, SATURDAY)) {
                        double km = between(r, 4.0, 6.0);
                        day.add(workout("running", "09:00", km, km * 6, "Speedrun"));
                    }
                    return day;
                })
                .streak(25, 15, ONGOING),

            new DemoPersona("spongebob", "SpongeBob SquarePants", MALE, "1986-07-14", 120, 40, NUTRITION_BALANCE, "Gold Coast", 200)
                .avatar("excited:yellow:0,0")
                .eats((d, date) -> 1, DemoPersonas::krabbyPatty, (d, r) -> around(r, 1.0, 0.05))
                .moves((d, date, r) -> {
                    List<Workout> day = new ArrayList<>();
                    day.add(workout("swimming", "07:00", between(r, 800, 1200), 30.0, "I'm ready!"));
                    if (on(date, SATURDAY, SUNDAY)) {
                        day.add(workout("walking", "15:00", between(r, 2.0, 4.0), 45.0, "Jellyfishing"));
                    }
                    return day;
                })
                .streak(50, 150, COMPLETED)
                .streak(50, 40, ONGOING),

            new DemoPersona("barbie", "Barbie", FEMALE, "1959-03-09", 175, 55, NUTRITION_BALANCE, "Los Angeles", 90)
                .avatar("excited:pink:0,0")
                .eats((d, date) -> 0.9, DemoPersonas::balanced, (d, r) -> around(r, 1.0, 0.05))
                .moves((d, date, r) -> {
                    List<Workout> day = new ArrayList<>();
                    if (on(date, MONDAY, WEDNESDAY, FRIDAY)) {
                        day.add(workout("pilates", "07:30", 45, null));
                    }
                    if (on(date, SATURDAY)) {
                        day.add(workout("dancing", "20:00", 90, null, "Dance party at the Dreamhouse"));
                    }
                    if (on(date, SUNDAY) && chance(r, 0.7)) {
                        day.add(workout("surfing", "09:00", 60, null, "Malibu"));
                    }
                    return day;
                })
                .streak(25, 70, COMPLETED)
                .streak(10, 6, ONGOING),

            new DemoPersona("gates", "Bill Gates", MALE, "1955-10-28", 178, 75, NUTRITION_BALANCE, "Seattle", 100)
                .avatar("curious:blue:0,0")
                .eats((d, date) -> 0.7, DemoPersonas::cheeseburgers, (d, r) -> around(r, 1.05, 0.08))
                .moves((d, date, r) -> {
                    if (on(date, SATURDAY, SUNDAY)) {
                        return chance(r, 0.8)
                            ? List.of(workout("tennis", "09:00", between(r, 60, 90), 2.0))
                            : List.of();
                    }
                    double km = between(r, 4.0, 5.0);
                    return chance(r, 0.8)
                        ? List.of(workout("treadmill", "06:30", km, km * 11, "Watching a lecture"))
                        : List.of();
                })
                .streak(10, 25, COMPLETED),

            new DemoPersona("timcook", "Tim Cook", MALE, "1960-11-01", 180, 75, NUTRITION_BALANCE, "San Francisco", 110)
                .avatar("calm:rainbow:0,0")
                .eats((d, date) -> 0.85, DemoPersonas::gym, (d, r) -> around(r, 0.95, 0.05))
                .moves((d, date, r) -> {
                    if (on(date, SATURDAY)) {
                        double km = between(r, 40.0, 60.0);
                        return List.of(workout("cycling", "06:00", km, km * 2.6));
                    }
                    if (on(date, SUNDAY)) {
                        double km = between(r, 10.0, 15.0);
                        return chance(r, 0.7)
                            ? List.of(workout("hiking", "07:00", km, km * 18, "Yosemite"))
                            : List.of();
                    }
                    return List.of(workout("weight_training", "05:00", between(r, 16, 20), (double) between(r, 8, 12),
                        "Inbox at 3:45, gym at 5"));
                })
                .streak(50, 80, COMPLETED),

            new DemoPersona("mrbeast", "MrBeast", MALE, "1998-05-07", 196, 100, LOSE_WEIGHT, "New York", 40)
                .avatar("surprised:#3aa0ff:0,0")
                .eats((d, date) -> isBeastDay(d) ? 1 : 0.15, DemoPersonas::feastables, (d, r) -> around(r, 1.2, 0.2))
                .moves((d, date, r) -> {
                    if (isBeastDay(d)) {
                        return List.of(
                            workout("running", "07:00", 20, 110.0, "Last to stop running wins $10,000"),
                            workout("swimming", "10:00", 3000, 70.0),
                            workout("cycling", "14:00", 40, 90.0));
                    }
                    return chance(r, 0.1)
                        ? List.of(workout("walking", "12:00", 3, 36.0))
                        : List.of();
                })
                .streak(10, 33, FAILED, 2),

            new DemoPersona("pooh", "Winnie Pooh", MALE, "1926-10-14", 90, 40, LOSE_WEIGHT, "London", 90)
                .avatar("calm:#f5b700:0,0")
                .eats((d, date) -> 0.85, DemoPersonas::hunny, (d, r) -> around(r, 1.3, 0.1))
                .moves((d, date, r) -> chance(r, 0.4)
                    ? List.of(workout("walking", "10:00", between(r, 1.0, 2.0), 30.0, "Stoutness exercises"))
                    : List.of()),

            new DemoPersona("killua", "Killua Zoldyck", MALE, "2011-07-07", 158, 45, INCREASE_MUSCLE, "Osaka", 60)
                .avatar("focused:#c9d6e3:0,0")
                .eats((d, date) -> 0.75, DemoPersonas::chocoRobot, (d, r) -> around(r, 1.05, 0.1))
                .moves((d, date, r) -> {
                    if (on(date, MONDAY, WEDNESDAY, FRIDAY, SUNDAY) && chance(r, 0.8)) {
                        double km = between(r, 15.0, 20.0);
                        return List.of(workout("running", "05:30", km, km * 4, "Godspeed"));
                    }
                    if (chance(r, 0.6)) {
                        return List.of(workout("martial_arts", "15:00", 60, 5.0));
                    }
                    return List.of();
                }),

            new DemoPersona("luffy", "Monkey D. Luffy", MALE, "2007-05-05", 174, 64, INCREASE_MUSCLE, "Kobe", 45)
                .avatar("excited:#e63946:0,0")
                .eats((d, date) -> 0.95, DemoPersonas::meat, (d, r) -> around(r, 1.8, 0.15))
                .moves((d, date, r) -> on(date, MONDAY, WEDNESDAY, FRIDAY) && chance(r, 0.7)
                    ? List.of(workout("boxing", "17:00", between(r, 30, 60), (double) between(r, 3, 10),
                        "Gomu Gomu no Pistol"))
                    : List.of())
        );
    }

    // [requester, receiver, status]
    static final List<String[]> FRIENDSHIPS = List.of(
        new String[] {"jeannie", "kelvin", "ACCEPTED"},
        new String[] {"jeannie", "winston", "ACCEPTED"},
        new String[] {"jeannie", "harish", "ACCEPTED"},
        new String[] {"kelvin", "winston", "ACCEPTED"},
        new String[] {"kelvin", "harish", "ACCEPTED"},
        new String[] {"winston", "harish", "ACCEPTED"},
        new String[] {"barbie", "jeannie", "ACCEPTED"},
        new String[] {"ronald", "trump", "ACCEPTED"},
        new String[] {"santa", "doraemon", "ACCEPTED"},
        new String[] {"mario", "spongebob", "ACCEPTED"},
        new String[] {"doraemon", "pooh", "ACCEPTED"},
        new String[] {"killua", "luffy", "ACCEPTED"},
        new String[] {"mrbeast", "luffy", "ACCEPTED"},
        new String[] {"gates", "timcook", "ACCEPTED"},
        new String[] {"lebron", "jordan", "REJECTED"},
        new String[] {"mrbeast", "jeannie", "PENDING"},
        new String[] {"ronald", "jeannie", "PENDING"},
        new String[] {"trump", "jeannie", "PENDING"},
        new String[] {"spongebob", "kelvin", "PENDING"}
    );

    // ---- diets: one full day of meals, before scaling to the appetite ----

    static List<Meal> balanced(int day, Random r) {
        List<Meal> meals = new ArrayList<>();
        meals.add(pick(r,
            meal(Slot.BREAKFAST, "08:00", "oats", 50, "whole_milk", 200, "banana", 100),
            meal(Slot.BREAKFAST, "07:45", "whole_wheat_bread", 80, "egg", 100, "avocado", 50),
            meal(Slot.BREAKFAST, "08:15", "greek_yogurt", 200, "granola", 40, "blueberry", 80)));
        meals.add(pick(r,
            meal(Slot.LUNCH, "12:30", "chicken_breast", 150, "brown_rice", 180, "broccoli", 100),
            meal(Slot.LUNCH, "12:15", "salmon", 120, "quinoa", 150, "spinach", 80),
            meal(Slot.LUNCH, "12:45", "tofu", 150, "rice_noodles", 200, "carrot", 60, "cabbage", 80)));
        if (r.nextBoolean()) {
            meals.add(pick(r,
                meal(Slot.SNACK, "15:30", "apple", 150),
                meal(Slot.SNACK, "15:30", "almonds", 25),
                meal(Slot.SNACK, "16:00", "banana", 120)));
        }
        meals.add(pick(r,
            meal(Slot.DINNER, "19:00", "beef", 130, "sweet_potato", 200, "green_beans", 100),
            meal(Slot.DINNER, "19:15", "shrimp", 150, "white_rice", 180, "zucchini", 100),
            meal(Slot.DINNER, "18:45", "chicken_thigh", 150, "pasta", 180, "tomato", 100)));
        return meals;
    }

    static List<Meal> balancedWithBoba(int day, Random r) {
        List<Meal> meals = balanced(day, r);
        if (chance(r, 0.2)) {
            meals.add(meal(Slot.SNACK, "15:00", "Bubble milk tea", 500));
        }
        return meals;
    }

    static List<Meal> gym(int day, Random r) {
        return new ArrayList<>(List.of(
            pick(r,
                meal(Slot.BREAKFAST, "07:30", "oats", 80, "protein_powder", 30, "banana", 120),
                meal(Slot.BREAKFAST, "07:30", "egg", 150, "whole_wheat_bread", 80, "avocado", 40)),
            pick(r,
                meal(Slot.LUNCH, "12:30", "chicken_breast", 200, "white_rice", 250, "broccoli", 120),
                meal(Slot.LUNCH, "12:30", "turkey_breast", 180, "brown_rice", 220, "green_beans", 100),
                meal(Slot.LUNCH, "13:00", "tuna", 150, "pasta", 200, "tomato", 100)),
            pick(r,
                meal(Slot.SNACK, "16:00", "protein_powder", 35, "whole_milk", 300),
                meal(Slot.SNACK, "16:00", "greek_yogurt", 250, "almonds", 30)),
            pick(r,
                meal(Slot.DINNER, "20:30", "beef_steak", 200, "potato", 250, "asparagus", 100),
                meal(Slot.DINNER, "20:30", "salmon", 180, "sweet_potato", 220, "kale", 80),
                meal(Slot.DINNER, "20:00", "chicken_thigh", 200, "white_rice", 200, "cabbage", 100))));
    }

    static List<Meal> indian(int day, Random r) {
        return new ArrayList<>(List.of(
            pick(r,
                meal(Slot.BREAKFAST, "06:30", "oats", 70, "whole_milk", 250, "protein_powder", 30),
                meal(Slot.BREAKFAST, "08:00", "egg", 150, "Roti", 80, "Masala chai", 200)),
            pick(r,
                meal(Slot.LUNCH, "12:30", "Chicken tikka masala", 280, "white_rice", 220),
                meal(Slot.LUNCH, "13:00", "lentils", 250, "Roti", 120, "plain_yogurt", 150)),
            pick(r,
                meal(Slot.SNACK, "16:30", "protein_powder", 35, "skim_milk", 300),
                meal(Slot.SNACK, "16:30", "peanuts", 35, "banana", 120)),
            pick(r,
                meal(Slot.DINNER, "19:30", "Paneer", 120, "Roti", 120, "spinach", 150),
                meal(Slot.DINNER, "19:30", "chicken_breast", 220, "chickpeas", 150, "Roti", 80),
                meal(Slot.DINNER, "20:00", "Chicken tikka masala", 250, "brown_rice", 200))));
    }

    // Junk food fades out over Winston's first five weeks
    static List<Meal> western(int day, Random r) {
        double junk = Math.max(0.1, 0.8 - day / 50.0);
        List<Meal> meals = new ArrayList<>();
        meals.add(chance(r, junk)
            ? meal(Slot.BREAKFAST, "08:00", "bagel", 100, "cream_cheese", 30)
            : meal(Slot.BREAKFAST, "07:45", "oats", 50, "skim_milk", 200, "strawberry", 100));
        meals.add(chance(r, junk)
            ? meal(Slot.LUNCH, "12:30", "hamburger", 220, "french_fries", 120)
            : meal(Slot.LUNCH, "12:30", "chicken_breast", 150, "lettuce", 100, "tomato", 100, "whole_wheat_bread", 60));
        if (r.nextBoolean()) {
            meals.add(chance(r, junk)
                ? meal(Slot.SNACK, "21:30", "potato_chips", 50)
                : meal(Slot.SNACK, "15:30", "apple", 150));
        }
        meals.add(chance(r, junk)
            ? meal(Slot.DINNER, "19:30", "pizza_margherita", 300)
            : meal(Slot.DINNER, "19:00", "salmon", 150, "potato", 200, "broccoli", 100));
        return meals;
    }

    static List<Meal> japanese(int day, Random r) {
        List<Meal> meals = new ArrayList<>();
        meals.add(pick(r,
            meal(Slot.BREAKFAST, "07:00", "white_rice", 200, "egg", 60, "Miso soup", 200),
            meal(Slot.BREAKFAST, "07:15", "white_bread", 80, "egg", 100, "whole_milk", 200)));
        meals.add(pick(r,
            meal(Slot.LUNCH, "12:30", "Onigiri", 220, "chicken_thigh", 100),
            meal(Slot.LUNCH, "12:30", "ramen_noodles", 120, "pork_loin", 100)));
        if (chance(r, 0.4)) {
            meals.add(pick(r,
                meal(Slot.SNACK, "15:30", "banana", 120),
                meal(Slot.SNACK, "15:30", "plain_yogurt", 150)));
        }
        meals.add(pick(r,
            meal(Slot.DINNER, "19:00", "white_rice", 250, "salmon", 150, "spinach", 80, "Miso soup", 200),
            meal(Slot.DINNER, "19:30", "Gyudon", 450)));
        return meals;
    }

    static List<Meal> chocoRobot(int day, Random r) {
        List<Meal> meals = japanese(day, r);
        meals.add(meal(Slot.SNACK, "15:00", "Choco Robot", 60));
        return meals;
    }

    static List<Meal> meat(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "07:00", "Meat on the bone", 400, "egg", 150),
            meal(Slot.LUNCH, "12:00", "Meat on the bone", 500, "white_rice", 300),
            meal(Slot.SNACK, "15:00", "Meat on the bone", 300),
            meal(Slot.DINNER, "19:00", "beef_steak", 400, "chicken_thigh", 300, "white_rice", 300)));
    }

    static List<Meal> dorayaki(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "08:00", "Dorayaki", 160, "whole_milk", 200),
            pick(r,
                meal(Slot.LUNCH, "12:30", "Dorayaki", 240),
                meal(Slot.LUNCH, "12:30", "white_rice", 200, "egg", 100)),
            meal(Slot.SNACK, "15:00", "Dorayaki", 160),
            meal(Slot.DINNER, "19:00", "white_rice", 200, "Miso soup", 200, "Dorayaki", 80)));
    }

    static List<Meal> hunny(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "08:00", "Hunny", 60, "white_bread", 60),
            meal(Slot.SNACK, "11:00", "Hunny", 50),
            meal(Slot.LUNCH, "12:30", "Hunny", 80, "whole_milk", 200),
            meal(Slot.DINNER, "18:30", "Hunny", 60, "white_bread", 80, "butter", 10)));
    }

    static List<Meal> feastables(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "06:30", "Feastables bar", 60, "banana", 120),
            meal(Slot.LUNCH, "12:00", "hamburger", 250, "french_fries", 150),
            meal(Slot.SNACK, "16:00", "Feastables bar", 60),
            meal(Slot.DINNER, "20:00", "pizza_margherita", 350)));
    }

    // LeBron: high-protein days, tacos every so often
    static List<Meal> tacoTuesday(int day, Random r) {
        List<Meal> meals = gym(day, r);
        if (day % 7 == 2) {
            meals.add(meal(Slot.DINNER, "19:00", "Tacos", 350, "guacamole", 60));
        }
        return meals;
    }

    // Ronald McDonald: the whole menu, every day
    static List<Meal> happyMeal(int day, Random r) {
        List<Meal> meals = new ArrayList<>();
        meals.add(meal(Slot.BREAKFAST, "08:00", "egg", 60, "bagel", 90, "Cola", 300));
        meals.add(pick(r,
            meal(Slot.LUNCH, "12:30", "Big Mac", 220, "french_fries", 120, "Cola", 500),
            meal(Slot.LUNCH, "12:30", "chicken_nuggets", 180, "french_fries", 120, "Cola", 500)));
        if (chance(r, 0.5)) {
            meals.add(meal(Slot.SNACK, "15:30", "ice_cream", 150));
        }
        meals.add(meal(Slot.DINNER, "19:00", "Big Mac", 220, "apple", 100));
        return meals;
    }

    static List<Meal> fastFood(int day, Random r) {
        List<Meal> meals = new ArrayList<>();
        if (r.nextBoolean()) {
            meals.add(meal(Slot.BREAKFAST, "08:30", "bacon", 50, "egg", 100, "Diet Coke", 355));
        }
        meals.add(pick(r,
            meal(Slot.LUNCH, "13:00", "hamburger", 250, "french_fries", 150, "Diet Coke", 355),
            meal(Slot.LUNCH, "13:00", "chicken_nuggets", 200, "french_fries", 120, "Diet Coke", 355)));
        meals.add(meal(Slot.SNACK, "21:00", "ice_cream", 150));
        meals.add(pick(r,
            meal(Slot.DINNER, "19:00", "beef_steak", 300, "ketchup", 30, "potato", 200, "Diet Coke", 355),
            meal(Slot.DINNER, "19:00", "pizza_margherita", 300, "Diet Coke", 355)));
        return meals;
    }

    // Santa: cookies and milk, every night is practice for the big one
    static List<Meal> cookiesAndMilk(int day, Random r) {
        List<Meal> meals = balanced(day, r);
        meals.add(meal(Slot.SNACK, "21:00", "Christmas cookie", 100, "whole_milk", 300));
        return meals;
    }

    // Mario: pasta, pizza and (power-up) mushrooms
    static List<Meal> pastaAndMushrooms(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "07:30", "whole_wheat_bread", 60, "egg", 100),
            pick(r,
                meal(Slot.LUNCH, "12:30", "pasta", 220, "tomato", 120, "mushroom", 80),
                meal(Slot.LUNCH, "12:30", "pizza_margherita", 300)),
            meal(Slot.SNACK, "16:00", "mushroom", 100),
            meal(Slot.DINNER, "19:30", "pasta", 200, "mushroom", 100, "parmesan_cheese", 20)));
    }

    // SpongeBob: Krabby Patties, steady as clockwork
    static List<Meal> krabbyPatty(int day, Random r) {
        return new ArrayList<>(List.of(
            meal(Slot.BREAKFAST, "07:30", "oats", 40, "whole_milk", 150),
            meal(Slot.LUNCH, "12:00", "Krabby Patty", 200, "spinach", 60),
            meal(Slot.DINNER, "18:30", "Krabby Patty", 150, "carrot", 80)));
    }

    // Bill Gates: cheeseburger lunches and Diet Coke
    static List<Meal> cheeseburgers(int day, Random r) {
        List<Meal> meals = new ArrayList<>();
        meals.add(pick(r,
            meal(Slot.BREAKFAST, "07:30", "oats", 50, "skim_milk", 200),
            meal(Slot.BREAKFAST, "07:30", "whole_wheat_bread", 60, "egg", 100)));
        meals.add(chance(r, 0.5)
            ? meal(Slot.LUNCH, "12:30", "hamburger", 220, "cheddar_cheese", 20, "Diet Coke", 355)
            : meal(Slot.LUNCH, "12:30", "chicken_breast", 150, "brown_rice", 150, "Diet Coke", 355));
        meals.add(pick(r,
            meal(Slot.DINNER, "19:00", "salmon", 150, "potato", 200, "broccoli", 100),
            meal(Slot.DINNER, "19:00", "pasta", 180, "tomato", 100, "parmesan_cheese", 15)));
        return meals;
    }

    // ---- helpers ----

    private static boolean isBeastDay(int day) {
        return day % 10 == 3;
    }

    static Meal meal(Slot slot, String time, Object... foodsAndGrams) {
        List<Portion> portions = new ArrayList<>();
        for (int i = 0; i < foodsAndGrams.length; i += 2) {
            portions.add(new Portion(
                (String) foodsAndGrams[i],
                ((Number) foodsAndGrams[i + 1]).doubleValue()));
        }
        return new Meal(slot, LocalTime.parse(time), portions);
    }

    static Workout workout(String activity, String time, double detail1, Double detail2) {
        return workout(activity, time, detail1, detail2, null);
    }

    static Workout workout(String activity, String time, double detail1, Double detail2, String notes) {
        return new Workout(activity, LocalTime.parse(time), detail1, detail2, notes);
    }

    @SafeVarargs
    static <T> T pick(Random r, T... options) {
        return options[r.nextInt(options.length)];
    }

    static boolean chance(Random r, double probability) {
        return r.nextDouble() < probability;
    }

    static boolean on(LocalDate date, DayOfWeek... days) {
        return Arrays.asList(days).contains(date.getDayOfWeek());
    }

    // counts and minutes
    static int between(Random r, int min, int max) {
        return min + r.nextInt(max - min + 1);
    }

    // distances, to one decimal
    static double between(Random r, double min, double max) {
        return Math.round((min + r.nextDouble() * (max - min)) * 10) / 10.0;
    }

    static double around(Random r, double mean, double spread) {
        return mean + r.nextGaussian() * spread;
    }
}
