package az.mintess.soundpad735

import android.content.Context
import android.net.nsd.*
import android.security.keystore.*
import az.mintess.audio.*
import java.io.*
import java.security.*
import java.util.Date
import javax.net.ssl.*
import javax.security.auth.x500.X500Principal
import kotlin.concurrent.thread

class Receiver(private val context:Context, private val dir:File, private val changed:()->Unit) {
    private val prefs=context.getSharedPreferences("share",0)
    private val nsd=context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val registration=object:NsdManager.RegistrationListener {
        override fun onRegistrationFailed(s:NsdServiceInfo,e:Int){}
        override fun onUnregistrationFailed(s:NsdServiceInfo,e:Int){}
        override fun onServiceRegistered(s:NsdServiceInfo){}
        override fun onServiceUnregistered(s:NsdServiceInfo){}
    }
    @Volatile private var live=true
    @Volatile private var socket:SSLServerSocket?=null
    @Volatile var id=""
    @Volatile var code=""
    private var expires=0L
    private var failures=0
    val paired get()=prefs.contains("token")
    fun expired()=android.os.SystemClock.elapsedRealtime()>expires
    @Synchronized fun invite(){
        code=(100000+SecureRandom().nextInt(900000)).toString()
        expires=android.os.SystemClock.elapsedRealtime()+180000
        failures=0
    }
    @Synchronized fun revoke(){
        prefs.edit().remove("token").commit()
        code=""
    }
    @Synchronized private fun register(secret:String,token:String):Boolean {
        if(!live || code.isEmpty() || ++failures>6 || android.os.SystemClock.elapsedRealtime()>expires || secret!=code) return false
        require(token.matches(Regex("[a-f0-9]{64}")))
        if(!prefs.edit().putString("token",token).commit()) return false
        code=""
        return true
    }
    @Synchronized fun close(){
        live=false
        code=""
        runCatching { socket?.close() }
        runCatching { nsd.unregisterService(registration) }
    }
    fun start(error:(String)->Unit)=thread(isDaemon=true) {
        try {
            val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val alias="share735"
            if(!ks.containsAlias(alias)){
                val gen=KeyPairGenerator.getInstance("RSA","AndroidKeyStore")
                gen.initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(2048).setDigests("SHA-256","SHA-384","SHA-512")
                    .setSignaturePaddings("PKCS1","PSS")
                    .setCertificateSubject(X500Principal("CN=735 Sounpad"))
                    .setCertificateNotAfter(Date(System.currentTimeMillis()+630720000000L)).build())
                gen.generateKeyPair()
            }
            id=Link.fingerprint(ks.getCertificate(alias))
            val km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            km.init(ks,null)
            val tls=SSLContext.getInstance("TLS")
            tls.init(km.keyManagers,null,null)
            val listener=synchronized(this){
                if(!live) return@thread
                val l=tls.serverSocketFactory.createServerSocket(Link.PORT) as SSLServerSocket
                socket=l
                runCatching {
                    nsd.registerService(NsdServiceInfo().apply {
                        serviceName=Link.service(id); serviceType=Link.TYPE; port=Link.PORT
                    },NsdManager.PROTOCOL_DNS_SD,registration)
                }
                l
            }
            changed()
            val slots=java.util.concurrent.Semaphore(3)
            while(live){
                val c=listener.accept() as SSLSocket
                if(!slots.tryAcquire()) c.close() else thread(isDaemon=true){
                    try { c.use { handle(it) } } catch(_:Exception){} finally { slots.release() }
                }
            }
        } catch(e:Exception){if(live) error(e.message?:"Bağlantı xətası")}
    }
    private val uploading=java.util.concurrent.Semaphore(1)
    private fun handle(s:SSLSocket) {
        s.soTimeout=15000
        val input=DataInputStream(s.inputStream.buffered())
        val out=DataOutputStream(s.outputStream.buffered())
        fun reply(msg:String){out.writeUTF(msg);out.flush()}
        val cmd=input.readUTF()
        val token=input.readUTF()
        if(cmd=="PAIR"){
            if(register(input.readUTF(),token)){changed();reply("OK")}else reply("Kod keçərsizdir. Yeni kod al.")
            return
        }
        fun authorized()=live && token.isNotEmpty() && prefs.getString("token",null)==token
        if(cmd!="SEND" || !authorized()){reply("Yenidən qoşul");return}
        val name=input.readUTF().replace(Regex("[^\\p{L}\\p{N} _-]"),"_").trim().take(48).ifBlank{"Səs"}
        val size=input.readLong()
        if(size !in 45..AudioFiles.limit || size+10485760>dir.usableSpace || !uploading.tryAcquire()){
            reply("Yaddaşı yoxla və bir az sonra təkrar et");return
        }
        try{
            reply("READY")
            val tmp=File.createTempFile("incoming",".wav",dir.parentFile)
            try{
                val buf=ByteArray(65536)
                var left=size
                tmp.outputStream().use { dest ->
                    while(left>0 && authorized()){
                        val n=input.read(buf,0,minOf(left,buf.size.toLong()).toInt())
                        require(n>0)
                        dest.write(buf,0,n);left-=n
                    }
                }
                require(left==0L && authorized())
                val head=ByteArray(12)
                DataInputStream(tmp.inputStream()).use { it.readFully(head) }
                require(String(head,0,4)=="RIFF" && String(head,8,4)=="WAVE")
                var f=File(dir,"$name.wav")
                var n=2
                while(f.exists()) f=File(dir,"$name (${n++}).wav")
                check(tmp.renameTo(f))
                changed()
                reply("OK "+f.name)
            }finally{tmp.delete()}
        }finally{uploading.release()}
    }
}

