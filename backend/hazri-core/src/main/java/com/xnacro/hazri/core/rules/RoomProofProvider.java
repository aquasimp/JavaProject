package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.RoomProofResult;
import com.xnacro.hazri.core.model.VerificationContext;

/**
 * Strategy interface for room-level presence verification (BLE beacon, Wi-Fi fingerprint).
 */
public interface RoomProofProvider {

    String providerName();

    boolean isEnabled(VerificationContext context, VerificationPolicy policy);

    RoomProofResult verify(VerificationContext context, VerificationPolicy policy);

    /**
     * Default template helper checking applicability before verifying.
     */
    default RoomProofResult evaluateIfEnabled(VerificationContext context, VerificationPolicy policy) {
        if (!isEnabled(context, policy)) {
            return RoomProofResult.notApplicable(providerName());
        }
        return verify(context, policy);
    }
}
