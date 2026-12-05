package com.xnacro.hazri.core.sim;

import com.xnacro.hazri.core.model.VerificationDecision;
import com.xnacro.hazri.core.rules.VerificationPolicy;

import java.util.List;

/**
 * Standalone CLI simulator replaying all 19 Appendix D attack and edge-case scenarios
 * against the pure-Java {@code hazri-core} verification engine.
 */
public final class SimulationMain {

    private SimulationMain() {
    }

    public static void main(String[] args) {
        VerificationPolicy policy = VerificationPolicy.defaults();
        List<AppendixDScenarios.ScenarioCase> scenarios = AppendixDScenarios.all(policy);

        System.out.println("==============================================================================================");
        System.out.println(" HAZRI CORE ANTI-PROXY SIMULATOR (Appendix D - 19 Scenarios)");
        System.out.println("==============================================================================================");
        System.out.printf("%-3s | %-50s | %-14s | %-4s | %-28s | %s%n",
                "#", "Scenario", "Verdict", "Risk", "Reasons", "Check");
        System.out.println("----+----------------------------------------------------+----------------+------+------------------------------+------");

        int failures = 0;
        for (AppendixDScenarios.ScenarioCase scenario : scenarios) {
            VerificationDecision decision = scenario.runner().get();
            boolean ok = scenario.matches(decision);
            if (!ok) {
                failures++;
            }
            String desc = scenario.description().length() > 50
                    ? scenario.description().substring(0, 47) + "..."
                    : scenario.description();
            String reasons = decision.reasonCodes().isEmpty() ? "-" : decision.reasonCodes().toString();
            if (reasons.length() > 28) {
                reasons = reasons.substring(0, 25) + "...";
            }
            System.out.printf("%-3d | %-50s | %-14s | %-4d | %-28s | %s%n",
                    scenario.number(),
                    desc,
                    decision.status(),
                    decision.riskScore().value(),
                    reasons,
                    ok ? "PASS" : "FAIL");
        }

        System.out.println("==============================================================================================");
        System.out.printf("Completed %d scenarios: %d passed, %d failed.%n",
                scenarios.size(), scenarios.size() - failures, failures);
        if (failures > 0) {
            System.exit(1);
        }
    }
}
