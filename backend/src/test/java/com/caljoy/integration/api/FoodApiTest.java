package com.caljoy.integration.api;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.web.server.ResponseStatusException;
import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.FoodController;
import com.caljoy.dto.*;
import com.caljoy.service.FoodAiService;

@WebMvcTest(FoodController.class)
@Import(CaljoySecurityConfig.class)
@WithMockUser
class FoodApiTest {
    private static final String APPLE = "{\"items\":[{\"name\":\"apple\",\"amount\":100,\"unit\":\"g\"}]}";
    private static final List<FoodEstimateItemRequest> APPLE_ITEMS = List.of(new FoodEstimateItemRequest("apple", 100.0, "g"));
    @Autowired MockMvc mvc;
    @MockitoBean FoodAiService service;
    private static final FoodEstimateResponse MEAL = new FoodEstimateResponse(List.of(
        new FoodEstimateItemResponse("apple", 100, "g", "100g", 52, 0.3, 14, 0.2)), 52);
    private static final String EXPECTED = """
        {"items":[{"name":"apple","amount":100,"unit":"g","quantity":"100g",
        "calories":52,"proteinG":0.3,"carbsG":14.0,"fatG":0.2}],"totalCalories":52}
        """;

    @Test void healthIsPublicAndDoesNotInvokeAi() throws Exception {
        mvc.perform(get("/food/health").with(anonymous())).andExpect(status().isOk())
            .andExpect(content().json("{\"status\":\"ok\"}", STRICT));
        verifyNoInteractions(service);
    }
    @Test void anonymousAiRequestsAreRejectedWithoutInvokingAi() throws Exception {
        mvc.perform(post("/food/calories").with(csrf()).with(anonymous()).contentType(MediaType.APPLICATION_JSON).content(APPLE))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/food/vision").with(csrf()).with(anonymous()).contentType(MediaType.IMAGE_PNG).content(new byte[] {1}))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @Test void textRoutePassesExactItemsAndReturnsStrictMealContract() throws Exception {
        List<FoodEstimateItemRequest> items = List.of(new FoodEstimateItemRequest("apple", 100.0, "g"));
        when(service.estimateCalories(items)).thenReturn(MEAL);
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[{\"name\":\"apple\",\"amount\":100,\"unit\":\"g\"}]}"))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json(EXPECTED, STRICT));
        verify(service).estimateCalories(items);
        verifyNoMoreInteractions(service);
    }
    @Test void imageRoutePreservesBinaryBodyAndExactMealContract() throws Exception {
        byte[] image = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        when(service.analyseImage(any(byte[].class))).thenReturn(MEAL);
        mvc.perform(post("/food/vision").with(csrf()).contentType(MediaType.IMAGE_PNG).content(image))
            .andExpect(status().isOk()).andExpect(content().json(EXPECTED, STRICT));
        ArgumentCaptor<byte[]> sent = ArgumentCaptor.forClass(byte[].class);
        verify(service).analyseImage(sent.capture());
        assertArrayEquals(image, sent.getValue());
        verifyNoMoreInteractions(service);
    }
    @ParameterizedTest @CsvSource({"400,invalid food", "422,no food recognised", "500,Food analysis failed. Please try again."})
    void serviceStatusesAndReasonsAreMappedToExactErrorJson(int statusCode, String reason) throws Exception {
        when(service.estimateCalories(APPLE_ITEMS)).thenThrow(new ResponseStatusException(HttpStatusCode.valueOf(statusCode), reason));
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(APPLE))
            .andExpect(status().is(statusCode)).andExpect(content().json("{\"error\":\"" + reason + "\"}", STRICT));
        verify(service).estimateCalories(APPLE_ITEMS);
    }
    @ParameterizedTest @ValueSource(strings = {"NULL", "", "  "})
    void missingOrBlankReasonsUseRequestFailedFallback(String reason) throws Exception {
        when(service.analyseImage(any(byte[].class))).thenThrow(new ResponseStatusException(HttpStatusCode.valueOf(422),
            "NULL".equals(reason) ? null : reason));
        mvc.perform(post("/food/vision").with(csrf()).contentType(MediaType.APPLICATION_OCTET_STREAM).content(new byte[] {1}))
            .andExpect(status().isUnprocessableEntity()).andExpect(content().json("{\"error\":\"Request failed.\"}", STRICT));
        verify(service).analyseImage(any(byte[].class));
    }
    @Test void unknownStatusFallsBackTo500WithoutLosingReason() throws Exception {
        when(service.estimateCalories(APPLE_ITEMS)).thenThrow(new ResponseStatusException(HttpStatusCode.valueOf(599), "unexpected status"));
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(APPLE))
            .andExpect(status().isInternalServerError())
            .andExpect(content().json("{\"error\":\"unexpected status\"}", STRICT));
    }
    @ParameterizedTest @ValueSource(strings = {"", "null", "{", "{\"items\":\"not-an-array\"}", "{}", "{\"items\":[]}", "{\"items\":[null]}",
        "{\"items\":[{\"name\":\" \",\"amount\":100}]}", "{\"items\":[{\"name\":\"apple\"}]}",
        "{\"items\":[{\"name\":\"apple\",\"amount\":0}]}", "{\"items\":[{\"name\":\"apple\",\"amount\":20001}]}"})
    void missingNullOrMalformedJsonIsRejectedBeforeService(String body) throws Exception {
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void oversizedTextRequestsAreRejectedBeforeService() throws Exception {
        String item = "{\"name\":\"apple\",\"amount\":100,\"unit\":\"g\"}";
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[" + String.join(",", java.util.Collections.nCopies(51, item)) + "]}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[{\"name\":\"" + "a".repeat(151) + "\",\"amount\":100}]}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void missingImageBodyIsRejectedBeforeService() throws Exception {
        mvc.perform(post("/food/vision").with(csrf()).contentType(MediaType.IMAGE_PNG))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void unsupportedMethodAndMediaTypeDoNotInvokeAi() throws Exception {
        mvc.perform(get("/food/calories")).andExpect(status().isMethodNotAllowed());
        mvc.perform(put("/food/vision").with(csrf())).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/food/calories").with(csrf()).contentType(MediaType.TEXT_PLAIN).content("apple"))
            .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(service);
    }
}
