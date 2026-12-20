
package com.nox.videoeditor;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import android.view.View;
import java.io.*;
import java.util.*;
import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;

public class MainActivity extends Activity {

    ArrayList<Uri> videos = new ArrayList<>();
    Uri music;

    EditText start, end;
    CheckBox ratio;
    TextView status;
    File temp;

    static final int VIDEO = 1;
    static final int AUDIO = 2;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        temp = new File(getCacheDir(), "nox");
        if (!temp.exists()) temp.mkdirs();

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(1);
        layout.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("NoX Video Editor");
        title.setTextSize(25);
        layout.addView(title);

        Button choose = new Button(this);
        choose.setText("ဗီဒီယိုရွေးရန်");
        choose.setOnClickListener(v ->
            pick(VIDEO, "video/*", true)
        );
        layout.addView(choose);

        start = new EditText(this);
        start.setHint("စတင်ချိန် (စက္ကန့်)");
        start.setInputType(8194);
        layout.addView(start);

        end = new EditText(this);
        end.setHint("ဆုံးချိန် (စက္ကန့်)");
        end.setInputType(8194);
        layout.addView(end);

        ratio = new CheckBox(this);
        ratio.setText("YouTube 16:9");
        ratio.setChecked(true);
        layout.addView(ratio);

        Button trim = new Button(this);
        trim.setText("ဗီဒီယိုဖြတ်ရန်");
        trim.setOnClickListener(v -> trim());
        layout.addView(trim);

        Button merge = new Button(this);
        merge.setText("ဗီဒီယိုပေါင်းရန်");
        merge.setOnClickListener(v -> merge());
        layout.addView(merge);

        Button audio = new Button(this);
        audio.setText("MP3 ထည့်ရန်");
        audio.setOnClickListener(v ->
            pick(AUDIO, "audio/*", false)
        );
        layout.addView(audio);

        status = new TextView(this);
        status.setText("ဗီဒီယိုရွေးပြီး စတင်ပါ");
        layout.addView(status);

        setContentView(layout);
    }

    void pick(int code, String type, boolean multi) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType(type);
        i.addCategory(Intent.CATEGORY_OPENABLE);

        if (multi) {
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }

        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i, code);
    }

    @Override
    protected void onActivityResult(int r, int c, Intent d) {
        super.onActivityResult(r, c, d);

        if (c != RESULT_OK || d == null) return;

        if (r == VIDEO) {
            videos.clear();

            if (d.getClipData() != null) {
                for (int n = 0; n < d.getClipData().getItemCount(); n++) {
                    videos.add(d.getClipData().getItemAt(n).getUri());
                }
            } else if (d.getData() != null) {
                videos.add(d.getData());
            }

            status.setText(videos.size() + " ခု ရွေးထားသည်");

        } else if (r == AUDIO) {
            music = d.getData();
            if (music != null) addAudio();
        }
    }

    File copy(Uri u, String name) throws Exception {
        File f = new File(temp, name);

        try (
            InputStream in = getContentResolver().openInputStream(u);
            FileOutputStream out = new FileOutputStream(f)
        ) {
            if (in == null) throw new Exception("ဖိုင်ဖတ်မရပါ");

            byte[] b = new byte[65536];
            int n;

            while ((n = in.read(b)) != -1) {
                out.write(b, 0, n);
            }
        }

        return f;
    }

    String q(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    String filter() {
        if (ratio.isChecked()) {
            return "-vf \"scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2\" ";
        }
        return "";
    }

    File output(String name) {
        File dir = getExternalFilesDir(null);

        if (dir == null) {
            dir = getFilesDir();
        }

        return new File(dir,
            name + System.currentTimeMillis() + ".mp4");
    }

    void run(String cmd, File out) {
        status.setText("လုပ်ဆောင်နေသည်...");

        FFmpegKit.executeAsync(cmd, s -> runOnUiThread(() -> {

            if (ReturnCode.isSuccess(s.getReturnCode())
                    && out.exists() && out.length() > 0) {

                status.setText(
                    "ပြီးပါပြီ!\n" + out.getAbsolutePath()
                );

            } else {
                status.setText(
                    "မအောင်မြင်ပါ။\n" +
                    "Error: " + s.getReturnCode() +
                    "\n" + s.getFailStackTrace()
                );
            }
        }));
    }

    void trim() {
        try {
            if (videos.isEmpty())
                throw new Exception("ဗီဒီယိုရွေးပါ");

            double a = Double.parseDouble(
                start.getText().toString()
            );

            double b = Double.parseDouble(
                end.getText().toString()
            );

            if (a < 0 || b <= a)
                throw new Exception("အချိန်မှန်ကန်စွာထည့်ပါ");

            File in = copy(videos.get(0), "trim.mp4");
            File out = output("NoX_trim_");

            run(
                "-y -ss " + a +
                " -i " + q(in.getAbsolutePath()) +
                " -t " + (b - a) +
                " " + filter() +
                "-c:v libx264 -preset ultrafast -c:a aac " +
                q(out.getAbsolutePath()),
                out
            );

        } catch (Exception e) {
            status.setText(e.getMessage());
        }
    }

    void merge() {
        try {
            if (videos.size() < 2)
                throw new Exception("ဗီဒီယို ၂ ခု အနည်းဆုံးရွေးပါ");

            File list = new File(temp, "list.txt");

            StringBuilder text = new StringBuilder();

            for (int n = 0; n < videos.size(); n++) {
                File f = copy(videos.get(n), "part" + n + ".mp4");

                text.append("file '")
                    .append(f.getAbsolutePath())
                    .append("'\n");
            }

            try (FileWriter w = new FileWriter(list)) {
                w.write(text.toString());
            }

            File out = output("NoX_merge_");

            run(
                "-y -f concat -safe 0 -i " +
                q(list.getAbsolutePath()) +
                " " + filter() +
                "-c:v libx264 -preset ultrafast -c:a aac " +
                q(out.getAbsolutePath()),
                out
            );

        } catch (Exception e) {
            status.setText(e.getMessage());
        }
    }

    void addAudio() {
        try {
            if (videos.isEmpty())
                throw new Exception("အရင်ဗီဒီယိုရွေးပါ");

            File v = copy(videos.get(0), "video.mp4");
            File a = copy(music, "music.mp3");
            File out = output("NoX_music_");

            run(
                "-y -i " + q(v.getAbsolutePath()) +
                " -i " + q(a.getAbsolutePath()) +
                " " + filter() +
                "-map 0:v:0 -map 1:a:0 " +
                "-c:v libx264 -preset ultrafast " +
                "-c:a aac -shortest " +
                q(out.getAbsolutePath()),
                out
            );

        } catch (Exception e) {
            status.setText(e.getMessage());
        }
    }
}
