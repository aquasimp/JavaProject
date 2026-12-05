package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RoomProofResult;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.wifi.WifiSimilarity;

import java.util.Locale;
import java.util.Map;

/**
 * Evaluates weighted Jaccard similarity against the classroom's Wi-Fi AP baseline (§5.4).
 */
public final class WifiRoomProofProvider implements RoomProofProvider {

    @Override
    public String providerName() {
        return "Wi-Fi";
    }

    @Override
    public boolean isEnabled(VerificationContext context, VerificationPolicy policy) {
        Map<String, Integer> baseline = context.session().wifiBaseline();
        return baseline != null && baseline.size() >= policy.wifiMinBaselineAps();
    }

    @Override
    public RoomProofResult verify(VerificationContext context, VerificationPolicy policy) {
        double similarity = WifiSimilarity.weightedJaccard(
                context.session().wifiBaseline(),
                context.wifiScans(),
                policy.wifiMaxScanAgeMs()
        );

        if (Double.isNaN(similarity)) {
            int points = context.securityMode() == SecurityMode.DEMO ? 20 : 60;
            return new RoomProofResult(
                    providerName(),
                    RoomProofResult.Status.UNAVAILABLE,
                    points,
                    ReasonCode.ROOM_PROOF_UNAVAILABLE,
                    "Wi-Fi: unavailable"
            );
        }

        if (similarity >= policy.wifiPassSimilarity()) {
            return RoomProofResult.pass(providerName(),
                    String.format(Locale.ROOT, "Wi-Fi: OK (%.2f)", similarity));
        }

        if (similarity < policy.wifiFailSimilarity()) {
            return new RoomProofResult(
                    providerName(),
                    RoomProofResult.Status.FAIL,
                    60,
                    ReasonCode.ROOM_PROOF_FAILED,
                    String.format(Locale.ROOT, "Wi-Fi: mismatch (%.2f)", similarity)
            );
        }

        return new RoomProofResult(
                providerName(),
                RoomProofResult.Status.WEAK,
                30,
                ReasonCode.ROOM_PROOF_WEAK,
                String.format(Locale.ROOT, "Wi-Fi: weak (%.2f)", similarity)
        );
    }
}
