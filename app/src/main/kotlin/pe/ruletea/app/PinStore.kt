package pe.ruletea.app

import android.content.SharedPreferences
import android.util.Base64
import pe.ruletea.engine.AdminPin

class PinStore(private val prefs: SharedPreferences) {
    fun configured(): Boolean = prefs.contains("hash") || prefs.contains("salt")
    @Synchronized fun create(pin: String): Boolean {
        if(configured() || !AdminPin.valid(pin)) return false
        val salt=AdminPin.newSalt()
        val hash=AdminPin.derive(pin,salt)
        return prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP))
            .putString("hash",Base64.encodeToString(hash,Base64.NO_WRAP)).commit()
    }
    fun remainingSeconds(): Long {
        val remaining=prefs.getLong("blockedUntil",0)-System.currentTimeMillis()
        return ((remaining.coerceIn(0L,60_000L)+999L)/1000L)
    }
    @Synchronized fun verify(pin: String): Boolean {
        if(!configured() || remainingSeconds()>0) return false
        val ok=runCatching {
            val salt=Base64.decode(prefs.getString("salt",""),Base64.NO_WRAP)
            val hash=Base64.decode(prefs.getString("hash",""),Base64.NO_WRAP)
            AdminPin.matches(pin,salt,hash)
        }.getOrDefault(false)
        val edit=prefs.edit()
        if(ok) edit.remove("failures").remove("blockedUntil")
        else {
            val count=prefs.getInt("failures",0)+1
            if(count>=5) edit.putInt("failures",0).putLong("blockedUntil",System.currentTimeMillis()+60_000)
            else edit.putInt("failures",count)
        }
        edit.commit()
        return ok
    }
    @Synchronized fun change(old: String, replacement: String): Boolean {
        if(!AdminPin.valid(replacement) || !verify(old)) return false
        val salt=AdminPin.newSalt()
        val hash=AdminPin.derive(replacement,salt)
        return prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP))
            .putString("hash",Base64.encodeToString(hash,Base64.NO_WRAP)).commit()
    }
}
