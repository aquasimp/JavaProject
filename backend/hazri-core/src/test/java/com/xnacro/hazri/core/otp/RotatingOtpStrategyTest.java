package com.xnacro.hazri.core.otp;

import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RotatingOtpStrategyTest {

    private static final byte[] SECRET_A = "0123456789ABCDEF0123456789ABCDEF".getBytes(StandardCharsets.UTF_8);
    private static final byte[] SECRET_B = "FEDCBA9876543210FEDCBA9876543210".getBytes(StandardCharsets.UTF_8);

    @Test
    void deterministicVectorMatchesAcrossCalls() {
        RotatingOtpStrategy strategy = new RotatingOtpStrategy(SECRET_A, 30, 6);
        String step0 = strategy.codeForStep(0L);
        String step1 = strategy.codeForStep(1L);

        assertThat(step0).matches("\\d{6}");
        assertThat(step0).isEqualTo(strategy.currentCode(Instant.ofEpochSecond(0)));
        assertThat(step0).isEqualTo(strategy.currentCode(Instant.ofEpochSecond(29)));
        assertThat(step1).isEqualTo(strategy.currentCode(Instant.ofEpochSecond(30)));
        assertThat(step0).isNotEqualTo(step1);
    }

    @Test
    void acceptsCurrentAndPreviousStepOnly() {
        RotatingOtpStrategy strategy = new RotatingOtpStrategy(SECRET_A, 30, 6);
        Instant t0 = Instant.ofEpochSecond(90); // step 3

        String step3Code = strategy.currentCode(t0);
        String step2Code = strategy.currentCode(Instant.ofEpochSecond(60));
        String step1Code = strategy.currentCode(Instant.ofEpochSecond(30));

        assertThat(strategy.verify(step3Code, t0)).isTrue();
        assertThat(strategy.verify(step2Code, t0)).isTrue();
        assertThat(strategy.verify(step1Code, t0)).isFalse();
        assertThat(strategy.validUntil(t0)).isEqualTo(Instant.ofEpochSecond(120));
    }

    @Test
    void differentSecretsProduceDifferentCodes() {
        RotatingOtpStrategy a = new RotatingOtpStrategy(SECRET_A, 30, 6);
        RotatingOtpStrategy b = new RotatingOtpStrategy(SECRET_B, 30, 6);
        Instant now = Instant.parse("2026-10-01T09:00:00Z");

        assertThat(a.currentCode(now)).isNotEqualTo(b.currentCode(now));
    }

    @Test
    void staticOtpAndFactoryAndBleTokensWork() {
        Instant open = Instant.parse("2026-10-01T09:00:00Z");
        Instant close = open.plusSeconds(600);
        SessionConfig staticConfig = SessionConfig.builder()
                .sessionId("s1")
                .window(new SessionWindow(open, open.plusSeconds(300), close))
                .otpMode(OtpMode.STATIC)
                .staticOtpCode("482910")
                .anchor(new GeoPoint(24.9, 86.2))
                .build();

        OtpStrategy staticStrategy = OtpStrategyFactory.create(staticConfig, 6);
        assertThat(staticStrategy.mode()).isEqualTo(OtpMode.STATIC);
        assertThat(staticStrategy.verify("482910", open.plusSeconds(10))).isTrue();
        assertThat(staticStrategy.verify("000000", open.plusSeconds(10))).isFalse();

        String bleNow = BleTokenGenerator.tokenHex(SECRET_A, open, 30);
        assertThat(bleNow).hasSize(16);
        assertThat(BleTokenGenerator.matches(SECRET_A, bleNow, open.plusSeconds(29), 30, 1)).isTrue();
        assertThat(BleTokenGenerator.matches(SECRET_A, bleNow, open.plusSeconds(35), 30, 1)).isTrue();
        assertThat(BleTokenGenerator.matches(SECRET_A, bleNow, open.plusSeconds(70), 30, 1)).isFalse();
        assertThat(BleTokenGenerator.matches(SECRET_A, "", open, 30, 1)).isFalse();
        assertThat(BleTokenGenerator.matches(SECRET_A, null, open, 30, 1)).isFalse();

        assertThat(staticStrategy.currentCode(open)).isEqualTo("482910");
        assertThat(staticStrategy.validUntil(open)).isEqualTo(close);
        assertThat(staticStrategy.verify(null, open)).isFalse();
        assertThat(new RotatingOtpStrategy(SECRET_A, 30, 6).verify(null, open)).isFalse();
        assertThat(new RotatingOtpStrategy(SECRET_A, 30, 6).verify("123", open)).isFalse();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new RotatingOtpStrategy(new byte[4], 30))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new RotatingOtpStrategy(SECRET_A, 45))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new RotatingOtpStrategy(SECRET_A, 30, 9))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new StaticOtpStrategy("abc", close))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> BleTokenGenerator.tokenHexForStep(new byte[4], 1L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
