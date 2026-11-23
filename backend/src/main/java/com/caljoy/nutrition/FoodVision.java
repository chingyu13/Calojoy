package com.caljoy.nutrition;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.web.client.RestClient;

/**
 * Photo of a meal in → food names and quantities out (Gemini vision).
 *
 * <p>Empty list = no food in the image (valid). {@link Failed} = the call itself failed.
 */
public class FoodVision {

    /** One detected food. {@code unit} is {@code "g"} (solid) or {@code "ml"} (liquid). */
    public record Item(String name, int amount, String unit) {
        // Compact constructor: runs before fields are assigned (Java record feature).
        public Item {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("blank name");
            if (amount <= 0) throw new IllegalArgumentException("amount must be > 0");
        }
        public String quantity() { return amount + unit; }
    }

    /** Thrown when Gemini fails or returns something unusable. */
    public static class Failed extends RuntimeException {
        public Failed(String m) { super(m); }
        public Failed(String m, Throwable c) { super(m, c); }
    }

    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_AMOUNT = 5_000;

    private static final String PROMPT = """
            Identify every distinct food or drink item in this image.

            NOT FOOD
            - If the image contains no edible food or drink at all, return an empty list.
            - People, pets, scenery, screenshots, documents, empty plates and empty containers are
              not food. Do not guess a meal that is not there.

            NAMING
            - Use the common everyday name a person would type when logging a meal:
              "rice", "beef", "orange juice", "flat white".
            - Lowercase English, at most three words. No brand names. No adjectives that do not
              change what the food is ("delicious", "homemade", "fresh").
            - If you cannot tell the specific kind, use the GENERAL term. An unidentifiable juice is
              "juice", not "apple juice". An unidentifiable white fish is "fish", not "barramundi".
              A mixed leafy salad is "salad". A correct general term always beats a specific guess.
            - Name the food as it is eaten, not by its ingredients: fried rice is one item
              ("fried rice"), not rice + egg + oil. Split into separate items only when the
              components are visibly separate on the plate.

            QUANTITY
            - amount = the edible portion actually visible, as served.
            - unit = "g" for solids and semi-solids, "ml" for liquids and drinks.
            - Judge size against the container and any reference objects: a dinner plate is about
              26 cm, a fork about 19 cm, a mug about 350 ml, a soft drink can 375 ml.
            - Exclude inedible parts: bones, shells, peel, packaging, plate, cutlery.
            - If an item is clearly present but its amount is genuinely unreadable, give a typical
              single serving rather than dropping the item.

            DEDUPLICATION
            - Merge repeats of the same food into one entry with the amounts added together.
            """;

    private final ObjectMapper mapper;
    private final GeminiClient gemini;

    public FoodVision(String apiKey, String model, RestClient.Builder restClientBuilder, ObjectMapper mapper) {
        this.mapper = mapper;
        this.gemini = new GeminiClient(apiKey, model, restClientBuilder, mapper, Duration.ofSeconds(20));
    }

    /** Empty list when the image contains no food. */
    public List<Item> estimate(byte[] image) {
        if (image == null || image.length == 0) throw new Failed("image is empty");
        if (image.length > MAX_IMAGE_BYTES) throw new Failed("image is too large");
        // Pipeline: image → JSON body → POST → extract text → parse into Item list
        return parse(gemini.generate(request(image, mimeType(image)), "image"));
    }

    /** Build the Gemini request JSON (prompt + base64 image + output schema). */
    private ObjectNode request(byte[] image, String mime) {
        ObjectNode root = mapper.createObjectNode();
        var parts = root.putArray("contents").addObject().putArray("parts");
        parts.addObject().put("text", PROMPT);
        parts.addObject().putObject("inline_data")
                .put("mime_type", mime)
                // Gemini needs the image as base64 text, not raw bytes in JSON
                .put("data", Base64.getEncoder().encodeToString(image));

        ObjectNode cfg = root.putObject("generationConfig");
        cfg.put("temperature", 0);                        // same photo → same answer
        cfg.put("responseMimeType", "application/json");
        cfg.set("responseSchema", schema());              // force structured JSON, not free text
        return root;
    }

    /** JSON Schema Gemini must follow: { "items": [ { name, amount, unit } ] }. */
    private ObjectNode schema() {
        ObjectNode item = mapper.createObjectNode().put("type", "OBJECT");
        ObjectNode props = item.putObject("properties");
        props.putObject("name").put("type", "STRING");
        props.putObject("amount").put("type", "NUMBER");
        props.putObject("unit").put("type", "STRING").putArray("enum").add("g").add("ml");
        item.putArray("required").add("name").add("amount").add("unit");

        ObjectNode s = mapper.createObjectNode().put("type", "OBJECT");
        ObjectNode arr = s.putObject("properties").putObject("items").put("type", "ARRAY");
        arr.set("items", item);
        s.putArray("required").add("items");
        return s;
    }

    /** Convert the model JSON text into our Item list. */
    private List<Item> parse(String text) {
        List<Item> items = new ArrayList<>();
        try {
            JsonNode array = mapper.readTree(text).path("items");
            if (!array.isArray()) return items;

            for (JsonNode raw : array) {
                String name = cleanName(raw.path("name").asText(""));
                int amount = (int) Math.round(raw.path("amount").asDouble(0));
                String unit = "ml".equalsIgnoreCase(raw.path("unit").asText("g").trim()) ? "ml" : "g";
                if (name.isEmpty() || amount < 1) continue;
                items.add(new Item(name, Math.min(amount, MAX_AMOUNT), unit));
            }
            return items;
        } catch (tools.jackson.core.JacksonException e) {
            throw new Failed("model did not return valid JSON: " + cut(text), e);
        }
    }

    /** Lowercase + strip odd punctuation so names stay consistent. */
    static String cleanName(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}&&[^ '-]]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** Allowed MIME from magic bytes; anything else is rejected without naming the real type. */
    static String mimeType(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return "image/jpeg";
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        if (b.length >= 3 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return "image/gif";
        if (b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            String brand = new String(b, 8, 4).toLowerCase(Locale.ROOT);
            if (brand.startsWith("heic") || brand.startsWith("heif") || brand.startsWith("mif1"))
                return "image/heic";
        }
        throw new Failed("the true file type is not within the allowed type: png,jpg,webp,gif,heic");
    }

    /** Truncate long error bodies so logs stay readable. */
    static String cut(String s) {
        if (s == null) return "null";
        return s.length() <= 300 ? s : s.substring(0, 300) + "...";
    }
}
