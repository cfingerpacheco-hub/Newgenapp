package br.com.playlistdrop;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.util.concurrent.CancellationException;

final class AudioConverter {
    interface Monitor {
        void checkpoint() throws InterruptedException;
        void progress(int percent);
    }
    static void convert(Context context, Uri source, File dest, String format, int quality, Monitor monitor) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        PcmWriter writer = null;
        try {
            ex.setDataSource(context, source, null);
            MediaFormat inputFormat = null;
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){
                    ex.selectTrack(i); inputFormat=f;break;
                }
            }
            if(inputFormat==null)throw new IOException("O arquivo não contém faixa de áudio compatível.");
            long duration=inputFormat.containsKey(MediaFormat.KEY_DURATION)?inputFormat.getLong(MediaFormat.KEY_DURATION):0;
            String mime=inputFormat.getString(MediaFormat.KEY_MIME);
            inputFormat.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            codec=MediaCodec.createDecoderByType(mime);
            codec.configure(inputFormat,null,null,0);
            codec.start();
            boolean inEos=false,outEos=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            int encoding=AudioFormat.ENCODING_PCM_16BIT;
            int rate=0, channels=0, lastProgress=-1;
            long lastActivity=System.nanoTime();
            while(!outEos){
                long pauseStart=System.nanoTime();
                monitor.checkpoint();
                lastActivity += System.nanoTime()-pauseStart;
                if(!inEos){
                    int input=codec.dequeueInputBuffer(10000);
                    if(input>=0){
                        ByteBuffer b=codec.getInputBuffer(input);
                        if(b==null)throw new IOException("Decodificador sem buffer de entrada.");
                        b.clear();
                        int n=ex.readSampleData(b,0);
                        if(n<0){
                            codec.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inEos=true;
                        }else{
                            codec.queueInputBuffer(input,0,n,Math.max(0,ex.getSampleTime()),0);
                            ex.advance();
                        }
                        lastActivity=System.nanoTime();
                    }
                }
                int index=codec.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=codec.getOutputFormat();
                    int newRate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int newChannels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                    if(newChannels<1||newChannels>2)throw new IOException("Apenas áudio mono ou estéreo é suportado.");
                    if(writer!=null&&(rate!=newRate||channels!=newChannels))throw new IOException("O formato do áudio mudou durante a reprodução.");
                    rate=newRate;channels=newChannels;
                    lastActivity=System.nanoTime();
                }else if(index>=0){
                    try{
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            if(rate==0){MediaFormat f=codec.getOutputFormat();rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);}
                            if(channels<1||channels>2) throw new IOException("Apenas mono e estéreo são suportados.");
                            if(writer==null) writer=format.equals("MP3")?new Mp3Writer(dest,rate,channels,quality):new WavWriter(dest,rate,channels);
                            ByteBuffer data=codec.getOutputBuffer(index);
                            if(data==null)throw new IOException("Buffer de saída indisponível.");
                            data.position(info.offset);data.limit(info.offset+info.size);
                            ByteBuffer pcm=data.slice().order(ByteOrder.LITTLE_ENDIAN);
                            int unit=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;
                            if(encoding!=AudioFormat.ENCODING_PCM_FLOAT&&encoding!=AudioFormat.ENCODING_PCM_16BIT)
                                throw new IOException("Formato PCM não suportado: "+encoding);
                            int samples=pcm.remaining()/unit;
                            if(samples%channels!=0)throw new IOException("PCM incompleto.");
                            short[] values=new short[samples];
                            if(unit==4){
                                for(int j=0;j<samples;j++)values[j]=(short)Math.max(-32768,Math.min(32767,Math.round(pcm.getFloat()*32768)));
                            }else pcm.asShortBuffer().get(values);
                            writer.write(values);
                            if(duration>0){
                                int p=(int)Math.min(99,Math.max(0,info.presentationTimeUs*100.0/duration));
                                if(p!=lastProgress){monitor.progress(p);lastProgress=p;}
                            }
                        }
                        outEos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    }finally{codec.releaseOutputBuffer(index,false);}
                    lastActivity=System.nanoTime();
                }
                if(System.nanoTime()-lastActivity>30_000_000_000L)throw new IOException("O decodificador não respondeu por 30 segundos.");
            }
            monitor.checkpoint();
            if(writer==null)throw new IOException("Nenhuma amostra de áudio.");
            writer.finish();
            monitor.progress(100);
        }finally{
            if(writer!=null)writer.close();
            if(codec!=null){try{codec.stop();}catch(Exception ignored){} codec.release();}
            ex.release();
        }
    }
    private interface PcmWriter extends AutoCloseable {
        void write(short[] samples) throws IOException;
        void finish() throws IOException;
        void close() throws IOException;
    }
    private static final class Mp3Writer implements PcmWriter {
        private final NativeLame encoder; private final OutputStream out;private final int channels;
        Mp3Writer(File path,int rate,int channels,int bitrate) throws IOException {
            this.channels=channels;
            encoder=new NativeLame(rate,channels,bitrate);
            try{out=new BufferedOutputStream(new FileOutputStream(path));}
            catch(IOException e){encoder.close();throw e;}
        }
        public void write(short[] samples) throws IOException {out.write(encoder.encode(samples,channels));}
        public void finish() throws IOException {out.write(encoder.finish());out.flush();}
        public void close() throws IOException {try{out.close();}finally{encoder.close();}}
    }
    private static final class WavWriter implements PcmWriter {
        private final RandomAccessFile out;private final int rate,channels;private long size=0;
        WavWriter(File file,int rate,int channels) throws IOException {out=new RandomAccessFile(file,"rw");out.setLength(0);out.write(new byte[44]);this.rate=rate;this.channels=channels;}
        public void write(short[] samples) throws IOException {
            if(size+samples.length*2L>0xffffffffL-36)throw new IOException("WAV excede o limite de 4 GB.");
            ByteBuffer data=ByteBuffer.allocate(samples.length*2).order(ByteOrder.LITTLE_ENDIAN);
            data.asShortBuffer().put(samples);
            out.write(data.array());size+=data.capacity();
        }
        public void finish() throws IOException {
            out.seek(0);
            ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
            b.put(new byte[]{'R','I','F','F'}).putInt((int)(36+size)).put(new byte[]{'W','A','V','E','f','m','t',' '}).putInt(16).putShort((short)1).putShort((short)channels).putInt(rate).putInt(rate*channels*2).putShort((short)(channels*2)).putShort((short)16).put(new byte[]{'d','a','t','a'}).putInt((int)size);
            out.write(b.array());
        }
        public void close() throws IOException {out.close();}
    }
}
