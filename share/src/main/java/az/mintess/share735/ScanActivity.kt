@file:Suppress("DEPRECATION")
package az.mintess.share735

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.Camera
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Only the luminance plane is decoded. No camera data is written to disk. */
class ScanActivity : Activity(), TextureView.SurfaceTextureListener {
    private lateinit var preview: TextureView
    private lateinit var hint: TextView
    private var camera: Camera? = null
    private val decoding = AtomicBoolean()
    private val worker = Executors.newSingleThreadExecutor()
    private var active = false
    private var asked = false
    private var nextFrame = 0L

    override fun attachBaseContext(base:android.content.Context) =
        super.attachBaseContext(az.mintess.audio.Ui.context(base))

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val dp = resources.displayMetrics.density
        val layout = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(12,16,20))
            setPadding((18*dp).toInt(),(24*dp).toInt(),(18*dp).toInt(),(24*dp).toInt())
        }
        hint=TextView(this).apply {
            text=getString(R.string.scan_help)
            setTextColor(Color.rgb(98,230,205))
            textSize=19f
            gravity=Gravity.CENTER
        }
        layout.addView(hint,-1,(108*dp).toInt())
        val frame=FrameLayout(this)
        preview=TextureView(this).apply { surfaceTextureListener=this@ScanActivity }
        frame.addView(preview)
        layout.addView(frame,-1,0)
        (frame.layoutParams as LinearLayout.LayoutParams).weight=1f
        layout.addView(Button(this).apply {
            text=getString(R.string.manual)
            isAllCaps=false
            setOnClickListener{finish()}
        },-1,(64*dp).toInt())
        setContentView(layout)
    }

    override fun onResume(){super.onResume();active=true;open()}
    override fun onPause(){active=false;releaseCamera();super.onPause()}
    override fun onDestroy(){worker.shutdownNow();super.onDestroy()}
    override fun onSurfaceTextureAvailable(t:SurfaceTexture,w:Int,h:Int)=open()
    override fun onSurfaceTextureDestroyed(t:SurfaceTexture):Boolean{releaseCamera();return true}
    override fun onSurfaceTextureUpdated(t:SurfaceTexture){}
    override fun onSurfaceTextureSizeChanged(t:SurfaceTexture,w:Int,h:Int){}
    override fun onRequestPermissionsResult(req:Int,p:Array<out String>,result:IntArray) {
        super.onRequestPermissionsResult(req,p,result)
        if(result.firstOrNull()==PackageManager.PERMISSION_GRANTED) open()
        else hint.setText(R.string.camera_error)
    }
    private fun releaseCamera(){
        camera?.let{c->runCatching{c.setPreviewCallback(null);c.stopPreview()};c.release()}
        camera=null
    }
    private fun open(){
        if(!active || !preview.isAvailable || camera!=null)return
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            if(!asked){asked=true;requestPermissions(arrayOf(android.Manifest.permission.CAMERA),735)}
            return
        }
        try {
            val info=Camera.CameraInfo()
            val id=(0 until Camera.getNumberOfCameras()).firstOrNull{
                Camera.getCameraInfo(it,info)
                info.facing==Camera.CameraInfo.CAMERA_FACING_BACK
            } ?: error("camera")
            val c=Camera.open(id)
            camera=c
            val params=c.parameters
            val size=params.supportedPreviewSizes.minByOrNull { kotlin.math.abs(it.width-1280)+kotlin.math.abs(it.height-720) }!!
            params.setPreviewSize(size.width,size.height)
            params.previewFormat=ImageFormat.NV21
            if(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in params.supportedFocusModes.orEmpty())
                params.focusMode=Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            c.parameters=params
            val angle=(info.orientation-windowManager.defaultDisplay.rotation*90+360)%360
            c.setDisplayOrientation(angle)
            val ratio=if(angle%180==0)size.width.toFloat()/size.height else size.height.toFloat()/size.width
            val scale=ratio*preview.height/preview.width
            preview.setTransform(Matrix().apply { setScale(maxOf(1f,scale),maxOf(1f,1f/scale),preview.width/2f,preview.height/2f) })
            c.setPreviewTexture(preview.surfaceTexture)
            c.setPreviewCallback { bytes,cam ->
                val now=android.os.SystemClock.elapsedRealtime()
                if(bytes!=null && active && now>=nextFrame && decoding.compareAndSet(false,true)){
                    nextFrame=now+150
                    worker.execute {
                        val uri=runCatching {
                            val y=PlanarYUVLuminanceSource(bytes,size.width,size.height,0,0,size.width,size.height,false)
                            Uri.parse(QRCodeReader().decode(BinaryBitmap(HybridBinarizer(y))).text)
                        }.getOrNull()
                        runOnUiThread {
                            if(active && camera===cam && uri!=null){
                                if(validPair(uri)){
                                    setResult(RESULT_OK,Intent().setData(uri))
                                    releaseCamera()
                                    finish()
                                } else hint.setText(R.string.wrong_qr)
                            }
                            decoding.set(false)
                        }
                    }
                }
            }
            c.startPreview()
        }catch(_:Exception){releaseCamera();hint.setText(R.string.camera_error)}
    }
}

fun validPair(uri:Uri):Boolean = uri.scheme=="share735" && uri.host=="pair" &&
    uri.getQueryParameter("ip").orEmpty().matches(Regex("[0-9.]{7,15}")) &&
    uri.getQueryParameter("id").orEmpty().matches(Regex("[0-9a-f]{64}")) &&
    uri.getQueryParameter("code").orEmpty().matches(Regex("[0-9]{6}"))
