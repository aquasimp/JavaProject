package com.xnacro.hazri.core.otp;

import com.xnacro.hazri.core.model.SessionConfig;

/**
 * Factory pattern creating the appropriate {@link OtpStrategy} for a session configuration.
 */
public final class OtpStrategyFactory {

    private OtpStrategyFactory() {
    }

    public static OtpStrategy create(SessionConfig config, int digits) {
        return switch (config.otpMode()) {
            case ROTATING -> new RotatingOtpStrategy(config.sessionSecret(), config.otpStepSeconds(), digits);
            case STATIC -> new StaticOtpStrategy(config.staticOtpCode(), config.window().closesAt());
        };
    }
}
