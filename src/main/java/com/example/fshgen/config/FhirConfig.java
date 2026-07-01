package com.example.fshgen.config;

import ca.uhn.fhir.context.FhirContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a single, thread-safe {@link FhirContext} for FHIR R4.
 * Creating a {@code FhirContext} is expensive, so it is shared application-wide.
 */
@Configuration
public class FhirConfig {

    @Bean
    public FhirContext fhirContext() {
        return FhirContext.forR4();
    }
}
