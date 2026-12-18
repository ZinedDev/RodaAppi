package org.example.backend.moderation;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ModerationConfig {

    @Bean
    public WordFilter wordFilter() {
        return WordFilter.fromResources();
    }

    @Bean
    public ProtectedNames protectedNames() {
        return ProtectedNames.fromResources();
    }
}
