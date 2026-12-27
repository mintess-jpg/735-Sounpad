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
    override fun attachBaseContext(base:Context)=super.attachBaseContext(Ui.context(base))
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        if(request==735 && result==RESULT_OK) data?.data?.takeIf(::validPair)?.let{ fill(it) }
    }
    private fun fill(uri:Uri){
        host.setText(uri.getQueryParameter("ip"))
        fingerprint.setText(uri.getQueryParameter("id"))
        code.setText(uri.getQueryParameter("code"))
        status.text=getString(R.string.scanned)
    }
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
        if(intent.action==Intent.ACTION_MAIN)base.addView(Button(this).apply {
            text=Ui.label(this@ShareActivity)
            setOnClickListener { if(worker?.isAlive!=true) Ui.choose(this@ShareActivity) }
        },-1,dp(50))
        status=title("",17f)
        form=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;base.addView(this) }
        fun field(s:String)=EditText(this).apply {
            hint=s;isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            form.addView(this,-1,dp(64))
        }
        form.addView(Button(this).apply {
            text=getString(R.string.scan)
            isAllCaps=false
            setTextColor(mint)
            setOnClickListener { startActivityForResult(Intent(this@ShareActivity,ScanActivity::class.java),735) }
        },-1,dp(54))
        host=field(getString(R.string.ip))
        fingerprint=field(getString(R.string.fingerprint))
        code=field(getString(R.string.share_code)).apply {inputType=android.text.InputType.TYPE_CLASS_NUMBER}
        action=Button(this).apply {
            setTextColor(Color.BLACK);setBackgroundColor(mint);isAllCaps=false
            base.addView(this,-1,dp(56))
            setOnClickListener{if(form.visibility==View.VISIBLE) pair() else send()}
        }
        disconnect=Button(this).apply{
            text=getString(R.string.forget);isAllCaps=false;base.addView(this)
            setOnClickListener {prefs.edit().clear().apply();host.text.clear();code.text.clear();fingerprint.text.clear();render()}
        }
        val pair=intent.action==Intent.ACTION_VIEW && intent.data?.let(::validPair)==true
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
        if(pair)fill(intent.data!!)
        if(sharing && queue.isEmpty()) status.text=getString(R.string.file_only)
        else if(sharing && prefs.contains("token")) send()
    }
    private fun render(pair:Boolean=false){
        val ready=prefs.contains("token") && !pair
        form.visibility=if(ready) View.GONE else View.VISIBLE
        action.visibility=if(ready && queue.isEmpty()) View.GONE else View.VISIBLE
        disconnect.visibility=if(ready) View.VISIBLE else View.GONE
        action.text=if(ready) getString(R.string.send) else getString(R.string.pair)
        status.text=if(ready) getString(R.string.connected)+" · "+prefs.getString("ip","")+"\n\n"+getString(R.string.steps) else
            getString(R.string.intro)
    }
    private fun failure(msg:String?):String = when(msg){
            "Kod keçərsizdir. Yeni kod al." -> getString(R.string.retry_code)
            "Yenidən qoşul" -> getString(R.string.retry_pair)
            "Yaddaşı yoxla və bir az sonra təkrar et" -> getString(R.string.storage)
            "Səs kanalı tapılmadı" -> getString(R.string.no_audio)
            "Mono və stereo dəstəklənir" -> getString(R.string.mono)
            "Səs 250 MB həddini keçir" -> getString(R.string.wav_large)
            "Səs hissəsi boşdur" -> getString(R.string.empty)
            "Dekoder cavab vermir" -> getString(R.string.decoder)
            else -> msg ?: getString(R.string.network)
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
                status.text=result.getOrElse { getString(R.string.failed)+" · "+failure(it.message) }
            }
        }
    }
    private fun pair(){
        val ip=host.text.toString().trim()
        val id=fingerprint.text.toString().trim().lowercase()
        val pin=code.text.toString().trim()
        runJob{
            require(ip.matches(Regex("[0-9.]{7,15}")) && InetAddress.getByName(ip).isSiteLocalAddress)
            require(id.matches(Regex("[a-f0-9]{12}|[a-f0-9]{64}")) && pin.matches(Regex("[0-9]{6}"))){getString(R.string.check_id)}
            val token=Link.token()
            connect(ip,id).use { socket ->
                val full=Link.fingerprint(socket.session.peerCertificates[0])
                val out=DataOutputStream(socket.outputStream)
                out.writeUTF("PAIR");out.writeUTF(token);out.writeUTF(pin);out.flush()
                val reply=DataInputStream(socket.inputStream).readUTF()
                check(reply=="OK"){reply}
                check(prefs.edit().putString("ip",ip).putString("id",full).putString("token",token).commit())
            }
            if(queue.isEmpty()) getString(R.string.paired) else getString(R.string.paired_send)
        }
    }
    private fun connect(ip:String,id:String):SSLSocket {
        val trust=object:X509TrustManager{
            override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain:Array<X509Certificate>,type:String){throw CertificateException()}
            override fun checkServerTrusted(chain:Array<X509Certificate>,type:String){
                if(id.length<12 || !Link.fingerprint(chain.first()).startsWith(id)) throw CertificateException(getString(R.string.wrong_id))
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
        try{return answer.poll(6,TimeUnit.SECONDS)?:error(getString(R.string.missing))}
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
            runOnUiThread{status.text=getString(R.string.processing)+" · "+name}
            val wav=File.createTempFile("share",".wav",cacheDir)
            val src=File.createTempFile("src",".tmp",cacheDir)
            try{
                val type=contentResolver.getType(uri).orEmpty()
                require(type.startsWith("audio/") || type.startsWith("video/")){getString(R.string.select)}
                require(uri.authority?.let{packageManager.resolveContentProvider(it,0)?.applicationInfo?.uid}!=android.os.Process.myUid())
                contentResolver.openInputStream(uri)!!.use { input ->
                    src.outputStream().use { output ->
                        val buf=ByteArray(65536)
                        var total=0L
                        while(true){
                            val n=input.read(buf)
                            if(n<0)break
                            total+=n
                            require(total<=AudioFiles.limit){getString(R.string.large)}
                            output.write(buf,0,n)
                        }
                    }
                }
                AudioFiles.decode(src,wav)
                runOnUiThread{status.text=getString(R.string.sending)+" · "+name}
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
        getString(R.string.added)+"\n"+done.joinToString("\n")
    }
    override fun onDestroy(){worker?.interrupt();super.onDestroy()}
}
