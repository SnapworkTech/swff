package io.swff.android

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Test

class SwffConfigTest {
    @Test
    fun testThrowsExceptionIfNoProxyUrlAndNoClientKey() {
        assertThatThrownBy {
            SwffConfig.newBuilder("testApp").build()
        }.isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun testThrowsExceptionIfNoProxyUrl() {
        assertThatThrownBy {
            SwffConfig.newBuilder("testApp")
                .clientKey("some-key")
                .build()
        }.isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun testThrowsExceptionIfNoClientKey() {
        assertThatThrownBy {
            SwffConfig.newBuilder("testApp")
                .proxyUrl("https://io.getunleash.io/demo/proxy")
                .build()
        }.isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun testDefaultSwffConfig() {
        val config = SwffConfig.newBuilder("testApp")
            .proxyUrl("https://io.getunleash.io/demo/proxy")
            .clientKey("some-key")
            .build()
        assertThat(config.appName).isEqualTo("testApp")
        assertThat(config.instanceId).isNotEmpty()
        assertThat(config.proxyUrl).isEqualTo("https://io.getunleash.io/demo/proxy")
        assertThat(config.clientKey).isEqualTo("some-key")
    }

    @Test
    fun testDisablingMetricsAndPollingIsPossibleForTesting() {
        val config = SwffConfig.newBuilder("testApp")
            .pollingStrategy.enabled(false)
            .metricsStrategy.enabled(false)
            .build()

        assertThat(config.proxyUrl).isNull()
        assertThat(config.clientKey).isNull()
    }
}