package az.mintess.audio

import android.media.*
import java.io.*
import java.nio.*
import kotlin.math.*

object AudioFiles {
    const val limit = 250L * 1024 * 1024

    fun header(file: RandomAccessFile, rate: Int, channels: Int) {
        val size = (file.length() - 44).toInt()
        require(size > 0)
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray())
        h.putInt(16).putShort(1).putShort(channels.toShort()).putInt(rate)
        h.putInt(rate*channels*2).putShort((channels*2).toShort()).putShort(16)
        h.put("data".toByteArray()).putInt(size)
        file.seek(0)
        file.write(h.array())
    }

    // Convert the first audio track to a bounded PCM file or measure its level.
    fun decode(src: File, dest: File?, startMs: Long=0, endMs: Long=Long.MAX_VALUE/1000): Double {
        val ex=MediaExtractor()
        var decoder: MediaCodec?=null
        var writer: RandomAccessFile?=null
        var power=0.0
        var samples=0L
        try {
            ex.setDataSource(src.path)
            val idx=(0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true
            } ?: error("Səs kanalı tapılmadı")
            ex.selectTrack(idx)
            val fmt=ex.getTrackFormat(idx)
            val origin=ex.sampleTime.coerceAtLeast(0L)
            if(startMs>0) ex.seekTo(origin+startMs*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val codec=MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            decoder=codec
            codec.configure(fmt,null,null,0)
            codec.start()
            val info=MediaCodec.BufferInfo()
            var eos=false
            var rate=0
            var channels=0
            writer=dest?.let { RandomAccessFile(it,"rw").apply { setLength(0);seek(44) } }
            var last=android.os.SystemClock.elapsedRealtime()
            while(!Thread.currentThread().isInterrupted) {
                check(android.os.SystemClock.elapsedRealtime()-last<20000) { "Dekoder cavab vermir" }
                if(!eos) {
                    val i=codec.dequeueInputBuffer(5000)
                    if(i>=0) {
                        val t=ex.sampleTime
                        val n=if(t<0 || t-origin>=endMs*1000) -1 else ex.readSampleData(codec.getInputBuffer(i)!!,0)
                        eos=n<0
                        codec.queueInputBuffer(i,0,n.coerceAtLeast(0),t.coerceAtLeast(0),if(eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if(!eos) ex.advance()
                    }
                }
                val o=codec.dequeueOutputBuffer(info,10000)
                if(o<0) continue
                last=android.os.SystemClock.elapsedRealtime()
                if(info.size>0) {
                    val out=codec.getOutputBuffer(o)!!
                    out.position(info.offset)
                    out.limit(info.offset+info.size)
                    out.order(ByteOrder.nativeOrder())
                    val format=codec.outputFormat
                    rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    require(channels in 1..2) { "Mono və stereo dəstəklənir" }
                    val encoding=if(format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    val floats=encoding==AudioFormat.ENCODING_PCM_FLOAT
                    require(floats || encoding==AudioFormat.ENCODING_PCM_16BIT)
                    val data=ByteBuffer.allocate(info.size).order(ByteOrder.LITTLE_ENDIAN)
                    val frames=info.size/(channels*(if(floats) 4 else 2))
                    for(frame in 0 until frames) {
                        val time=info.presentationTimeUs-origin+frame*1000000L/rate
                        val keep=time>=startMs*1000 && time<endMs*1000
                        repeat(channels) {
                            val v=if(floats) (out.float*32767).toInt().coerceIn(-32768,32767) else out.short.toInt()
                            if(keep) {
                                if(writer!=null) data.putShort(v.toShort()) else power+=v.toDouble()*v
                                samples++
                            }
                        }
                    }
                    if(writer!=null) {
                        require(samples*2+44<=limit) { "Səs 250 MB həddini keçir" }
                        writer.write(data.array(),0,data.position())
                    }
                }
                codec.releaseOutputBuffer(o,false)
                if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0) break
            }
            check(!Thread.currentThread().isInterrupted && samples>0) { "Səs hissəsi boşdur" }
            if(writer!=null) header(writer,rate,channels)
            return sqrt(power/samples)/32768.0
        } finally {
            writer?.close()
            decoder?.release()
            ex.release()
        }
    }
}
