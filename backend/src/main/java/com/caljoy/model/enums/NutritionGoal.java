package com.caljoy.model.enums;

// Each goal scales the maintenance intake (BMR * 1.2) and sets its own
// protein, fat and weekly-burn ratios.
// See docs/business_logic/1_User_Profile__Nutrition_Target.md.
public enum NutritionGoal {
    //                 intake  protein  fat    weekly burn
    //                 factor  g/kg     share  share of intake
    NUTRITION_BALANCE(1.00,   0.8,     0.30,  0.10),
    LOSE_WEIGHT(      0.85,   1.6,     0.25,  0.20),
    GAIN_WEIGHT(      1.15,   1.2,     0.30,  0.10),
    INCREASE_MUSCLE(  1.10,   2.0,     0.25,  0.15);

    public final double intakeFactor;
    public final double proteinPerKg;
    public final double fatShare;
    public final double weeklyBurnShare;

    NutritionGoal(double intakeFactor, double proteinPerKg, double fatShare, double weeklyBurnShare) {
        this.intakeFactor = intakeFactor;
        this.proteinPerKg = proteinPerKg;
        this.fatShare = fatShare;
        this.weeklyBurnShare = weeklyBurnShare;
    }

    // Users saved before goals existed have no goal; treat them as balanced.
    public static NutritionGoal orDefault(NutritionGoal goal) {
        return goal == null ? NUTRITION_BALANCE : goal;
    }
}
