package br.com.playlistdrop;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int PICK=101;
    private static final int BG=Color.rgb(16,20,17), PANEL=Color.rgb(28,34,29), BORDER=Color.rgb(47,57,49),
        LIME=Color.rgb(184,244,81), TEXT=Color.rgb(246,248,241), MUTED=Color.rgb(166,183,171);
    private final ArrayList<Uri> uris=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    private final ArrayList<Boolean> selected=new ArrayList<>();
    private LinearLayout root,queue;
    private TextView count,status,summary,history,errorText,qualityLabel;
    private ProgressBar progress;
    private Button add,start,pause,cancel,clear,all;
    private Spinner format,quality;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){refresh();}
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null){
            ArrayList<Uri> saved=state.getParcelableArrayList("uris");
            ArrayList<String> labels=state.getStringArrayList("names");
            boolean[] checks=state.getBooleanArray("selected");
            if(saved!=null&&labels!=null&&checks!=null&&saved.size()==labels.size()&&saved.size()==checks.length){
                uris.addAll(saved);names.addAll(labels);for(boolean check:checks)selected.add(check);
            }
        }
        build();
        if(state!=null){format.setSelection(state.getInt("format",0));quality.setSelection(state.getInt("quality",1));}
        if(state==null)acceptShare(getIntent());
        renderQueue();refresh();
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter f=new IntentFilter(ConvertService.UPDATE);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
        refresh();
    }
    @Override protected void onStop(){unregisterReceiver(receiver);super.onStop();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);acceptShare(intent);}
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putParcelableArrayList("uris",uris);state.putStringArrayList("names",names);
        boolean[] checks=new boolean[selected.size()];for(int i=0;i<checks.length;i++)checks[i]=selected.get(i);
        state.putBooleanArray("selected",checks);state.putInt("format",format.getSelectedItemPosition());state.putInt("quality",quality.getSelectedItemPosition());
    }
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
    private GradientDrawable background(int color,int radius,boolean stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke)d.setStroke(dp(1),BORDER);return d;
    }
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void space(LinearLayout parent,int height){parent.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(height)));}
    private LinearLayout card(LinearLayout parent){
        LinearLayout l=column();l.setBackground(background(PANEL,18,true));l.setPadding(dp(18),dp(18),dp(18),dp(18));
        parent.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    private Button button(String label,boolean primary){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(primary?BG:TEXT);b.setBackground(background(primary?LIME:Color.rgb(36,44,38),12,!primary));b.setMinHeight(dp(48));b.setPadding(dp(12),0,dp(12),0);return b;
    }
    private Spinner spinner(String[] options){
        Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,options){
            @Override public View getView(int p,View c,android.view.ViewGroup parent){TextView t=(TextView)super.getView(p,c,parent);t.setTextColor(TEXT);t.setTextSize(15);t.setPadding(dp(10),0,dp(8),0);return t;}
            @Override public View getDropDownView(int p,View c,android.view.ViewGroup parent){TextView t=(TextView)super.getDropDownView(p,c,parent);t.setTextColor(TEXT);t.setBackgroundColor(PANEL);return t;}
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);return s;
    }
    private void build(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=column();root.setPadding(dp(22),dp(18),dp(22),dp(30));scroll.addView(root);
        if(Build.VERSION.SDK_INT>=30){
            scroll.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
            });
        }
        setContentView(scroll);
        LinearLayout brand=row();ImageView icon=new ImageView(this);icon.setImageResource(br.com.playlistdrop.R.drawable.ic_drop);brand.addView(icon,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView logo=text("PlaylistDrop",24,TEXT,true);logo.setPadding(dp(10),0,0,0);brand.addView(logo,new LinearLayout.LayoutParams(0,-2,1));brand.addView(text("OFFLINE",11,LIME,true));root.addView(brand);
        space(root,30);root.addView(text("Tuas faixas,\nno teu celular.",32,TEXT,true));space(root,8);
        root.addView(text("Converta áudio ou vídeo em lote. Sem conta, sem servidor.",15,MUTED,false));
        space(root,24);
        LinearLayout source=card(root);
        source.addView(text("Arquivos de origem",18,TEXT,true));space(source,8);
        source.addView(text("Escolha arquivos de mídia locais ou compartilhe-os pelo gerenciador de arquivos.",14,MUTED,false));
        space(source,14);add=button("+  Selecionar arquivos",true);source.addView(add);add.setOnClickListener(v->pick());
        space(root,14);
        LinearLayout selection=card(root);LinearLayout top=row();
        count=text("Fila · 0 arquivos",18,TEXT,true);top.addView(count,new LinearLayout.LayoutParams(0,-2,1));selection.addView(top);
        space(selection,10);
        LinearLayout actions=row();all=button("Selecionar todos",false);clear=button("Limpar",false);
        actions.addView(all,new LinearLayout.LayoutParams(0,dp(42),1));LinearLayout.LayoutParams clearLp=new LinearLayout.LayoutParams(0,dp(42),1);clearLp.leftMargin=dp(8);actions.addView(clear,clearLp);selection.addView(actions);
        all.setOnClickListener(v->{boolean anyUnchecked=selected.contains(false);for(int i=0;i<selected.size();i++)selected.set(i,anyUnchecked);renderQueue();});
        clear.setOnClickListener(v->{uris.clear();names.clear();selected.clear();renderQueue();});
        space(selection,12);queue=column();selection.addView(queue);
        space(root,14);
        LinearLayout opts=card(root);opts.addView(text("Saída",18,TEXT,true));space(opts,10);
        LinearLayout choices=row();LinearLayout formatBox=column(), qualityBox=column();
        formatBox.addView(text("Formato",12,MUTED,true));format=spinner(new String[]{"MP3","WAV"});formatBox.addView(format,new LinearLayout.LayoutParams(-1,dp(44)));
        qualityLabel=text("Qualidade MP3",12,MUTED,true);qualityBox.addView(qualityLabel);
        quality=spinner(new String[]{"128 kbps","192 kbps","320 kbps"});quality.setSelection(1);qualityBox.addView(quality,new LinearLayout.LayoutParams(-1,dp(44)));
        choices.addView(formatBox,new LinearLayout.LayoutParams(0,-2,1));choices.addView(qualityBox,new LinearLayout.LayoutParams(0,-2,1));opts.addView(choices);
        format.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){quality.setEnabled(pos==0&&!ConvertService.running);qualityLabel.setText(pos==0?"Qualidade MP3":"PCM 16 bits");}public void onNothingSelected(AdapterView<?> p){}});
        space(opts,10);opts.addView(text("Destino: Music/PlaylistDrop",13,MUTED,false));
        space(opts,15);start=button("Converter selecionados",true);opts.addView(start);start.setOnClickListener(v->begin());
        space(root,14);
        LinearLayout stat=card(root);stat.addView(text("Processamento",18,TEXT,true));space(stat,10);
        status=text("Aguardando arquivos",16,TEXT,true);stat.addView(status);space(stat,7);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(LIME));stat.addView(progress,new LinearLayout.LayoutParams(-1,dp(10)));
        space(stat,8);summary=text("0 prontas · 0 falhas",13,MUTED,false);stat.addView(summary);space(stat,10);
        LinearLayout control=row();pause=button("Pausar",false);cancel=button("Cancelar",false);control.addView(pause,new LinearLayout.LayoutParams(0,dp(44),1));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(44),1);cp.leftMargin=dp(8);control.addView(cancel,cp);stat.addView(control);
        pause.setOnClickListener(v->command(ConvertService.PAUSE));cancel.setOnClickListener(v->command(ConvertService.CANCEL));
        errorText=text("",13,Color.rgb(255,170,145),false);stat.addView(errorText);
        space(root,14);LinearLayout past=card(root);past.addView(text("Última sessão",16,TEXT,true));space(past,8);
        history=text("Nenhuma conversão registrada.",13,MUTED,false);past.addView(history);
        space(root,18);TextView notice=text("Somente arquivos próprios ou autorizados. O aplicativo não baixa músicas do YouTube e não requer internet.",12,MUTED,false);root.addView(notice);
    }
    private void pick(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK||result!=RESULT_OK||data==null)return;
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)addUri(clip.getItemAt(i).getUri(),true);
        else addUri(data.getData(),true);
        renderQueue();
    }
    private void acceptShare(Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        if(Intent.ACTION_SEND.equals(action)){addUri(intent.getParcelableExtra(Intent.EXTRA_STREAM),false);}
        else if(Intent.ACTION_SEND_MULTIPLE.equals(action)){ArrayList<Uri> list=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(list!=null)for(Uri u:list)addUri(u,false);}
        if(queue!=null)renderQueue();
    }
    private void addUri(Uri u,boolean persist){
        if(u==null||!"content".equalsIgnoreCase(u.getScheme())||uris.contains(u)||uris.size()>=100)return;
        String type=getContentResolver().getType(u);
        if(type!=null&&!type.startsWith("audio/")&&!type.startsWith("video/")&&!type.equals("application/octet-stream"))return;
        if(persist)try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
        String name="Arquivo "+(uris.size()+1);
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
        }catch(Exception ignored){}
        uris.add(u);names.add(name);selected.add(true);
    }
    private void renderQueue(){
        queue.removeAllViews();count.setText("Fila · "+uris.size()+" arquivos");
        if(uris.isEmpty()){queue.addView(text("Nenhum arquivo selecionado.",14,MUTED,false));}
        else for(int i=0;i<uris.size();i++){
            final int idx=i;CheckBox cb=new CheckBox(this);cb.setText(names.get(i));cb.setTextSize(14);cb.setTextColor(TEXT);
            cb.setButtonTintList(android.content.res.ColorStateList.valueOf(LIME));cb.setChecked(selected.get(i));cb.setMinHeight(dp(44));cb.setEnabled(!ConvertService.running);
            cb.setOnCheckedChangeListener((b,on)->{selected.set(idx,on);updateStart();});queue.addView(cb);
        }
        updateStart();
    }
    private void updateStart(){boolean active=ConvertService.running;start.setEnabled(!active&&selected.contains(true));all.setEnabled(!active&&!uris.isEmpty());clear.setEnabled(!active&&!uris.isEmpty());start.setAlpha(start.isEnabled()?1f:0.45f);}
    private void begin(){
        if(ConvertService.running)return;
        ArrayList<Uri> sources=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<uris.size();i++)if(selected.get(i)){sources.add(uris.get(i));labels.add(names.get(i));}
        if(sources.isEmpty())return;
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},40);
        Intent work=new Intent(this,ConvertService.class).setAction(ConvertService.START);
        work.putParcelableArrayListExtra("uris",sources);work.putStringArrayListExtra("names",labels);work.putExtra("format",format.getSelectedItemPosition()==0?"MP3":"WAV");
        work.putExtra("quality",new int[]{128,192,320}[quality.getSelectedItemPosition()]);
        ClipData data=ClipData.newUri(getContentResolver(),"Mídia",sources.get(0));for(int i=1;i<sources.size();i++)data.addItem(new ClipData.Item(sources.get(i)));
        work.setClipData(data);work.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startForegroundService(work);start.setEnabled(false);}catch(Exception e){Toast.makeText(this,"Não foi possível iniciar a conversão: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void command(String action){if(ConvertService.running)startService(new Intent(this,ConvertService.class).setAction(action));}
    private boolean previousRunning=false;
    private void refresh(){
        if(start==null)return;
        boolean active=ConvertService.running;
        if(previousRunning!=active){previousRunning=active;renderQueue();}
        add.setEnabled(!active);format.setEnabled(!active);quality.setEnabled(!active&&format.getSelectedItemPosition()==0);
        pause.setEnabled(active);cancel.setEnabled(active);pause.setText(ConvertService.paused?"Retomar":"Pausar");
        status.setText((ConvertService.paused?"Pausado · ":"")+ConvertService.title);
        summary.setText(ConvertService.completed+" prontas · "+ConvertService.failed+" falhas · "+ConvertService.total+" arquivos");
        progress.setProgress(ConvertService.progress);
        errorText.setText(ConvertService.details);errorText.setVisibility(ConvertService.details.isEmpty()?View.GONE:View.VISIBLE);
        history.setText(getSharedPreferences("history",MODE_PRIVATE).getString("summary","Nenhuma conversão registrada."));
        updateStart();
    }
}
