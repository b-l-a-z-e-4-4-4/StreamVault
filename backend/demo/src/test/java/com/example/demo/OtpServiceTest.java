package com.example.demo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OtpServiceTest {

    @Test
    void generatedCodeCanBeUsedOnlyOnce() {
        OtpService service = new OtpService();
        String code = service.generateOtp("user@example.com");

        assertTrue(code.matches("\\d{6}"));
        assertTrue(service.verifyOtp("user@example.com", code));
        assertFalse(service.verifyOtp("user@example.com", code));
    }

    @Test
    void incorrectCodeDoesNotInvalidateCorrectCode() {
        OtpService service = new OtpService();
        String code = service.generateOtp("user@example.com");
        String incorrectCode = code.equals("000000") ? "000001" : "000000";

        assertFalse(service.verifyOtp("user@example.com", incorrectCode));
        assertTrue(service.verifyOtp("user@example.com", code));
    }
}