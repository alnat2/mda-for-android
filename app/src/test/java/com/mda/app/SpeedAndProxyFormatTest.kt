package com.mda.app

import com.mda.app.data.model.ProxyRuntimeStatus
import com.mda.app.playback.DEFAULT_AUDIOBOOK_SPEED
import com.mda.app.playback.DEFAULT_PODCAST_SPEED
import com.mda.app.playback.PlaybackUiState
import com.mda.app.playback.formatMdaSpeedLabel
import com.mda.app.playback.parseMdaSpeedLabel
import com.mda.app.ui.screens.settings.formatProxyDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedAndProxyFormatTest {

    @Test
    fun defaultsMatchMdaSpec() {
        val state = PlaybackUiState()
        assertEquals(1.3f, state.podcastSpeed, 0.001f)
        assertEquals(1.0f, state.audiobookSpeed, 0.001f)
        assertEquals(1.3f, DEFAULT_PODCAST_SPEED, 0.001f)
        assertEquals(1.0f, DEFAULT_AUDIOBOOK_SPEED, 0.001f)
    }

    @Test
    fun speedLabelParseAndFormatMatchMdaBackend() {
        assertEquals(1.3f, parseMdaSpeedLabel("Speed 1.3x"))
        assertEquals(1.3f, parseMdaSpeedLabel("SPEED 1.3x"))
        assertEquals(1.0f, parseMdaSpeedLabel("Speed 1x"))
        assertEquals(0.75f, parseMdaSpeedLabel("Speed 0.75x"))
        assertEquals(1.5f, parseMdaSpeedLabel("1.5"))
        assertEquals(null, parseMdaSpeedLabel("NaN"))

        assertEquals("Speed 0.5x", formatMdaSpeedLabel(0.5f))
        assertEquals("Speed 0.75x", formatMdaSpeedLabel(0.75f))
        assertEquals("Speed 1x", formatMdaSpeedLabel(1.0f))
        assertEquals("Speed 1x", formatMdaSpeedLabel(1.004f))
        assertEquals("Speed 1.3x", formatMdaSpeedLabel(1.3f))
        assertEquals("Speed 1.5x", formatMdaSpeedLabel(1.5f))
        assertEquals("Speed 2x", formatMdaSpeedLabel(2.0f))
        assertEquals("Speed 1x", formatMdaSpeedLabel(Float.NaN))
    }

    @Test
    fun proxyDescriptionMatchesMdaAndFigma1742_7438() {
        assertEquals(
            "Proxy runtime configuration is not available." to false,
            formatProxyDescription(proxyConfigured = false, proxyEnabled = false, proxyStatus = null),
        )
        assertEquals(
            "Turn on if direct connection update fails." to false,
            formatProxyDescription(proxyConfigured = true, proxyEnabled = false, proxyStatus = null),
        )
        val (okText, okError) = formatProxyDescription(
            proxyConfigured = true,
            proxyEnabled = true,
            proxyStatus = ProxyRuntimeStatus(
                proxyEnabled = true,
                proxyConfigured = true,
                status = "ok",
                externalIp = "43.32.112.45",
                country = "UK",
            ),
        )
        assertEquals("Current IP: 43.32.112.45\nGeo: UK", okText)
        assertFalse(okError)

        val (errText, errFlag) = formatProxyDescription(
            proxyConfigured = true,
            proxyEnabled = true,
            proxyStatus = ProxyRuntimeStatus(status = "error", error = "boom"),
        )
        assertEquals("Information is unavailable due to an error.", errText)
        assertTrue(errFlag)

        assertEquals(
            "Checking proxy status..." to false,
            formatProxyDescription(proxyConfigured = true, proxyEnabled = true, proxyStatus = null),
        )
        assertEquals(
            "Turn on if direct connection update fails." to false,
            formatProxyDescription(
                proxyConfigured = true,
                proxyEnabled = true,
                proxyStatus = ProxyRuntimeStatus(status = "off"),
            ),
        )
        assertEquals(
            "Proxy is on" to false,
            formatProxyDescription(
                proxyConfigured = true,
                proxyEnabled = true,
                proxyStatus = ProxyRuntimeStatus(status = "ok"),
            ),
        )
    }
}
