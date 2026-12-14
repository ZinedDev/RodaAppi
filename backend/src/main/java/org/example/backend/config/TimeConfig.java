package org.example.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

// Eine Uhr für die ganze App. Server im Netz laufen meist in UTC; "heute" und "vorbei" sollen
// sich aber nach einer festen Zeitzone richten (app.time-zone, Standard Europe/Berlin).
@Configuration
@EnableScheduling
public class TimeConfig {

    @Bean
    public Clock clock(@Value("${app.time-zone:Europe/Berlin}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
