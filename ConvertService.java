package br.com.playlistdrop;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;

public final class ConvertService extends Service {
    static final String START="br.com.playlistdrop.START", UPDATE="br.com.playlistdrop.UPDATE";
    static final String PAUSE="br.com.playlistdrop.PAUSE", CANCEL="br.com.playlistdrop.CANCEL";
    static final int NOTIFICATION_ID=24;
    static volatile boolean running=false, paused=false, cancelled=false;
    static volatile String title="Pronto", details="";
    static volatile int total=0, completed=0, failed=0, progress=0;
    static final Object gate=new Object();
    private Thread worker;
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("conversion","Conversão de áudio",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        if(PAUSE.equals(intent.getAction())){if(running){synchronized(gate){paused=!paused;gate.notifyAll();}publish();}return START_NOT_STICKY;}
        if(CANCEL.equals(intent.getAction())){requestCancel();publish();return START_NOT_STICKY;}
        if(!START.equals(intent.getAction())||running)return START_NOT_STICKY;
        ArrayList<Uri> uris=intent.getParcelableArrayListExtra("uris");
        ArrayList<String> names=intent.getStringArrayListExtra("names");
        if(uris==null||uris.isEmpty()||names==null||names.size()!=uris.size()){stopSelf();return START_NOT_STICKY;}
        String format=intent.getStringExtra("format");
        if(!"WAV".equals(format))format="MP3";
        final String outputFormat=format;
        int q=intent.getIntExtra("quality",192);
        final int quality=(q==128||q==192||q==320)?q:192;
        running=true; paused=false;cancelled=false;total=uris.size();completed=0;failed=0;progress=0;title="Preparando";details="";
        if(Build.VERSION.SDK_INT>=35)startForeground(NOTIFICATION_ID,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING);
        else startForeground(NOTIFICATION_ID,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        worker=new Thread(()->runBatch(uris,names,outputFormat,quality),"playlistdrop-conversion");
        worker.start();publish();
        return START_NOT_STICKY;
    }
    private void requestCancel(){synchronized(gate){cancelled=true;paused=false;gate.notifyAll();}}
    private void checkpoint() throws InterruptedException {
        synchronized(gate){
            while(paused&&!cancelled)gate.wait();
            if(cancelled)throw new CancellationException("Cancelado");
        }
    }
    private void runBatch(ArrayList<Uri> uris,ArrayList<String> names,String format,int quality){
        StringBuilder errors=new StringBuilder();
        try{
            for(int i=0;i<uris.size();i++){
                checkpoint();
                title=names.get(i);progress=0;publish();
                File tmp=null;
                try{
                    tmp=File.createTempFile("playlistdrop-","."+format.toLowerCase(Locale.ROOT),getCacheDir());
                    AudioConverter.convert(this,uris.get(i),tmp,format,quality,new AudioConverter.Monitor(){
                        public void checkpoint() throws InterruptedException{ConvertService.this.checkpoint();}
                        public void progress(int p){progress=p;publish();}
                    });
                    checkpoint();save(tmp,names.get(i),format);completed++;
                }catch(CancellationException e){throw e;}
                catch(Exception | LinkageError e){
                    failed++;
                    String msg=e.getMessage();
                    if(msg==null||msg.isEmpty())msg=e.getClass().getSimpleName();
                    if(errors.length()<2500)errors.append(names.get(i)).append(": ").append(msg).append("\n");
                }finally{if(tmp!=null)tmp.delete();}
                details=errors.toString();publish();
            }
            title="Concluído: "+completed+" de "+total;progress=100;
        }catch(CancellationException|InterruptedException e){title="Conversão cancelada";}
        finally{
            running=false;paused=false;details=errors.toString();
            getSharedPreferences("history",MODE_PRIVATE).edit().putString("summary",title+" • "+failed+" erro(s)").putString("details",details).apply();
            publish();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }
    private void save(File file,String original,String format)throws Exception{
        String stem=original.replaceFirst("\\.[^.]+$","").replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").trim();
        if(stem.isEmpty())stem="Faixa";
        if(stem.length()>100)stem=stem.substring(0,100);
        String name=stem+"."+format.toLowerCase(Locale.ROOT);
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,format.equals("MP3")?"audio/mpeg":"audio/wav");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Music/PlaylistDrop");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri dest=getContentResolver().insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
        if(dest==null)throw new IOException("Não foi possível criar o arquivo de saída.");
        try{
            try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                if(out==null)throw new IOException("Pasta de saída indisponível.");
                byte[] buffer=new byte[65536];int n;
                while((n=in.read(buffer))!=-1){checkpoint();out.write(buffer,0,n);}
            }
            ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(getContentResolver().update(dest,done,null,null)==0)throw new IOException("Não foi possível concluir o arquivo.");
        }catch(Exception e){getContentResolver().delete(dest,null,null);throw e;}
    }
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent pause=PendingIntent.getService(this,1,new Intent(this,ConvertService.class).setAction(PAUSE),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent cancel=PendingIntent.getService(this,2,new Intent(this,ConvertService.class).setAction(CANCEL),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"conversion").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("PlaylistDrop • "+(paused?"Pausado":title))
            .setContentText(completed+" prontas · "+failed+" falhas · "+total+" arquivos").setProgress(100,progress,false).setOngoing(running).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,paused?"Retomar":"Pausar",pause).build()).addAction(new Notification.Action.Builder(null,"Cancelar",cancel).build()).build();
    }
    private void publish(){
        sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
        if(running){
            try{getSystemService(NotificationManager.class).notify(NOTIFICATION_ID,notification());}catch(Exception ignored){}
        }
    }
    @Override public void onTimeout(int startId,int fgsType){requestCancel();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onDestroy(){requestCancel();super.onDestroy();}
}
