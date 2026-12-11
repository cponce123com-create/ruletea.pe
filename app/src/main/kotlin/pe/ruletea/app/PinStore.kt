package pe.ruletea.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import android.os.SystemClock
import android.provider.Settings
import pe.ruletea.engine.AdminPin
import pe.ruletea.engine.PinAttemptState

/** One instance per application activity. Mutating/crypto methods must run on an IO dispatcher. */
class PinStore(
    context: Context,
    preferenceName: String="admin_access",
    keyAlias: String="pe.ruletea.admin.pin.v1",
    private val elapsed: ()->Long={SystemClock.elapsedRealtime()},
    private val bootOverride: (() -> Int)?=null
) {
    private val app=context.applicationContext
    private val prefs: SharedPreferences by lazy { app.getSharedPreferences(preferenceName,Context.MODE_PRIVATE) }
    private val vault=PinVault(keyAlias)
    @Volatile private var credential: PinCredential?=null
    @Volatile private var initialized=false
    @Volatile private var failed=false

    fun configured(): Boolean = credential!=null || failed
    fun available(): Boolean = initialized && !failed
    private fun bootCount(): Int=bootOverride?.invoke() ?: runCatching { Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,-1) }.getOrDefault(-1)
    fun remainingSeconds(): Long = credential?.attempts?.remainingSeconds(elapsed()) ?: 0

    /** Atomically migrate the salted legacy verifier and throttling state; never store a raw PIN. */
    @Synchronized fun initialize(): Boolean {
        if(initialized || failed) return available()
        return guarded {
            if(prefs.contains(ENCRYPTED)) {
                val encoded=checkNotNull(prefs.getString(ENCRYPTED,null))
                val value=vault.open(encoded,bootCount(),elapsed())
                // Write the authenticated v2 epoch before exposing access; fail closed on error.
                check(persist(value,false))
            } else if(prefs.contains("salt") || prefs.contains("hash") || prefs.contains("failures") || prefs.contains("blockedUntil")) {
                val salt=Base64.decode(checkNotNull(prefs.getString("salt",null)),Base64.NO_WRAP)
                val hash=Base64.decode(checkNotNull(prefs.getString("hash",null)),Base64.NO_WRAP)
                val attempts=PinAttemptState.fromLegacy(prefs.getInt("failures",0),prefs.getLong("blockedUntil",0),bootCount(),elapsed())
                check(persist(PinCredential(salt,hash,attempts),true))
            } else {
                // An orphaned key indicates interrupted creation or missing credential data, not first use.
                check(!vault.hasKey()) { "PIN_CIPHERTEXT_UNAVAILABLE" }
            }
            initialized=true
            true
        }
    }

    @Synchronized fun create(pin: String): Boolean {
        if(!available() || configured() || !AdminPin.valid(pin)) return false
        return guarded {
            val salt=AdminPin.newSalt()
            persist(PinCredential(salt,AdminPin.derive(pin,salt),PinAttemptState(boot=bootCount())),true)
        }
    }
    @Synchronized fun verify(pin: String): Boolean {
        if(!available()) return false
        val current=credential ?: return false
        val now=elapsed()
        if(current.attempts.remainingSeconds(now)>0) return false
        return guarded {
            val success=AdminPin.matches(pin,current.salt,current.hash)
            val next=current.copy(attempts=current.attempts.afterAttempt(success,now))
            // Persist failed attempts before responding; apply() could lose a lockout on process death.
            persist(next,false) && success
        }
    }
    @Synchronized fun change(old: String,replacement: String): Boolean {
        if(!AdminPin.valid(replacement) || !verify(old)) return false
        return guarded {
            val salt=AdminPin.newSalt()
            persist(PinCredential(salt,AdminPin.derive(replacement,salt),PinAttemptState(boot=bootCount())),false)
        }
    }
    private fun persist(value: PinCredential,allowKeyCreation: Boolean): Boolean {
        val encrypted=vault.seal(value,allowKeyCreation)
        // One durable transaction: never delete legacy credentials until the ciphertext is committed.
        val saved=prefs.edit().putString(ENCRYPTED,encrypted)
            .remove("salt").remove("hash").remove("failures").remove("blockedUntil").commit()
        if(!saved) return unavailable()
        credential=value
        return true
    }
    private fun guarded(action: ()->Boolean): Boolean = try { action() } catch(_: Exception) { unavailable() }
    private fun unavailable(): Boolean {
        failed=true
        Log.w("RuleteaSecurity","PIN_STORAGE_UNAVAILABLE")
        return false
    }
    private companion object { const val ENCRYPTED="pin_ciphertext_v1" }
}
