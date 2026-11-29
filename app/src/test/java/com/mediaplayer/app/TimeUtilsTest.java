package com.mediaplayer.app;

import com.mediaplayer.app.util.TimeUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TimeUtilsTest {

    @Test
    public void formatTime_shortAndLongDurations() {
        assertEquals("00:00", TimeUtils.formatTime(0));
        assertEquals("00:00", TimeUtils.formatTime(-500));
        assertEquals("00:03", TimeUtils.formatTime(3000));
        assertEquals("03:45", TimeUtils.formatTime(225_000));
        assertEquals("1:02:05", TimeUtils.formatTime(3_725_000));
    }

    @Test
    public void formatSpeed_variousRates() {
        assertEquals("1.0x", TimeUtils.formatSpeed(1.0f));
        assertEquals("1.5x", TimeUtils.formatSpeed(1.5f));
        assertEquals("1.25x", TimeUtils.formatSpeed(1.25f));
        assertEquals("0.75x", TimeUtils.formatSpeed(0.75f));
        assertEquals("2.0x", TimeUtils.formatSpeed(2.0f));
    }
}

