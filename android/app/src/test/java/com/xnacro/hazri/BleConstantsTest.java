package com.xnacro.hazri;

import com.xnacro.hazri.sensing.BleConstants;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for BLE beacon 8-byte token encoding and decoding.
 */
public class BleConstantsTest {

    @Test
    public void convertsBetweenEightByteTokenAndLowercaseHex() {
        byte[] bytes = BleConstants.hexToBytes("0123456789ABCDEF");
        assertThat(bytes).isNotNull().hasSize(8);
        assertThat(BleConstants.bytesToHex(bytes)).isEqualTo("0123456789abcdef");

        assertThat(BleConstants.hexToBytes("short")).isNull();
        assertThat(BleConstants.hexToBytes("zzzzzzzzzzzzzzzz")).isNull();
    }
}
