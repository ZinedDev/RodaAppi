package org.example.backend.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Die Ortsdaten kommen aus den Dateien unter src/main/resources/geodata (kein fremder Dienst nötig)
@SpringBootTest
@AutoConfigureMockMvc
class GeoDataControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getCountries_shouldReturnAllCountries_withoutLogin() throws Exception {
        mockMvc.perform(get("/api/geodata/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(250))
                .andExpect(jsonPath("$[?(@.isoCode == 'DE')].name").value(hasItem("Germany")))
                .andExpect(jsonPath("$[?(@.isoCode == 'BR')].name").value(hasItem("Brazil")))
                .andExpect(header().string("Cache-Control", containsString("max-age=86400")));
    }

    @Test
    void getStates_shouldReturnStatesOfCountry() throws Exception {
        mockMvc.perform(get("/api/geodata/states").param("countryCode", "DE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(16))
                .andExpect(jsonPath("$[?(@.isoCode == 'HH')].name").value(hasItem("Hamburg")));
    }

    @Test
    void getStates_shouldAcceptLowerCaseCountryCode() throws Exception {
        mockMvc.perform(get("/api/geodata/states").param("countryCode", "de"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(16));
    }

    @Test
    void getStates_shouldReturnEmptyList_whenCountryIsUnknown() throws Exception {
        mockMvc.perform(get("/api/geodata/states").param("countryCode", "XX"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void getStates_shouldReturnEmptyList_whenCountryCodeLooksLikeAPath() throws Exception {
        mockMvc.perform(get("/api/geodata/states").param("countryCode", "../../application"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void getStates_shouldReturnBadRequest_whenCountryCodeIsMissing() throws Exception {
        mockMvc.perform(get("/api/geodata/states"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getCities_shouldReturnCitiesOfState() throws Exception {
        mockMvc.perform(get("/api/geodata/cities").param("countryCode", "DE").param("stateCode", "HH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(hasItem("Hamburg")));
    }

    @Test
    void getCities_shouldReturnEmptyList_whenStateIsUnknown() throws Exception {
        mockMvc.perform(get("/api/geodata/cities").param("countryCode", "DE").param("stateCode", "ZZ"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }
}
