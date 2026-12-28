package az.mintess.share735

import androidx.appcompat.app.AppCompatActivity
import android.content.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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

class ShareActivity: AppCompatActivity(){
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
    private lateinit var fields:View
    private lateinit var state:TextView
    private fun showFields(){
        fields.visibility=View.VISIBLE
        action.visibility=View.VISIBLE
        findViewById<View>(R.id.manual).visibility=View.GONE
    }
    override fun attachBaseContext(base:Context)=super.attachBaseContext(Ui.context(base))
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        if(request==735 && result==RESULT_FIRST_USER) showFields()
        if(request==735 && result==RESULT_OK) data?.data?.takeIf(::validPair)?.let{ fill(it) }
    }
    private fun fill(uri:Uri){
        showFields()
        host.setText(uri.getQueryParameter("ip"))
        fingerprint.setText(uri.getQueryParameter("id"))
        code.setText(uri.getQueryParameter("code"))
        status.text=getString(R.string.scanned)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share)
        if(intent.action==Intent.ACTION_MAIN) Updates.bind(this,findViewById(R.id.updates))
        else findViewById<View>(R.id.updates).visibility=View.GONE
        status=findViewById(R.id.status)
        state=findViewById(R.id.state)
        form=findViewById(R.id.form)
        fields=findViewById(R.id.fields)
        host=findViewById(R.id.host)
        fingerprint=findViewById(R.id.fingerprint)
        code=findViewById(R.id.code)
        action=findViewById(R.id.action)
        disconnect=findViewById(R.id.disconnect)
        findViewById<Button>(R.id.language).apply {
            text=Ui.label(this@ShareActivity)
            if(intent.action!=Intent.ACTION_MAIN)visibility=View.GONE
            setOnClickListener { Ui.choose(this@ShareActivity) }
        }
        findViewById<View>(R.id.manual).setOnClickListener { showFields() }
        findViewById<View>(R.id.scan).setOnClickListener {
            startActivityForResult(Intent(this,ScanActivity::class.java),735)
        }
        action.setOnClickListener{if(form.visibility==View.VISIBLE) pair() else send()}
        disconnect.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle(R.string.forget_question)
                .setNegativeButton(R.string.cancel,null)
                .setPositiveButton(R.string.forget){_,_->
                    prefs.edit().clear().apply()
                    host.text.clear(); code.text.clear(); fingerprint.text.clear()
                    fields.visibility=View.GONE
                    findViewById<View>(R.id.manual).visibility=View.VISIBLE
                    render()
                }.show()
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
        else if(!prefs.contains("token") && savedInstanceState?.getBoolean("manual")==true) showFields()
        if(sharing && queue.isEmpty()) status.text=getString(R.string.file_only)
        else if(sharing && prefs.contains("token")) send()
    }
    override fun onSaveInstanceState(outState: Bundle){
        outState.putBoolean("manual",fields.visibility==View.VISIBLE)
        super.onSaveInstanceState(outState)
    }
    private fun render(pair:Boolean=false){
        val ready=prefs.contains("token") && !pair
        form.visibility=if(ready) View.GONE else View.VISIBLE
        state.setText(if(ready) R.string.paired_heading else R.string.setup_heading)
        val showAction=if(ready) queue.isNotEmpty() else fields.visibility==View.VISIBLE
        action.visibility=if(showAction)View.VISIBLE else View.GONE
        disconnect.visibility=if(ready) View.VISIBLE else View.GONE
        action.text=if(ready) getString(R.string.send) else getString(R.string.pair)
        status.text=if(ready) getString(R.string.connected)+" · "+prefs.getString("ip","")+"\n\n"+getString(R.string.steps) else
            getString(R.string.intro)
    }
    private fun failure(error:Throwable):String = when(val msg=error.message){
            "Kod keçərsizdir. Yeni kod al." -> getString(R.string.retry_code)
            "Yenidən qoşul" -> getString(R.string.retry_pair)
            "Yaddaşı yoxla və bir az sonra təkrar et" -> getString(R.string.storage)
            "Səs kanalı tapılmadı" -> getString(R.string.no_audio)
            "Mono və stereo dəstəklənir" -> getString(R.string.mono)
            "Səs 250 MB həddini keçir" -> getString(R.string.wav_large)
            "Səs hissəsi boşdur" -> getString(R.string.empty)
            "Dekoder cavab vermir" -> getString(R.string.decoder)
            getString(R.string.check_id),getString(R.string.wrong_id),getString(R.string.missing),
            getString(R.string.select),getString(R.string.large),getString(R.string.invalid_ip) -> msg.orEmpty()
            else -> getString(when(error){
                is SSLHandshakeException, is CertificateException -> R.string.wrong_id
                is FileNotFoundException, is SecurityException -> R.string.file_unavailable
                is IllegalArgumentException -> R.string.unsupported
                else -> R.string.network
            })
    }
    private fun runJob(job:()->String){
        state.setText(if(form.visibility==View.VISIBLE)R.string.pairing else R.string.transferring)
        findViewById<View>(R.id.busy).visibility=View.VISIBLE
        findViewById<View>(R.id.language).isEnabled=false
        findViewById<View>(R.id.scan).isEnabled=false
        action.isEnabled=false;disconnect.isEnabled=false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        worker=thread {
            val result=runCatching { job() }
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                findViewById<View>(R.id.busy).visibility=View.GONE
                findViewById<View>(R.id.language).isEnabled=true
                findViewById<View>(R.id.scan).isEnabled=true
                if(result.isFailure)state.setText(R.string.failed)
                action.isEnabled=true;disconnect.isEnabled=true
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if(result.isSuccess) render()
                status.text=result.getOrElse { getString(R.string.failed)+" · "+failure(it) }
            }
        }
    }
    private fun pair(){
        val ip=host.text.toString().trim()
        val id=fingerprint.text.toString().trim().lowercase()
        val pin=code.text.toString().trim()
        runJob{
            require(ip.matches(Regex("[0-9.]{7,15}")) && runCatching { InetAddress.getByName(ip).isSiteLocalAddress }.getOrDefault(false)){getString(R.string.invalid_ip)}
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
            }?.substringBeforeLast('.')?.take(60)?:getString(R.string.default_sound)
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
