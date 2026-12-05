package com.xnacro.hazri;

import com.xnacro.hazri.domain.Validators;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for shared pure-Java form validation helpers.
 */
public class ValidatorsTest {

    @Test
    public void validatesPasswordsOtpsEmailsAndRollNumbers() {
        assertThat(Validators.isValidPassword("short")).isFalse();
        assertThat(Validators.isValidPassword("1234567890")).isTrue();

        assertThat(Validators.isValidOtp("123456")).isTrue();
        assertThat(Validators.isValidOtp("12345a")).isFalse();
        assertThat(Validators.isValidOtp("12345")).isFalse();

        assertThat(Validators.isValidEmail("anita.sharma@hazri.edu.in")).isTrue();
        assertThat(Validators.isValidEmail("not-an-email")).isFalse();

        assertThat(Validators.isValidRollNo("26CSE001")).isTrue();
        assertThat(Validators.isValidRollNo("   ")).isFalse();
    }
}
