package com.xnacro.hazri.core;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HazriCoreInfoTest {

    @Test
    void engineNameIsDefined() {
        assertThat(HazriCoreInfo.engineName()).isEqualTo("hazri-core/1.0");
    }
}
