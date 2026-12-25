package br.com.playlistdrop;
final class NativeLame implements AutoCloseable {
    static { System.loadLibrary("playlistdrop"); }
    private long handle;
    NativeLame(int rate,int channels,int kbps) {
        handle = open(rate,channels,kbps);
        if(handle==0) throw new IllegalStateException("Não foi possível iniciar o codificador MP3");
    }
    byte[] encode(short[] pcm,int channels) { return push(handle,pcm,pcm.length/channels,channels); }
    byte[] finish() { return flush(handle); }
    public void close(){ if(handle!=0){ release(handle);handle=0; } }
    private static native long open(int rate,int channels,int kbps);
    private static native byte[] push(long handle,short[] pcm,int frames,int channels);
    private static native byte[] flush(long handle);
    private static native void release(long handle);
}
