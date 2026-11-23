package com.caljoy.nutrition;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.client.RestClient;

/**
 * Food name and quantity in → calories + macros out via Gemini (text only).
 *
 * <p>Results are clamped so a hallucinated number cannot get through. Non-food returns zeros.
 */
public class FoodCalories {

    /** Pure fat is 9 kcal/g, so nothing edible beats ~900 kcal per 100 g / 100 ml. */
    private static final int MAX_KCAL_PER_100 = 900;

    /** One item's estimated nutrition for the given portion. */
    public record Nutrition(int calories, double proteinG, double carbsG, double fatG) {
        public static final Nutrition ZERO = new Nutrition(0, 0, 0, 0);
    }

    private static final String PROMPT = """
            Estimate the nutrition content of each food item in the list.

            - Return kilocalories (kcal), never kilojoules. 1 kcal = 4.184 kJ.
            - Also return protein_g, carbs_g and fat_g for the SAME portion (grams).
            - "amount" is already in grams (g) or millilitres (ml); use it as given.
            - Use standard nutrition reference values for the food as it is normally eaten.
            - Assume the food is prepared and ready to eat unless the name says otherwise.
              "rice" means cooked rice (~130 kcal/100 g), not dry rice (~360 kcal/100 g).
              "chicken" means cooked chicken. "pasta" means cooked pasta.
              This distinction matters more than any other in this task - dry weight and cooked
              weight differ by a factor of three.
            - For a generic name, use the ordinary version: "juice" is ordinary fruit juice,
              "milk" is regular dairy milk, "bread" is plain wheat bread.
            - Water, black coffee, plain tea and diet soft drinks are 0 for all fields.
            - If an entry is not a food or drink at all, return 0 for all fields.
            - Round kcal to a whole number. Round macros to one decimal place.
            - Return exactly one result per input item, echoing its "index".
            """;

    private final ObjectMapper mapper;
    private final GeminiClient gemini;

    public FoodCalories(String apiKey, String model, RestClient.Builder restClientBuilder, ObjectMapper mapper) {
        this.mapper = mapper;
        this.gemini = new GeminiClient(apiKey, model, restClientBuilder, mapper, Duration.ofSeconds(60));
    }

    /** Returns one nutrition estimate per input item, same order. */
    public List<Nutrition> estimateList(List<FoodVision.Item> items) {
        if (items == null || items.isEmpty()) return List.of();
        return join(items, parse(gemini.generate(request(items), "text")));
    }

    private ObjectNode request(List<FoodVision.Item> items) {
        ArrayNode list = mapper.createArrayNode();
        for (int i = 0; i < items.size(); i++) {
            FoodVision.Item it = items.get(i);
            list.addObject().put("index", i).put("name", it.name())
                    .put("amount", it.amount()).put("unit", it.unit());
        }

        ObjectNode root = mapper.createObjectNode();
        root.putArray("contents").addObject().put("role", "user").putArray("parts")
                .addObject().put("text", PROMPT + "\nItems:\n" + list.toPrettyString());

        ObjectNode config = root.putObject("generationConfig");
        config.put("responseMimeType", "application/json");
        config.set("responseJsonSchema", schema());
        return root;
    }

    private ObjectNode schema() {
        ObjectNode item = mapper.createObjectNode().put("type", "object");
        ObjectNode props = item.putObject("properties");
        props.putObject("index").put("type", "integer");
        props.putObject("kcal").put("type", "integer");
        props.putObject("protein_g").put("type", "number");
        props.putObject("carbs_g").put("type", "number");
        props.putObject("fat_g").put("type", "number");
        item.putArray("required")
            .add("index").add("kcal").add("protein_g").add("carbs_g").add("fat_g");
        item.put("additionalProperties", false);

        ObjectNode s = mapper.createObjectNode().put("type", "object");
        ObjectNode arr = s.putObject("properties").putObject("items").put("type", "array");
        arr.set("items", item);
        s.putArray("required").add("items");
        s.put("additionalProperties", false);
        return s;
    }

    private Map<Integer, Nutrition> parse(String text) {
        Map<Integer, Nutrition> byIndex = new LinkedHashMap<>();
        try {
            JsonNode array = mapper.readTree(text).path("items");
            if (!array.isArray()) return byIndex;
            for (JsonNode raw : array) {
                if (!raw.path("index").isNumber()) continue;
                byIndex.put(
                    raw.path("index").asInt(),
                    new Nutrition(
                        (int) Math.round(raw.path("kcal").asDouble(0)),
                        raw.path("protein_g").asDouble(0),
                        raw.path("carbs_g").asDouble(0),
                        raw.path("fat_g").asDouble(0)
                    )
                );
            }
            return byIndex;
        } catch (tools.jackson.core.JacksonException e) {
            throw new FoodVision.Failed("model did not return valid JSON: " + FoodVision.cut(text), e);
        }
    }

    private List<Nutrition> join(List<FoodVision.Item> items, Map<Integer, Nutrition> byIndex) {
        List<Nutrition> out = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            out.add(clamp(byIndex.getOrDefault(i, Nutrition.ZERO), items.get(i).amount()));
        }
        return List.copyOf(out);
    }

    /** Cap kcal and macros to physically plausible values for the portion size. */
    static Nutrition clamp(Nutrition nutrition, int amount) {
        if (nutrition == null || nutrition.calories() <= 0) return Nutrition.ZERO;
        int kcalCeiling = (int) Math.round(amount / 100.0 * MAX_KCAL_PER_100);
        int kcal = Math.min(Math.max(nutrition.calories(), 0), kcalCeiling);
        double protein = clampMacro(nutrition.proteinG(), amount);
        double carbs = clampMacro(nutrition.carbsG(), amount);
        double fat = clampMacro(nutrition.fatG(), amount);
        return new Nutrition(kcal, protein, carbs, fat);
    }

    private static double clampMacro(double grams, int amount) {
        if (!Double.isFinite(grams) || grams <= 0) return 0;
        // A macro cannot weigh more than the edible portion itself.
        double capped = Math.min(grams, amount);
        return Math.round(capped * 10.0) / 10.0;
    }
}
