package com.sxf.magicmirror;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class DashboardActivity extends AppCompatActivity implements View.OnClickListener {

    private WebView webView_getimg;
    private Button button_getimg;
    private ImageView imageView_back;
    private WebSettings webSettings;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        webView_getimg = (WebView) findViewById(R.id.webView_getimg);
        button_getimg = (Button) findViewById(R.id.button_getimg);
        imageView_back = (ImageView) findViewById(R.id.imageView_back);

        button_getimg.setOnClickListener(this);
        imageView_back.setOnClickListener(this);

        webSettings = webView_getimg.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setUseWideViewPort(true);
        webSettings.setLoadWithOverviewMode(true);
        webSettings.setSupportZoom(true);
        webSettings.setBuiltInZoomControls(true);
        webSettings.setDisplayZoomControls(false);

        // --- 读取 Web 地址 ---
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        String savedWebUrl = sp.getString("web_ip", "");

        if (savedWebUrl.isEmpty()) {
            Toast.makeText(this, "请先在主页设置相册地址", Toast.LENGTH_SHORT).show();
        } else {
            String finalUrl = savedWebUrl.endsWith("/") ? savedWebUrl + "MagicMirror" : savedWebUrl + "/MagicMirror";
            if (!finalUrl.startsWith("http")) finalUrl = "http://" + finalUrl;
            webView_getimg.loadUrl(finalUrl);
        }

        webView_getimg.setWebViewClient(new WebViewClient(){
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                view.loadUrl(url);
                return true;
            }
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                Toast.makeText(DashboardActivity.this, "网页加载失败，请检查地址", Toast.LENGTH_SHORT).show();
            }
        });

        // 👇 【核心补丁】WebView 长按图片穿透拦截器 👇
        webView_getimg.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                WebView.HitTestResult result = webView_getimg.getHitTestResult();
                if (result != null && (result.getType() == WebView.HitTestResult.IMAGE_TYPE ||
                        result.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {

                    String imageUrl = result.getExtra();
                    if (imageUrl == null) return false;

                    final String fileName = imageUrl.substring(imageUrl.lastIndexOf("/") + 1);

                    new android.app.AlertDialog.Builder(DashboardActivity.this)
                            .setTitle("⚠️ 警告：粉碎照片")
                            .setMessage("你确定要从魔镜中彻底抹除这张照片吗？\n\n文件名: " + fileName)
                            .setPositiveButton("无情删掉！", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface dialog, int which) {

                                    // 🟢 1. 组装发送给树莓派的 MQTT 杀手暗号
                                    String inputText = String.format("{\"source\":\"app\", \"content\":[[{\"title\":\"%s\",\"msg\":\"%s\"}]]}", "delMirrorPhoto", fileName);

                                    // 🟢 2. 直接“白嫖” MainActivity 里早就连好的稳定客户端！（零延迟秒发，彻底解决崩溃问题！）
                                    if (MainActivity.client != null && MainActivity.client.isConnected()) {
                                        try {
                                            MainActivity.pahoMqttClient.publishMessage(MainActivity.client, inputText, 0, "/RaspberryPi/MagicMirror/AdrPub_MirSub/");
                                            Toast.makeText(DashboardActivity.this, "粉碎指令已发送！🔪", Toast.LENGTH_SHORT).show();

                                            // 🟢 3. 延迟 1 秒后自动刷新网页，让图片在 App 屏幕上消失
                                            webView_getimg.postDelayed(new Runnable() {
                                                @Override
                                                public void run() {
                                                    webView_getimg.reload();
                                                }
                                            }, 1000);

                                        } catch (Exception e) {
                                            e.printStackTrace();
                                            Toast.makeText(DashboardActivity.this, "发送异常: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                        }
                                    } else {
                                        Toast.makeText(DashboardActivity.this, "发送失败：魔镜未连接，请先在主页连接！", Toast.LENGTH_SHORT).show();
                                    }
                                }
                            })
                            .setNegativeButton("手滑了", null)
                            .show();
                    return true; // 拦截成功
                }
                return false;
            }
        });
        // 👆 补丁结束 👆
    }

    @Override
    protected void onResume() { super.onResume(); }
    @Override
    protected void onStop() { super.onStop(); }
    @Override
    public void onClick(View v) {
        switch (v.getId()){
            case R.id.button_getimg:
                webView_getimg.reload();
                Toast.makeText(DashboardActivity.this, "正在刷新...", Toast.LENGTH_SHORT).show();
                break;
            case R.id.imageView_back:
                finish();
                break;
            default: break;
        }
    }
}