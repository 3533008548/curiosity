package io.github.curiosity.app

import java.net.Proxy
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** adb reverse carries TLS. Trust only this build's development certificate, including on shared devices. */
internal class Loopback(private val encodedCert: String) {
    private val cert by lazy {
        val input = Base64.getDecoder().decode(encodedCert).inputStream()
        CertificateFactory.getInstance("X.509").generateCertificate(input) as X509Certificate
    }
    private val factory by lazy {
        val keys = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setCertificateEntry("workstation", cert)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(keys) }
        SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }.socketFactory
    }

    fun open(path: String): HttpsURLConnection {
        require(path in setOf("/v1/editor", "/v1/releases/stable", "/v1/releases/assets/next.apk"))
        cert.checkValidity()
        return (URL("https://127.0.0.1:18763" + path).openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply {
            sslSocketFactory = factory
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 6_000
            readTimeout = 15_000
        }
    }
}
