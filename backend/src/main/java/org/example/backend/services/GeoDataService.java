package org.example.backend.services;

import org.example.backend.dto.CityDto;
import org.example.backend.dto.CountryDto;
import org.example.backend.dto.StateDto;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Länder, Regionen und Städte aus eigenen Dateien (src/main/resources/geodata),
 * ohne fremde API und ohne API-Schlüssel.
 * Datenquelle: Countries States Cities Database (ODbL v1.0), siehe geodata/NOTICE.md.
 * Die Dateien werden mit backend/tools/update_geodata.py neu erzeugt.
 */
@Service
public class GeoDataService {

    private static final String BASE_PATH = "geodata/";
    private static final int MAX_CACHED_COUNTRIES = 40;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private final List<CountryDto> countries;
    private final Set<String> knownCountryCodes;

    // kleiner Zwischenspeicher für zuletzt abgefragte Länder, damit der Speicherbedarf niedrig bleibt
    private final Map<String, CountryFile> countryCache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CountryFile> eldest) {
                    return size() > MAX_CACHED_COUNTRIES;
                }
            });

    record StateEntry(String name, String isoCode, List<String> cities) {
    }

    record CountryFile(List<StateEntry> states) {
    }

    public GeoDataService() {
        this.countries = List.copyOf(Arrays.asList(read(BASE_PATH + "countries.json", CountryDto[].class)));
        this.knownCountryCodes = countries.stream().map(CountryDto::isoCode).collect(Collectors.toUnmodifiableSet());
    }

    public List<CountryDto> getCountries() {
        return countries;
    }

    public List<StateDto> getStatesByCountryCode(String countryCode) {
        return loadCountry(countryCode).states().stream()
                .map(s -> new StateDto(s.name(), s.isoCode()))
                .toList();
    }

    public List<CityDto> getCitiesByCountryCodeAndStateCode(String countryCode, String stateCode) {
        if (stateCode == null) {
            return List.of();
        }
        return loadCountry(countryCode).states().stream()
                .filter(s -> s.isoCode().equalsIgnoreCase(stateCode.trim()))
                .findFirst()
                .map(s -> s.cities().stream().map(CityDto::new).toList())
                .orElse(List.of());
    }

    private CountryFile loadCountry(String countryCode) {
        String code = countryCode == null ? "" : countryCode.trim().toUpperCase();
        // nur bekannte Ländercodes führen zu einem Dateizugriff (kein frei wählbarer Pfad)
        if (!knownCountryCodes.contains(code)) {
            return new CountryFile(List.of());
        }
        return countryCache.computeIfAbsent(code, c -> {
            CountryFile file = read(BASE_PATH + "countries/" + c + ".json", CountryFile.class);
            return file.states() == null ? new CountryFile(List.of()) : file;
        });
    }

    private <T> T read(String path, Class<T> type) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return jsonMapper.readValue(in, type);
        } catch (IOException e) {
            throw new UncheckedIOException("could not read geodata file " + path, e);
        }
    }
}
