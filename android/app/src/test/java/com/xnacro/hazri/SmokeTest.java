package com.xnacro.hazri;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class SmokeTest {

    @Test
    public void applicationIdMatchesMasterSpec() {
        assertThat(BuildConfig.APPLICATION_ID).isEqualTo("com.xnacro.hazri");
    }
}
