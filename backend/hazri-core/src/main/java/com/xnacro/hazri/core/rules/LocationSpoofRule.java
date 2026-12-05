package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.geo.GeoMath;
import com.xnacro.hazri.core.model.LocationSample;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.model.VerificationContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Layer 8: Detects mock-location flags and kinematic/static GPS spoofing anomalies (§5.3).
 */
public final class LocationSpoofRule extends AbstractVerificationRule {

    private static final double COORD_SCALE_7_DECIMALS = 10_000_000.0;

    @Override
    public String ruleName() {
        return "LocationSpoofRule";
    }

    @Override
    public boolean shortCircuitsOnHardFail() {
        return false;
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        List<LocationSample> samples = context.locationSamples();
        boolean anyMock = samples.stream().anyMatch(LocationSample::mock);
        if (anyMock) {
            if (context.securityMode() == SecurityMode.STRICT) {
                return RuleOutcome.hardFail(ReasonCode.MOCK_LOCATION, "GPS: mock flag detected");
            }
            return RuleOutcome.softFail(30, ReasonCode.MOCK_LOCATION, "GPS: mock flag (DEMO)");
        }

        if (samples.stream().anyMatch(s -> s.accuracyM() == 0.0)) {
            return RuleOutcome.softFail(30, ReasonCode.LOCATION_IMPLAUSIBLE, "GPS: zero accuracy implausible");
        }

        if (samples.size() >= 2 && areAllIdenticalToSevenDecimals(samples)) {
            return RuleOutcome.softFail(30, ReasonCode.LOCATION_IMPLAUSIBLE, "GPS: frozen coordinates");
        }

        if (hasImpossibleJump(samples, policy.maxSpeedMps())) {
            return RuleOutcome.softFail(30, ReasonCode.LOCATION_IMPLAUSIBLE, "GPS: impossible speed jump");
        }

        return RuleOutcome.pass();
    }

    private static boolean areAllIdenticalToSevenDecimals(List<LocationSample> samples) {
        LocationSample first = samples.get(0);
        long firstLat = Math.round(first.point().latitude() * COORD_SCALE_7_DECIMALS);
        long firstLng = Math.round(first.point().longitude() * COORD_SCALE_7_DECIMALS);
        for (int i = 1; i < samples.size(); i++) {
            LocationSample sample = samples.get(i);
            long lat = Math.round(sample.point().latitude() * COORD_SCALE_7_DECIMALS);
            long lng = Math.round(sample.point().longitude() * COORD_SCALE_7_DECIMALS);
            if (lat != firstLat || lng != firstLng) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasImpossibleJump(List<LocationSample> samples, double maxSpeedMps) {
        if (samples.size() < 2) {
            return false;
        }
        List<LocationSample> ordered = new ArrayList<>(samples);
        Collections.sort(ordered);
        for (int i = 1; i < ordered.size(); i++) {
            LocationSample prev = ordered.get(i - 1);
            LocationSample curr = ordered.get(i);
            long deltaNanos = curr.elapsedRealtimeNanos() - prev.elapsedRealtimeNanos();
            if (deltaNanos > 0L) {
                double seconds = deltaNanos / 1_000_000_000.0;
                double dist = GeoMath.haversineMeters(prev.point(), curr.point());
                if ((dist / seconds) > maxSpeedMps) {
                    return true;
                }
            }
        }
        return false;
    }
}
