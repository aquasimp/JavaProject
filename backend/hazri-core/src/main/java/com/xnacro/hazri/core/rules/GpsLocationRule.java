package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.geo.GeoMath;
import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.LocationSample;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RuleOutcome;
import com.xnacro.hazri.core.model.VerificationContext;

import java.util.List;

/**
 * Layer 7: Filters GPS samples, computes per-axis median estimate, applies capped accuracy allowance,
 * and classifies into inside-radius PASS, edge-band SOFT_FAIL, or outside HARD_FAIL (§5.3).
 */
public final class GpsLocationRule extends AbstractVerificationRule {

    @Override
    public String ruleName() {
        return "GpsLocationRule";
    }

    @Override
    public boolean shortCircuitsOnHardFail() {
        return false;
    }

    @Override
    protected String passEvidenceNote(VerificationContext context, PipelineState state) {
        return "GPS: OK";
    }

    @Override
    protected RuleOutcome doEvaluate(
            VerificationContext context,
            VerificationPolicy policy,
            PipelineState state
    ) {
        List<LocationSample> validSamples = context.locationSamples().stream()
                .filter(s -> s.ageMs() <= policy.maxSampleAgeMs())
                .filter(s -> s.accuracyM() <= policy.maxAcceptableAccuracyM())
                .toList();

        if (validSamples.size() < policy.minLocationSamples()) {
            return RuleOutcome.hardFail(ReasonCode.LOCATION_INSUFFICIENT, "GPS: insufficient samples");
        }

        double medianLat = GeoMath.median(validSamples.stream().map(s -> s.point().latitude()).toList());
        double medianLng = GeoMath.median(validSamples.stream().map(s -> s.point().longitude()).toList());
        double medianAccuracy = GeoMath.median(validSamples.stream().map(LocationSample::accuracyM).toList());

        GeoPoint estimate = new GeoPoint(medianLat, medianLng);
        double distanceM = GeoMath.haversineMeters(estimate, context.session().anchor());
        double adjustedM = Math.max(0.0, distanceM - Math.min(medianAccuracy, policy.accuracyCapM()));

        if (adjustedM > context.session().hardRejectRadiusM()) {
            return RuleOutcome.hardFail(ReasonCode.LOCATION_OUTSIDE, "GPS: outside classroom");
        }

        if (adjustedM > context.session().radiusM()) {
            int edgePoints = state.isRoomProofPassed() ? 10 : 40;
            return RuleOutcome.softFail(edgePoints, ReasonCode.LOCATION_UNCERTAIN, "GPS: edge band");
        }

        if (medianAccuracy > policy.maxAcceptableAccuracyM()) {
            return RuleOutcome.softFail(15, ReasonCode.LOCATION_UNCERTAIN, "GPS: low accuracy");
        }

        return RuleOutcome.pass();
    }
}
