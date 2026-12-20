package com.nox.videoeditor;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;
import com.arthenica.ffmpegkit.FFmpegKit;

public class MainActivity extends Activity {
    static final int PICK_VIDEO=1, PICK_AUDIO=2;
    ArrayList<Uri> videos = new ArrayList<>();
    Uri music;
    EditText from, to;
    CheckBox ratio;
    TextView status;
    File temp;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        temp = new File(getCacheDir(), "nox"); temp.mkdirs();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(1); l.setPadding(20,20,20,20);
        ScrollView s = new ScrollView(this); s.addView(l);
        TextView title = new TextView(this); title.setText("NoX Video Editor"); title.setTextSize(25); l.addView(title);
        addButton(l,"ဗီဒီယိုရွေးရန်",v->pick(PICK_VIDEO,"video/*",true));
        from = new EditText(this); from.setHint("ဖြတ်မည့် စတင်ချိန် (စက္ကန့်)"); l.addView(from);
        to = new EditText(this); to.setHint("ဖြတ်မည့် ဆုံးချိန် (စက္ကန့်)"); l.addView(to);
        ratio = new CheckBox(this); ratio.setText("YouTube 16:9"); ratio.setChecked(true); l.addView(ratio);
        addButton(l,"ဗီဒီယိုဖြတ်ရန်",v->trim());
        addButton(l,"ဗီဒီယိုများ ပေါင်းရန်",v->merge());
        addButton(l,"MP3 ရွေးပြီး ထည့်ရန်",v->pick(PICK_AUDIO,"audio/*",false));
        status = new TextView(this); status.setText("ဗီဒီယိုရွေးပြီး စတင်ပါ။"); l.addView(status);
        setContentView(s);
    }

    interface Click { void run(android.view.View v); }
    void addButton(LinearLayout l,String t,Click c) {
        Button b=new Button(this); b.setText(t); b.setOnClickListener(c::run); l.addView(b);
    }
    void pick(int code,String type,boolean multi) {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType(type);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if(multi) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(i,code);
    }
    protected void onActivityResult(int r,int c,Intent d) {
        super.onActivityResult(r,c,d);
        if(c!=RESULT_OK||d==null)return;
        if(r==PICK_VIDEO) {
            videos.clear();
            if(d.getClipData()!=null) for(int n=0;n<d.getClipData().getItemCount();n++) videos.add(d.getClipData().getItemAt(n).getUri());
            else if(d.getData()!=null) videos.add(d.getData());
            status.setText(videos.size()+" ခု ရွေးထားသည်");
        } else if(r==PICK_AUDIO) { music=d.getData(); addMusic(); }
    }
    File copy(Uri u,String name)throws Exception {
        File f=new File(temp,name);
        try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(f)){
            byte[] b=new byte[65536]; int n; while((n=in.read(b))>0)out.write(b,0,n);
        } return f;
    }
    String q(String x){return "'"+x.replace("'","'\\''")+"'";}
    String vf(){return ratio.isChecked()?"-vf scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2 ":"";}
    File output(String prefix){return new File(getExternalFilesDir(null),prefix+System.currentTimeMillis()+".mp4");}
    void run(String cmd,File out) {
        status.setText("လုပ်ဆောင်နေသည်...");
        FFmpegKit.executeAsync(cmd, session -> runOnUiThread(()->{
            if(session.getReturnCode()!=null && session.getReturnCode().isSuccess())
                status.setText("ပြီးပါပြီ။ ဖိုင်တည်နေရာ: "+out.getAbsolutePath());
            else status.setText("မအောင်မြင်ပါ။ ပြန်စမ်းကြည့်ပါ။");
        }));
    }
    void trim() {
        try {
            if(videos.isEmpty())throw new Exception("ဗီဒီယိုရွေးပါ");
            double a=Double.parseDouble(from.getText().toString()), b=Double.parseDouble(to.getText().toString());
            if(a<0||b<=a)throw new Exception("အချိန်မှန်ကန်စွာထည့်ပါ");
            File in=copy(videos.get(0),"trim.mp4"), out=output("NoX_trim_");
            run("-y -ss "+a+" -i "+q(in.getAbsolutePath())+" -t "+(b-a)+" "+vf()+"-c:v libx264 -preset ultrafast -c:a aac "+q(out.getAbsolutePath()),out);
        }catch(Exception e){status.setText(e.getMessage());}
    }
    void merge() {
        try {
            if(videos.size()<2)throw new Exception("ပေါင်းရန် ဗီဒီယို ၂ ခု အနည်းဆုံးရွေးပါ");
            File list=new File(temp,"list.txt"); StringBuilder x=new StringBuilder();
            for(int n=0;n<videos.size();n++){File f=copy(videos.get(n),"part"+n+".mp4");x.append("file '").append(f.getAbsolutePath()).append("'\n");}
            try(FileWriter w=new FileWriter(list)){w.write(x.toString());}
            File out=output("NoX_merge_");
            run("-y -f concat -safe 0 -i "+q(list.getAbsolutePath())+" "+vf()+"-c:v libx264 -preset ultrafast -c:a aac "+q(out.getAbsolutePath()),out);
        }catch(Exception e){status.setText(e.getMessage());}
    }
    void addMusic() {
        try {
            if(videos.isEmpty())throw new Exception("အရင် ဗီဒီယိုရွေးပါ");
            File v=copy(videos.get(0),"music_video.mp4"), a=copy(music,"music.mp3"), out=output("NoX_music_");
            run("-y -i "+q(v.getAbsolutePath())+" -i "+q(a.getAbsolutePath())+" "+vf()+"-map 0:v:0 -map 1:a:0 -c:v libx264 -preset ultrafast -c:a aac -shortest "+q(out.getAbsolutePath()),out);
        }catch(Exception e){status.setText(e.getMessage());}
    }
}
