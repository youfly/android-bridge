package com.youfly.androidbridge;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** Settings UI: ai-agent server address (base URL, no path). */
public class SettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setGravity(Gravity.TOP);

        TextView label = new TextView(this);
        label.setText("ai-agent 服务器地址");
        label.setTextSize(18);
        root.addView(label);

        EditText input = new EditText(this);
        String url = Config.url(this);
        int i = url.lastIndexOf('/');
        input.setText(i > 0 ? url.substring(0, i) : url);
        input.setHint("http://192.168.2.2:8788");
        input.setSingleLine(true);
        root.addView(input);

        Button save = new Button(this);
        save.setText("保存并重连");
        save.setOnClickListener(v -> {
            String base = input.getText().toString().trim();
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            if (!Config.validUrl(base)) {
                Toast.makeText(this, "地址格式不对（不能带 @ 或汉字）",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            Config.setUrl(this, base + "/notify");
            stopService(new Intent(this, CommandService.class));
            startForegroundService(new Intent(this, CommandService.class));
            Toast.makeText(this, "已保存，正在重连", Toast.LENGTH_SHORT).show();
        });
        root.addView(save);

        Button test = new Button(this);
        test.setText("测试连接");
        test.setOnClickListener(v -> {
            try {
                JSONObject body = new JSONObject();
                body.put("type", "bridge_hello");
                body.put("what", "settings-test");
                Poster.post(this, body);
                Toast.makeText(this, "已发送测试，ai-agent 日志应有 hello",
                        Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "发送失败", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(test);

        TextView shizuku = new TextView(this);
        shizuku.setText(ShizukuHelper.ready()
                ? "Shizuku：已授权" : "Shizuku：未授权或未运行");
        shizuku.setPadding(0, pad, 0, 0);
        root.addView(shizuku);

        Button auth = new Button(this);
        auth.setText("授权 Shizuku");
        auth.setOnClickListener(v -> ShizukuHelper.requestPermission(1));
        root.addView(auth);
        setContentView(root);
    }
}
