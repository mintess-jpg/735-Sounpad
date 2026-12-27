package az.mintess.share735

import android.app.*
import android.content.*
import android.graphics.Color
import android.net.Uri
import android.net.nsd.*
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.*
import android.widget.*
import az.mintess.audio.*
import java.io.*
import java.net.*
import java.security.cert.*
import java.util.concurrent.*
import javax.net.ssl.*
import kotlin.concurrent.thread

class ShareActivity: Activity(){
    private val prefs by lazy { getSharedPreferences("car",MODE_PRIVATE) }
    private lateinit var status:TextView
    private lateinit var form:LinearLayout
    private lateinit var host:EditText
    private lateinit var fingerprint:EditText
    private lateinit var code:EditText
    private lateinit var action:Button
    private lateinit var disconnect:Button
    private val queue=mutableListOf<Uri>()
    private var worker:Thread?=null
    private val mint=Color.rgb(98,230,205)
    private fun dp(n:Int)=(resources.displayMetrics.density*n).toInt()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val base=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(dp(24),dp(40),dp(24),dp(24)) }
        val scroll=ScrollView(this).apply {setBackgroundColor(Color.rgb(12,16,20));addView(base)}
        setContentView(scroll)
        fun title(s:String,size:Float)=TextView(this).apply{
            text=s;textSize=size;setTextColor(if(size>20) mint else Color.WHITE)
            setPadding(0,dp(12),0,dp(16));base.addView(this)
        }
        title("735 Share",32f)
        status=title("",17f)
        form=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;base.addView(this) }
        fun field(s:String)=EditText(this).apply {
            hint=s;isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            form.addView(this,-1,dp(64))
        }
        host=field("Maşının IP ünvanı")
        fingerprint=field("Cihaz ID · 12 işarə")
        code=field("735 Share kodu").apply {inputType=android.text.InputType.TYPE_CLASS_NUMBER}
        action=Button(this).apply {
            setTextColor(Color.BLACK);setBackgroundColor(mint);isAllCaps=false
            base.addView(this,-1,dp(56))
            setOnClickListener{if(form.visibility==View.VISIBLE) pair() else send()}
        }
        disconnect=Button(this).apply{
            text="Bağlantını sil";isAllCaps=false;base.addView(this)
            setOnClickListener {prefs.edit().clear().apply();host.text.clear();code.text.clear();fingerprint.text.clear();render()}
        }
        val pair=intent.action==Intent.ACTION_VIEW && intent.data?.scheme=="share735"
        if(pair){
            val uri=intent.data!!
            host.setText(uri.getQueryParameter("ip"))
            fingerprint.setText(uri.getQueryParameter("id"))
            code.setText(uri.getQueryParameter("code"))
        }
        val sharing=intent.action==Intent.ACTION_SEND || intent.action==Intent.ACTION_SEND_MULTIPLE
        if(sharing){
            val clips=intent.clipData
            if(clips!=null) for(i in 0 until clips.itemCount) clips.getItemAt(i).uri?.let { queue.add(it) }
            if(queue.isEmpty()){
                if(intent.action==Intent.ACTION_SEND) intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let{queue.add(it)}
                else intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let{queue.addAll(it)}
            }
            queue.removeAll{it.scheme!="content"}
        }
        render(pair)
        if(sharing && queue.isEmpty()) status.text="Audio və ya video faylı paylaş. Təkcə link kifayət etmir."
        else if(sharing && prefs.contains("token")) send()
    }
    private fun render(pair:Boolean=false){
        val ready=prefs.contains("token") && !pair
        form.visibility=if(ready) View.GONE else View.VISIBLE
        action.visibility=if(ready && queue.isEmpty()) View.GONE else View.VISIBLE
        disconnect.visibility=if(ready) View.VISIBLE else View.GONE
        action.text=if(ready) "Göndər" else "Maşına qoşul"
        status.text=if(ready) "Qoşulub · "+prefs.getString("ip","")+"\n\nQalereyada videonu seç → Paylaş → 735 Share." else
            "Eyni Wi-Fi şəbəkəsində Sounpad → Telefon → 735 Share bölməsini aç. Kameradan QR kodu oxut və ya məlumatları daxil et."
    }
    private fun runJob(job:()->String){
        action.isEnabled=false;disconnect.isEnabled=false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        worker=thread {
            val result=runCatching { job() }
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                action.isEnabled=true;disconnect.isEnabled=true
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if(result.isSuccess) render()
                status.text=result.getOrElse { "Alınmadı · "+(it.message?:"Şəbəkəni yoxla") }
            }
        }
    }
    private fun pair(){
        val ip=host.text.toString().trim()
        val id=fingerprint.text.toString().trim().lowercase()
        val pin=code.text.toString().trim()
        runJob{
            require(ip.matches(Regex("[0-9.]{7,15}")) && InetAddress.getByName(ip).isSiteLocalAddress)
            require(id.matches(Regex("[a-f0-9]{12}|[a-f0-9]{64}")) && pin.matches(Regex("[0-9]{6}"))){"Cihaz ID və kodu yoxla"}
            val token=Link.token()
            connect(ip,id).use { socket ->
                val full=Link.fingerprint(socket.session.peerCertificates[0])
                val out=DataOutputStream(socket.outputStream)
                out.writeUTF("PAIR");out.writeUTF(token);out.writeUTF(pin);out.flush()
                val reply=DataInputStream(socket.inputStream).readUTF()
                check(reply=="OK"){reply}
                check(prefs.edit().putString("ip",ip).putString("id",full).putString("token",token).commit())
            }
            if(queue.isEmpty()) "Qoşuldu. Qalereyada faylı seç → Paylaş → 735 Share." else "Qoşuldu. Faylı göndərmək üçün Göndər düyməsinə toxun."
        }
    }
    private fun connect(ip:String,id:String):SSLSocket {
        val trust=object:X509TrustManager{
            override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain:Array<X509Certificate>,type:String){throw CertificateException()}
            override fun checkServerTrusted(chain:Array<X509Certificate>,type:String){
                if(id.length<12 || !Link.fingerprint(chain.first()).startsWith(id)) throw CertificateException("Cihaz ID fərqlidir")
            }
        }
        val tls=SSLContext.getInstance("TLS").apply {init(null,arrayOf<TrustManager>(trust),null)}
        val socket=tls.socketFactory.createSocket() as SSLSocket
        try{
            socket.connect(InetSocketAddress(ip,Link.PORT),2500)
            socket.soTimeout=10000
            socket.startHandshake()
            return socket
        }catch(e:Exception){socket.close();throw e}
    }
    private fun discover(id:String):String {
        val nsd=getSystemService(NSD_SERVICE) as NsdManager
        val answer=ArrayBlockingQueue<String>(1)
        val listener=object:NsdManager.DiscoveryListener{
            override fun onDiscoveryStarted(t:String){}
            override fun onDiscoveryStopped(t:String){}
            override fun onStartDiscoveryFailed(t:String,e:Int){}
            override fun onStopDiscoveryFailed(t:String,e:Int){}
            override fun onServiceLost(s:NsdServiceInfo){}
            override fun onServiceFound(s:NsdServiceInfo){
                if(!s.serviceName.startsWith(Link.service(id)))return
                nsd.resolveService(s,object:NsdManager.ResolveListener{
                    override fun onResolveFailed(s:NsdServiceInfo,e:Int){}
                    override fun onServiceResolved(s:NsdServiceInfo){s.host?.hostAddress?.let {answer.offer(it)}}
                })
            }
        }
        nsd.discoverServices(Link.TYPE,NsdManager.PROTOCOL_DNS_SD,listener)
        try{return answer.poll(6,TimeUnit.SECONDS)?:error("Maşın tapılmadı. Sounpad və 735 Share qəbulunu aç.")}
        finally{runCatching{nsd.stopServiceDiscovery(listener)}}
    }
    private fun send()=runJob{
        val id=prefs.getString("id",null)!!
        val token=prefs.getString("token",null)!!
        val done=mutableListOf<String>()
        while(queue.isNotEmpty()){
            val uri=queue.first()
            val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
                if(it.moveToFirst())it.getString(0) else null
            }?.substringBeforeLast('.')?.take(60)?:"Siqnal"
            runOnUiThread{status.text="Səs hazırlanır · $name"}
            val wav=File.createTempFile("share",".wav",cacheDir)
            val src=File.createTempFile("src",".tmp",cacheDir)
            try{
                val type=contentResolver.getType(uri).orEmpty()
                require(type.startsWith("audio/") || type.startsWith("video/")){"Audio və ya video seç"}
                require(uri.authority?.let{packageManager.resolveContentProvider(it,0)?.applicationInfo?.uid}!=android.os.Process.myUid())
                contentResolver.openInputStream(uri)!!.use { input ->
                    src.outputStream().use { output ->
                        val buf=ByteArray(65536)
                        var total=0L
                        while(true){
                            val n=input.read(buf)
                            if(n<0)break
                            total+=n
                            require(total<=AudioFiles.limit){"Fayl 250 MB-dan böyükdür"}
                            output.write(buf,0,n)
                        }
                    }
                }
                AudioFiles.decode(src,wav)
                runOnUiThread{status.text="Göndərilir · $name"}
                val socket=try{connect(prefs.getString("ip","")!!,id)}catch(_:Exception){
                    val ip=discover(id)
                    connect(ip,id).also {prefs.edit().putString("ip",ip).apply()}
                }
                socket.use {
                    val out=DataOutputStream(it.outputStream.buffered())
                    val input=DataInputStream(it.inputStream)
                    out.writeUTF("SEND");out.writeUTF(token);out.writeUTF(name);out.writeLong(wav.length());out.flush()
                    val ready=input.readUTF()
                    check(ready=="READY"){ready}
                    wav.inputStream().use {file->file.copyTo(out,65536)}
                    out.flush()
                    val reply=input.readUTF()
                    check(reply.startsWith("OK ")){reply}
                    done.add(reply.drop(3))
                }
                queue.removeAt(0)
            }finally{src.delete();wav.delete()}
        }
        "Maşına əlavə olundu\n"+done.joinToString("\n")
    }
    override fun onDestroy(){worker?.interrupt();super.onDestroy()}
}
