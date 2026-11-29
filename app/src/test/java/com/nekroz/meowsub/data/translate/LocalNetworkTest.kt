package com.nekroz.meowsub.data.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {

    @Test
    fun privateAddressesAreLocal() {
        listOf(
            "http://10.143.85.195:8080/v1",
            "http://172.20.0.5/v1",
            "http://192.168.1.10:11434/v1",
            "http://169.254.3.4",
            "http://100.101.102.103:8080", // CGNAT, e.g. Tailscale
            "http://[fd12::1]:8080/v1",
            "http://[fe80::1]/v1",
            "http://mypc:1234/v1",
            "http://nas.local:8080/v1",
        ).forEach { assertTrue(it, LocalNetwork.isLocal(it)) }
    }

    @Test
    fun publicAndLoopbackAddressesAreNot() {
        listOf(
            "https://api.openai.com/v1",
            "https://openrouter.ai/api/v1",
            "http://8.8.8.8/v1",
            "http://172.32.0.1/v1",
            "http://localhost:8080/v1",
            "http://127.0.0.1:8080/v1",
            "not a url",
            "",
        ).forEach { assertFalse(it, LocalNetwork.isLocal(it)) }
    }
}
