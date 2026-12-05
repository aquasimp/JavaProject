package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.BleHit;
import com.xnacro.hazri.core.model.BleScanStatus;
import com.xnacro.hazri.core.model.ReasonCode;
import com.xnacro.hazri.core.model.RoomProofResult;
import com.xnacro.hazri.core.model.SecurityMode;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.otp.BleTokenGenerator;

/**
 * Evaluates Bluetooth Low Energy beacon tokens advertised by the teacher's phone (§5.4).
 */
public final class BleRoomProofProvider implements RoomProofProvider {

    @Override
    public String providerName() {
        return "BLE";
    }

    @Override
    public boolean isEnabled(VerificationContext context, VerificationPolicy policy) {
        return context.session().bleEnabled();
    }

    @Override
    public RoomProofResult verify(VerificationContext context, VerificationPolicy policy) {
        if (context.bleScanStatus() == BleScanStatus.UNAVAILABLE) {
            int points = context.securityMode() == SecurityMode.DEMO ? 20 : 60;
            return new RoomProofResult(
                    providerName(),
                    RoomProofResult.Status.UNAVAILABLE,
                    points,
                    ReasonCode.ROOM_PROOF_UNAVAILABLE,
                    "BLE: unavailable"
            );
        }

        byte[] secret = context.session().sessionSecret();
        for (BleHit hit : context.bleHits()) {
            if (hit.rssiDbm() >= policy.bleMinRssi()
                    && BleTokenGenerator.matches(
                            secret,
                            hit.tokenHex(),
                            context.evaluatedAt(),
                            policy.bleStepSeconds(),
                            policy.bleAcceptPreviousSteps())) {
                return RoomProofResult.pass(providerName(), "BLE: OK");
            }
        }

        return new RoomProofResult(
                providerName(),
                RoomProofResult.Status.FAIL,
                60,
                ReasonCode.ROOM_PROOF_FAILED,
                "BLE: not heard"
        );
    }
}
