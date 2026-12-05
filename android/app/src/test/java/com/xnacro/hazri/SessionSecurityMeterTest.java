package com.xnacro.hazri;

import com.xnacro.hazri.domain.SessionSecurityMeter;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for teacher Session Security Meter classification (§5.1).
 */
public class SessionSecurityMeterTest {

    @Test
    public void classifiesHighMediumAndLowSecurityModes() {
        SessionSecurityMeter.Assessment highBle = SessionSecurityMeter.evaluate(
                true, 0, true, 10.0, "ROTATING_60S");
        assertThat(highBle.level).isEqualTo(SessionSecurityMeter.Level.HIGH);

        SessionSecurityMeter.Assessment highWifi = SessionSecurityMeter.evaluate(
                false, 3, false, 15.0, "ROTATING_60S");
        assertThat(highWifi.level).isEqualTo(SessionSecurityMeter.Level.HIGH);

        SessionSecurityMeter.Assessment medium = SessionSecurityMeter.evaluate(
                false, 1, false, 18.0, "ROTATING_30S");
        assertThat(medium.level).isEqualTo(SessionSecurityMeter.Level.MEDIUM);

        SessionSecurityMeter.Assessment lowStatic = SessionSecurityMeter.evaluate(
                false, 0, true, 8.0, "STATIC");
        assertThat(lowStatic.level).isEqualTo(SessionSecurityMeter.Level.LOW);

        SessionSecurityMeter.Assessment lowWeakGps = SessionSecurityMeter.evaluate(
                false, 0, false, 45.0, "ROTATING_60S");
        assertThat(lowWeakGps.level).isEqualTo(SessionSecurityMeter.Level.LOW);
    }
}
