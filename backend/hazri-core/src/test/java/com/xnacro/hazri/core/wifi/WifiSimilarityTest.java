package com.xnacro.hazri.core.wifi;

import com.xnacro.hazri.core.model.GeoPoint;
import com.xnacro.hazri.core.model.RoomProofResult;
import com.xnacro.hazri.core.model.SessionConfig;
import com.xnacro.hazri.core.model.SessionWindow;
import com.xnacro.hazri.core.model.VerificationContext;
import com.xnacro.hazri.core.model.WifiScan;
import com.xnacro.hazri.core.rules.VerificationPolicy;
import com.xnacro.hazri.core.rules.WifiRoomProofProvider;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class WifiSimilarityTest {

    @Test
    void identicalBaselineReturnsOne() {
        Map<String, Integer> baseline = Map.of("ap1", -55, "ap2", -65, "ap3", -75);
        List<WifiScan> scans = List.of(
                new WifiScan("ap1", -55, 500),
                new WifiScan("ap2", -65, 500),
                new WifiScan("ap3", -75, 500)
        );
        assertThat(WifiSimilarity.weightedJaccard(baseline, scans, 20_000L)).isCloseTo(1.0, within(1e-6));
    }

    @Test
    void disjointBaselineReturnsZero() {
        Map<String, Integer> baseline = Map.of("ap1", -55, "ap2", -65, "ap3", -75);
        List<WifiScan> scans = List.of(
                new WifiScan("ap4", -55, 500),
                new WifiScan("ap5", -65, 500)
        );
        assertThat(WifiSimilarity.weightedJaccard(baseline, scans, 20_000L)).isEqualTo(0.0);
    }

    @Test
    void partialMatchFallsBetweenZeroAndOneAndTinyBaselineSkipsProvider() {
        Map<String, Integer> baseline = Map.of("ap1", -55, "ap2", -65, "ap3", -75);
        List<WifiScan> scans = List.of(
                new WifiScan("ap1", -60, 1_000),
                new WifiScan("ap4", -60, 1_000),
                new WifiScan("ap2", -65, 25_000) // stale -> ignored
        );
        double sim = WifiSimilarity.weightedJaccard(baseline, scans, 20_000L);
        assertThat(sim).isBetween(0.15, 0.35);

        WifiRoomProofProvider provider = new WifiRoomProofProvider();
        VerificationPolicy policy = VerificationPolicy.defaults();
        Instant now = Instant.parse("2026-10-01T09:00:00Z");

        SessionConfig tinySession = SessionConfig.builder()
                .sessionId("s1")
                .window(new SessionWindow(now, now.plusSeconds(300), now.plusSeconds(600)))
                .anchor(new GeoPoint(24.9, 86.2))
                .wifiBaseline(Map.of("ap1", -55, "ap2", -65))
                .build();
        VerificationContext tinyCtx = VerificationContext.builder()
                .evaluatedAt(now.plusSeconds(10))
                .session(tinySession)
                .studentId("stu-1")
                .build();
        assertThat(provider.evaluateIfEnabled(tinyCtx, policy).status())
                .isEqualTo(RoomProofResult.Status.NOT_APPLICABLE);

        SessionConfig fullSession = SessionConfig.builder()
                .sessionId("s1")
                .window(new SessionWindow(now, now.plusSeconds(300), now.plusSeconds(600)))
                .anchor(new GeoPoint(24.9, 86.2))
                .wifiBaseline(baseline)
                .build();
        VerificationContext weakCtx = VerificationContext.builder()
                .evaluatedAt(now.plusSeconds(10))
                .session(fullSession)
                .studentId("stu-1")
                .wifiScans(scans)
                .build();
        assertThat(provider.evaluateIfEnabled(weakCtx, policy).status())
                .isEqualTo(RoomProofResult.Status.WEAK);
    }
}
