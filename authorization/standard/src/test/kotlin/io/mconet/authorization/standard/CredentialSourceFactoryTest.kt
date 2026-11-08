// Copyright © 2026 Mcont.

package io.mconet.authorization.standard

import io.mconet.core.domain.SecretValue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CredentialSourceFactoryTest {
    @Test
    fun concurrentReadsKeepTheirOwnSecrets() {
        val counter = AtomicInteger()
        val source =
            credentialSource {
                val mine = counter.incrementAndGet()
                delay(40)
                SecretValue.of("secret-$mine")
            }
        val texts =
            runBlocking {
                coroutineScope {
                    val first = async { source.getCredential() }
                    val second = async { source.getCredential() }
                    listOf(first.await(), second.await()).map { secret -> secret.expose { it } }
                }
            }
        assertEquals(setOf("secret-1", "secret-2"), texts.toSet())
        assertFalse(source.toString().contains("secret-1"))
        assertFalse(source.toString().contains("secret-2"))
    }
}
