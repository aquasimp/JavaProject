package com.xnacro.hazri;

import com.xnacro.hazri.domain.BunkMath;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for integer-exact attendance threshold and recovery math (Appendix C).
 */
public class BunkMathTest {

    @Test
    public void safeWhenAboveOrAtThreshold() {
        BunkMath.Summary exact = BunkMath.calculate(20, 15, 75);
        assertThat(exact.safe).isTrue();
        assertThat(exact.classesCanMiss).isEqualTo(0);
        assertThat(exact.classesMustAttend).isEqualTo(0);

        BunkMath.Summary buffer = BunkMath.calculate(20, 18, 75);
        assertThat(buffer.safe).isTrue();
        assertThat(buffer.classesCanMiss).isEqualTo(4);
    }

    @Test
    public void calculatesDeficitRecoveryCorrectly() {
        BunkMath.Summary below = BunkMath.calculate(3, 2, 75);
        assertThat(below.safe).isFalse();
        assertThat(below.recoverable).isTrue();
        // Need (2+1)/(3+1) = 3/4 = 75%
        assertThat(below.classesMustAttend).isEqualTo(1);
    }

    @Test
    public void handlesHundredPercentUnrecoverable() {
        BunkMath.Summary missOne = BunkMath.calculate(5, 4, 100);
        assertThat(missOne.safe).isFalse();
        assertThat(missOne.recoverable).isFalse();
        assertThat(missOne.classesMustAttend).isEqualTo(-1);
    }

    @Test
    public void zeroHeldDefaultsToHundredPercentSafe() {
        BunkMath.Summary zero = BunkMath.calculate(0, 0, 75);
        assertThat(zero.safe).isTrue();
        assertThat(zero.percentage).isEqualTo(100.0);
    }

    @Test
    public void rejectsInvalidCounts() {
        assertThatThrownBy(() -> BunkMath.calculate(5, 6, 75))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BunkMath.calculate(5, 3, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
