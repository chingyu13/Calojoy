package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.ObjectMapper;

class FoodVisionTest {

    private static final int IMAGE_LIMIT = 8 * 1024 * 1024;
    private static final String UNSUPPORTED_IMAGE =
        "the true file type is not within the allowed type: png,jpg,webp,gif,heic";

    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedSignatures")
    void recognisesSupportedSignatures(String description, byte[] image, String expectedMime) {
        assertEquals(expectedMime, FoodVision.mimeType(image));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedSignatures")
    void rejectsSignaturesBelowTheirMinimumLength(String description, byte[] image) {
        assertUnsupported(image);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("damagedSignatures")
    void rejectsDamagedSignatureMarkers(String description, byte[] image) {
        assertUnsupported(image);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unknownSignatures")
    void rejectsEmptyUnknownAndUnsupportedBrandSignatures(String description, byte[] image) {
        assertUnsupported(image);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void itemRejectsMissingOrBlankNames(String name) {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FoodVision.Item(name, 1, "g")
        );
        assertEquals("blank name", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void itemRejectsNonPositiveAmounts(int amount) {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FoodVision.Item("rice", amount, "g")
        );
        assertEquals("amount must be > 0", error.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"rice, 1, g, 1g", "orange juice, 250, ml, 250ml"})
    void itemPreservesValidFieldsAndFormatsQuantity(
            String name, int amount, String unit, String quantity) {
        FoodVision.Item item = new FoodVision.Item(name, amount, unit);
        assertAll(
            () -> assertEquals(name, item.name()),
            () -> assertEquals(amount, item.amount()),
            () -> assertEquals(unit, item.unit()),
            () -> assertEquals(quantity, item.quantity())
        );
    }

    @ParameterizedTest
    @MethodSource("namesToNormalise")
    void normalisesFoodNamesWithoutRemovingApostrophesOrHyphens(String raw, String expected) {
        assertEquals(expected, FoodVision.cleanName(raw));
    }

    @Test
    void rendersNullErrorBodyAsNullText() {
        assertEquals("null", FoodVision.cut(null));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 299, 300})
    void keepsErrorBodiesAtOrBelowTheTruncationLimit(int length) {
        String body = "x".repeat(length);
        assertEquals(body, FoodVision.cut(body));
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 450})
    void truncatesOnlyTheErrorBodySuffixAfterThreeHundredCharacters(int length) {
        String prefix = "ab".repeat(150);
        assertEquals(prefix + "...", FoodVision.cut(prefix + "z".repeat(length - 300)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void rejectsInvalidApiKeysBeforeUsingDependencies(String key) {
        RestClient.Builder builder = mock(RestClient.Builder.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FoodVision(key, null, builder, mapper)
        );
        assertEquals("apiKey required", error.getMessage());
        verifyNoInteractions(builder, mapper);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t", "unit-test-model"})
    void acceptsOmittedBlankAndExplicitModelsWithoutUsingTransport(String model) {
        RestClient transport = forbiddenTransport();
        FoodVision vision = assertDoesNotThrow(() -> vision(model, transport));
        assertNotNull(vision);
        verifyNoInteractions(transport);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingImagesBeforeUsingTransport(byte[] image) {
        RestClient transport = forbiddenTransport();
        FoodVision vision = vision("unit-test-model", transport);
        FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> vision.estimate(image));
        assertEquals("image is empty", error.getMessage());
        verifyNoInteractions(transport);
    }

    @ParameterizedTest
    @ValueSource(ints = {IMAGE_LIMIT - 1, IMAGE_LIMIT})
    void imagesWithinSizeLimitReachFormatValidationWithoutUsingTransport(int length) {
        RestClient transport = forbiddenTransport();
        FoodVision vision = vision("unit-test-model", transport);
        FoodVision.Failed error = assertThrows(
            FoodVision.Failed.class,
            () -> vision.estimate(new byte[length])
        );
        assertEquals(UNSUPPORTED_IMAGE, error.getMessage());
        verifyNoInteractions(transport);
    }

    @Test
    void rejectsImageOneByteOverTheLimitBeforeFormatValidationOrTransport() {
        RestClient transport = forbiddenTransport();
        FoodVision vision = vision("unit-test-model", transport);
        FoodVision.Failed error = assertThrows(
            FoodVision.Failed.class,
            () -> vision.estimate(new byte[IMAGE_LIMIT + 1])
        );
        assertEquals("image is too large", error.getMessage());
        verifyNoInteractions(transport);
    }

    private static Stream<Arguments> namesToNormalise() {
        return Stream.of(
            arguments(null, ""),
            arguments("", ""),
            arguments(" \t\n ", ""),
            arguments("  FRIED\t RICE!!!  ", "fried rice"),
            arguments(" Chef's fried-rice (large) + SOUP ", "chef's fried-rice large soup")
        );
    }

    private static Stream<Arguments> supportedSignatures() {
        return Stream.concat(
            minimumSignatures(),
            Stream.of(
                new Signature("HEIF brand", heic("heif"), "image/heic", new int[0]),
                new Signature("MIF1 brand", heic("mif1"), "image/heic", new int[0]),
                new Signature("Uppercase HEIC brand", heic("HEIC"), "image/heic", new int[0])
            )
        ).map(s -> arguments(s.name(), s.bytes(), s.mime()));
    }

    private static Stream<Arguments> truncatedSignatures() {
        return minimumSignatures().map(s -> arguments(
            s.name() + " one byte below minimum",
            Arrays.copyOf(s.bytes(), s.bytes().length - 1)
        ));
    }

    private static Stream<Arguments> damagedSignatures() {
        return minimumSignatures().flatMap(s -> IntStream.of(s.markers()).mapToObj(index -> {
            byte[] image = s.bytes().clone();
            image[index] ^= 1;
            return arguments(s.name() + " damaged marker " + index, image);
        }));
    }

    private static Stream<Arguments> unknownSignatures() {
        return Stream.of(
            arguments("Empty bytes", new byte[0]),
            arguments("Unknown binary", new byte[12]),
            arguments("PDF", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)),
            arguments("Unsupported ISO BMFF brand", heic("avif"))
        );
    }

    private static Stream<Signature> minimumSignatures() {
        // These are the signature prefixes accepted by this classifier, not decoded images.
        return Stream.of(
            new Signature("JPEG", new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff},
                "image/jpeg", new int[] {0, 1}),
            new Signature("PNG", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10},
                "image/png", new int[] {0, 1, 2, 3}),
            new Signature("WEBP", new byte[] {'R', 'I', 'F', 'F', 4, 0, 0, 0, 'W', 'E', 'B', 'P'},
                "image/webp", new int[] {0, 1, 2, 3, 8, 9, 10, 11}),
            new Signature("GIF", new byte[] {'G', 'I', 'F'},
                "image/gif", new int[] {0, 1, 2}),
            new Signature("HEIC", heic("heic"), "image/heic", new int[] {4, 5, 6, 7})
        );
    }

    private static byte[] heic(String brand) {
        byte[] bytes = new byte[12];
        bytes[3] = 12;
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, bytes, 4, 4);
        System.arraycopy(brand.getBytes(StandardCharsets.US_ASCII), 0, bytes, 8, 4);
        return bytes;
    }

    private static void assertUnsupported(byte[] image) {
        FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> FoodVision.mimeType(image));
        assertEquals(UNSUPPORTED_IMAGE, error.getMessage());
    }

    private static FoodVision vision(String model, RestClient transport) {
        RestClient.Builder builder = mock(RestClient.Builder.class, RETURNS_SELF);
        when(builder.clone()).thenReturn(builder);
        when(builder.build()).thenReturn(transport);
        return new FoodVision("unit-test-key", model, builder, new ObjectMapper());
    }

    private static RestClient forbiddenTransport() {
        RestClient transport = mock(RestClient.class);
        doThrow(new AssertionError("Provider HTTP is forbidden in pure logic tests"))
            .when(transport).post();
        return transport;
    }

    private record Signature(String name, byte[] bytes, String mime, int[] markers) {}
}
