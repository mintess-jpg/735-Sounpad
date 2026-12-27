package az.mintess.soundpad735

import java.io.*
import kotlin.math.*
import az.mintess.audio.AudioFiles

object SignalPack {
    // The on-disk names are stable identifiers for existing favorites and pad settings.
    private val names=listOf("Qısa impuls","İki impuls","Yumşaq ton","Dalğa","Eniş","Klik")
    private val labels=intArrayOf(R.string.pulse,R.string.double_pulse,R.string.soft_tone,R.string.wave,R.string.fall,R.string.click)
    fun label(file:File,context:android.content.Context):String? {
        val index=names.indexOfFirst { file.name=="735 · $it.wav" }
        return if(index<0)null else "735 · "+context.getString(labels[index])
    }
    fun install(group:Int,dir:File):Int {
        var added=0
        for(i in group*3..group*3+2){
            val dest=File(dir,"735 · "+names[i]+".wav")
            if(dest.exists())continue
            val tmp=File.createTempFile("signal",".wav",dir.parentFile)
            try {
                val hz=44100
                val duration=listOf(.28,.52,.65,.56,.48,.12)[i]
                val pcm=ByteArray((hz*duration).toInt()*2)
                var phase=0.0
                for(j in 0 until pcm.size/2) {
                    val t=j.toDouble()/hz
                    val local=if(i==1)t%.26 else t
                    val length=if(i==1).17 else duration
                    val env=minOf(1.0,local/.012,(length-local)/.05).coerceAtLeast(0.0)
                    val freq=when(i){0->540.0;1->620.0;2->380.0;3->320+450*t;4->680-720*t;else->900*exp(-12*t)}
                    phase+=2*PI*freq/hz
                    val value=(env*9000*(sin(phase)+.12*sin(phase*2))).toInt()
                    pcm[2*j]=value.toByte();pcm[2*j+1]=(value shr 8).toByte()
                }
                RandomAccessFile(tmp,"rw").use{it.seek(44);it.write(pcm);AudioFiles.header(it,hz,1)}
                check(tmp.renameTo(dest))
                added++
            }finally{tmp.delete()}
        }
        return added
    }
}
