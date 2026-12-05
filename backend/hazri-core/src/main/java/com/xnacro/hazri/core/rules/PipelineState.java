package com.xnacro.hazri.core.rules;

import com.xnacro.hazri.core.model.ReasonCode;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared evaluation state carried through one run of {@link VerificationPipeline}.
 * Lets room-level proof inform GPS edge-band scoring without coupling rules directly.
 */
public final class PipelineState {

    private boolean roomProofEnabled;
    private boolean roomProofPassed;
    private final List<String> evidenceNotes = new ArrayList<>();
    private final List<ReasonCode> softReasons = new ArrayList<>();

    public boolean isRoomProofEnabled() {
        return roomProofEnabled;
    }

    public void setRoomProofEnabled(boolean roomProofEnabled) {
        this.roomProofEnabled = roomProofEnabled;
    }

    public boolean isRoomProofPassed() {
        return roomProofPassed;
    }

    public void setRoomProofPassed(boolean roomProofPassed) {
        this.roomProofPassed = roomProofPassed;
    }

    public void addEvidence(String note) {
        if (note != null && !note.isBlank()) {
            evidenceNotes.add(note);
        }
    }

    public List<String> evidenceNotes() {
        return List.copyOf(evidenceNotes);
    }

    public void addExtraSoftReason(ReasonCode code) {
        if (code != null) {
            softReasons.add(code);
        }
    }

    public List<ReasonCode> extraSoftReasons() {
        return List.copyOf(softReasons);
    }
}
