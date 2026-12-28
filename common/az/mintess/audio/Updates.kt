@file:Suppress("DEPRECATION")
package az.mintess.audio

import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread
import org.json.JSONArray

class Updates private constructor(private val activity:AppCompatActivity,private val button:Button):DefaultLifecycleObserver {
    companion object {
        private const val repo="mintess-jpg/735-Sounpad"
        private const val releases="https://github.com/$repo/releases"
        private const val signer="085bea9e4d810ef5e4b6b748288460f357ed9085d72297acd251ab1ff9388643"
        fun bind(activity:AppCompatActivity,button:Button){
            val updates=Updates(activity,button)
            activity.lifecycle.addObserver(updates)
            button.text=activity.getString(UpdateStrings.update_title)+" · "+updates.installed.versionName
            button.setOnClickListener{updates.menu()}
        }
    }
    private val pkg=activity.packageName
    private val pm=activity.packageManager
    private val prefs=activity.getSharedPreferences("updates",0)
    private val flags=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    private val installed=pm.getPackageInfo(pkg,flags)
    private var pending:File?=null
    private var worker:Thread?=null
    @Volatile private var connection:HttpsURLConnection?=null
    private fun cert(p:PackageInfo):ByteArray {
        val list=if(Build.VERSION.SDK_INT>=28)p.signingInfo?.apkContentsSigners else p.signatures
        return requireNotNull(list?.singleOrNull()).toByteArray()
    }
    private fun digest(data:ByteArray)=Link.hex(MessageDigest.getInstance("SHA-256").digest(data))
    private fun menu(){
        var preview=prefs.getBoolean("preview",false)
        MaterialAlertDialogBuilder(activity)
            .setTitle(button.text)
            .setSingleChoiceItems(arrayOf(activity.getString(UpdateStrings.update_stable),activity.getString(UpdateStrings.update_preview)),if(preview)1 else 0){_,i->
                preview=i==1
                prefs.edit().putBoolean("preview",preview).apply()
            }
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(UpdateStrings.update_check){_,_->checkNow(preview)}
            .show()
    }
    private fun notice(text:Int){
        MaterialAlertDialogBuilder(activity).setTitle(UpdateStrings.update_title).setMessage(text)
            .setPositiveButton(android.R.string.ok,null).show()
    }
    private fun <T> job(busy:Int, work:()->T, done:(T)->Unit){
        if(worker!=null)return
        val normal=button.text
        button.isEnabled=false
        button.setText(busy)
        worker=thread(isDaemon=true){
            val result=runCatching(work)
            activity.runOnUiThread{
                worker=null
                if(activity.isFinishing || activity.isDestroyed)return@runOnUiThread
                button.text=normal
                button.isEnabled=true
                result.fold(done){notice(if(it is IOException)UpdateStrings.update_network else UpdateStrings.update_invalid)}
            }
        }
    }
    private fun read(url:String,limit:Long,out:OutputStream){
        var dest=URL(url)
        repeat(6){
            val host=dest.host.lowercase(java.util.Locale.US)
            require(dest.protocol=="https" && (host=="github.com" || host=="api.github.com" || host.endsWith(".githubusercontent.com")))
            val c=dest.openConnection() as HttpsURLConnection
            connection=c
            try {
                c.setRequestProperty("User-Agent","735-Android")
                c.instanceFollowRedirects=false
                c.useCaches=false
                c.connectTimeout=12000
                c.readTimeout=30000
                if(c.responseCode in listOf(301,302,303,307,308)){
                    dest=URL(dest,requireNotNull(c.getHeaderField("Location")))
                    return@repeat
                }
                if(c.responseCode!=200)throw IOException()
                var total=0L
                c.inputStream.use{input->
                    val buf=ByteArray(65536)
                    while(true){
                        if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
                        val n=input.read(buf)
                        if(n<0)break
                        total+=n
                        require(total<=limit)
                        out.write(buf,0,n)
                    }
                }
                return
            }finally{c.disconnect();connection=null}
        }
        throw IOException()
    }
    private fun bytes(url:String,max:Long)=ByteArrayOutputStream().apply{read(url,max,this)}.toByteArray()
    private fun checkNow(preview:Boolean){
        val certificate=runCatching { cert(installed) }.getOrNull()
        job(UpdateStrings.update_checking,{
            val pinned=activity.resources.openRawResource(UpdateRaw.release_signer).use{it.readBytes()}
            require(digest(pinned)==signer)
            val key=CertificateFactory.getInstance("X.509").generateCertificate(pinned.inputStream()).publicKey
            val list=JSONArray(bytes("https://api.github.com/repos/$repo/releases?per_page=20",2000000).toString(Charsets.UTF_8))
            val candidates=mutableListOf<ReleaseInfo>()
            for(i in 0 until list.length()){
                val release=list.getJSONObject(i)
                if(release.optBoolean("draft") || (!preview && release.optBoolean("prerelease")))continue
                val assets=release.getJSONArray("assets")
                if((0 until assets.length()).none{assets.getJSONObject(it).optString("name")=="updates.txt"})continue
                val tag=release.getString("tag_name")
                require(tag.matches(Regex("v[0-9][A-Za-z0-9.-]{0,80}")))
                candidates.add(ReleaseInfo.verified(bytes("$releases/download/$tag/updates.txt",16384),tag,pkg,key))
                if(!preview || !release.optBoolean("prerelease"))break
            }
            requireNotNull(candidates.maxByOrNull{it.code})
        }){info->
            if(info.code<=installed.versionCode)notice(UpdateStrings.update_current)
            else if(certificate==null || digest(certificate)!=signer){
                MaterialAlertDialogBuilder(activity).setTitle(info.version).setMessage(UpdateStrings.update_signer)
                    .setPositiveButton(UpdateStrings.update_releases){_,_->
                        runCatching {activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("$releases/tag/${info.tag}")))}
                            .onFailure {notice(UpdateStrings.update_blocked)}
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }else MaterialAlertDialogBuilder(activity).setTitle(activity.getString(UpdateStrings.update_title))
                .setMessage(activity.getString(UpdateStrings.update_available,installed.versionName,info.version))
                .setPositiveButton(UpdateStrings.update_download){_,_->download(info)}
                .setNegativeButton(android.R.string.cancel,null).show()
        }
    }
    private fun download(info:ReleaseInfo){
        job(UpdateStrings.update_downloading,{
            val name=if(pkg=="az.mintess.soundpad735")"735-Sounpad" else "735-Share"
            val dir=File(activity.cacheDir,"verified-apk").apply{mkdirs()}
            val target=File(dir,"$name-${info.version}.apk")
            val tmp=File.createTempFile("update-",".apk",dir)
            try{
                val md=MessageDigest.getInstance("SHA-256")
                java.security.DigestOutputStream(tmp.outputStream(),md).use{
                    read("$releases/download/${info.tag}/${target.name}",info.size,it)
                }
                require(tmp.length()==info.size && Link.hex(md.digest())==info.hash)
                val apk=requireNotNull(pm.getPackageArchiveInfo(tmp.path,flags))
                require(apk.packageName==pkg && apk.versionCode==info.code && apk.versionCode>installed.versionCode &&
                    apk.versionName==info.version && digest(cert(apk))==signer)
                require(tmp.renameTo(target))
                target
            }finally{tmp.delete()}
        }){file->
            if(Build.VERSION.SDK_INT>=26 && !pm.canRequestPackageInstalls()){
                MaterialAlertDialogBuilder(activity).setMessage(UpdateStrings.update_permission)
                    .setPositiveButton(UpdateStrings.update_settings){_,_->
                        pending=file
                        runCatching{activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$pkg")))}
                            .onFailure{pending=null;notice(UpdateStrings.update_blocked)}
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }else install(file)
        }
    }
    private fun install(file:File){
        runCatching{
            val uri=FileProvider.getUriForFile(activity,"$pkg.updates",file)
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure{notice(UpdateStrings.update_blocked)}
    }
    override fun onResume(owner:LifecycleOwner){
        val file=pending?:return
        pending=null
        if(Build.VERSION.SDK_INT<26 || pm.canRequestPackageInstalls())install(file)
        else notice(UpdateStrings.update_blocked)
    }
    override fun onDestroy(owner:LifecycleOwner){
        worker?.interrupt()
        connection?.disconnect()
    }
}
