package ro.drivingcoach.data.obd

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

internal class IdentityVault(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("vehicle_checks", Context.MODE_PRIVATE)

    // Removes the stored fingerprint for one vehicle. When none remain, the signing key is deleted too, so nothing derived from a
    // vehicle can be compared again.
    fun forget(vehicle: InstanceId) = retainOnly { it != vehicle.value }

    // Keeps fingerprints only for vehicles the garage still holds. Finishes a removal that an earlier run did not complete.
    fun retainOnly(keep: Set<InstanceId>) = retainOnly { name -> keep.any { it.value == name } }

    private fun retainOnly(keep: (String) -> Boolean) {
        val edit = preferences.edit()
        preferences.all.keys
            .filterNot(keep)
            .forEach { edit.remove(it) }
        check(edit.commit())
        if (preferences.all.isEmpty()) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
        }
    }

    // Enrollment is restricted to the parked setup flow. Recording can compare an existing fingerprint.
    fun compare(
        vehicle: InstanceId,
        bytes: ByteArray,
        enroll: Boolean = true,
    ): IdentityEvidence {
        val saved = preferences.getString(vehicle.value, null)
        if (saved == null && !enroll) return IdentityEvidence.UNAVAILABLE
        val alias = ALIAS
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing == null && !enroll) return IdentityEvidence.UNAVAILABLE
        val key =
            existing ?: KeyGenerator
                .getInstance(
                    KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
                    "AndroidKeyStore",
                ).run {
                    init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).build())
                    generateKey()
                }
        val digest =
            Mac.getInstance("HmacSHA256").run {
                init(key)
                update(vehicle.value.toByteArray())
                doFinal(bytes)
            }
        if (saved == null) {
            check(preferences.edit().putString(vehicle.value, Base64.encodeToString(digest, Base64.NO_WRAP)).commit())
            return IdentityEvidence.ENROLLED
        }
        return if (MessageDigest.isEqual(
                digest,
                Base64.decode(saved, Base64.NO_WRAP),
            )
        ) {
            IdentityEvidence.MATCH
        } else {
            IdentityEvidence.MISMATCH
        }
    }

    private companion object {
        const val ALIAS = "coach-identity-v1"
    }
}
