package com.example.fshgen;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the FHIR StructureDefinition -> FSH Implementation Guide generator.
 */
@SpringBootApplication
public class FshGeneratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(FshGeneratorApplication.class, args);
    }
}
