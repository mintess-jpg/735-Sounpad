package az.mintess.audio

import java.security.MessageDigest
import java.security.cert.Certificate
import java.security.SecureRandom
import java.util.Locale

object Link {
    const val PORT=8735
    const val TYPE="_sounpad735._tcp."
    fun hex(bytes: ByteArray)=bytes.joinToString("") { String.format(Locale.US,"%02x",it.toInt() and 255) }
    fun fingerprint(cert: Certificate)=hex(MessageDigest.getInstance("SHA-256").digest(cert.encoded))
    fun token()=hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
    fun service(id:String)="Sounpad-"+id.take(12)
}
