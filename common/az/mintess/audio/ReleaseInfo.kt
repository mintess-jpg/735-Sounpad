package az.mintess.audio

import java.security.Signature
import java.security.PublicKey

internal data class ReleaseInfo(val tag:String, val code:Int, val version:String, val size:Long, val hash:String) {
    companion object {
        fun verified(bytes:ByteArray, tag:String, pkg:String, key:PublicKey):ReleaseInfo {
            require(bytes.size in 1..16384)
            val lines=bytes.toString(Charsets.UTF_8).trimEnd().split('\n')
            require(lines.size==4 && lines.first()==tag && tag.matches(Regex("v[0-9][A-Za-z0-9.-]{0,80}")))
            val payload=lines.take(3).joinToString("\n",postfix="\n").toByteArray()
            val sig=lines.last()
            require(sig.matches(Regex("[0-9a-f]{512,1024}")) && sig.length%2==0)
            val verifier=Signature.getInstance("SHA256withRSA")
            verifier.initVerify(key)
            verifier.update(payload)
            require(verifier.verify(ByteArray(sig.length/2){sig.substring(it*2,it*2+2).toInt(16).toByte()}))
            val parts=lines.subList(1,3).single{it.startsWith("$pkg ")}.split(' ')
            require(parts.size==5 && parts[2].matches(Regex("[0-9][0-9a-zA-Z.-]{0,40}")))
            require(parts[4].matches(Regex("[0-9a-f]{64}")) && parts[3].toLong() in 1..134217728L)
            return ReleaseInfo(tag,parts[1].toInt(),parts[2],parts[3].toLong(),parts[4])
        }
    }
}
