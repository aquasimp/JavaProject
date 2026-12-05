package com.xnacro.hazri.core.calc;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BunkCalculatorTest {

    @Test
    void matchesAppendixCTestCases() {
        var safeCase = BunkCalculator.calculate(20, 16, 75);
        assertThat(safeCase.safe()).isTrue();
        assertThat(safeCase.classesCanMiss()).isEqualTo(1);
        assertThat(safeCase.classesMustAttend()).isZero();
        assertThat(safeCase.percentage()).isCloseTo(80.0, within(0.01));

        var deficitCase = BunkCalculator.calculate(20, 12, 75);
        assertThat(deficitCase.safe()).isFalse();
        assertThat(deficitCase.recoverable()).isTrue();
        assertThat(deficitCase.classesMustAttend()).isEqualTo(12);
        assertThat(deficitCase.classesCanMiss()).isZero();
    }

    @Test
    void marksHundredPercentWithMissedClassUnrecoverable() {
        var impossible = BunkCalculator.calculate(10, 9, 100);
        assertThat(impossible.safe()).isFalse();
        assertThat(impossible.recoverable()).isFalse();
    }
}
