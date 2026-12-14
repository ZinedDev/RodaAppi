package org.example.backend.controllers;


import org.example.backend.dto.CityDto;
import org.example.backend.dto.CountryDto;
import org.example.backend.dto.StateDto;
import org.example.backend.services.GeoDataService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/geodata")
public class GeoDataController {

    // Ortsdaten ändern sich praktisch nie: Browser dürfen sie einen Tag lang behalten
    private static final CacheControl CACHE_ONE_DAY = CacheControl.maxAge(Duration.ofDays(1)).cachePrivate();

    private final GeoDataService geoLookupService;

    public GeoDataController(GeoDataService geoLookupService) {
        this.geoLookupService = geoLookupService;
    }

    @GetMapping("/countries")
    public ResponseEntity<List<CountryDto>> getCountries() {
        return ResponseEntity.ok().cacheControl(CACHE_ONE_DAY).body(geoLookupService.getCountries());
    }

    @GetMapping("/states")
    public ResponseEntity<List<StateDto>> getStates(@RequestParam String countryCode) {
        return ResponseEntity.ok().cacheControl(CACHE_ONE_DAY).body(geoLookupService.getStatesByCountryCode(countryCode));
    }

    @GetMapping("/cities")
    public ResponseEntity<List<CityDto>> getCities(@RequestParam String countryCode, @RequestParam String stateCode) {
        return ResponseEntity.ok().cacheControl(CACHE_ONE_DAY)
                .body(geoLookupService.getCitiesByCountryCodeAndStateCode(countryCode, stateCode));
    }
}
