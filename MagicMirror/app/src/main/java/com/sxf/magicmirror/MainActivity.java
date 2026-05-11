package com.sxf.magicmirror;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

// 🟢 确保用的是 AndroidX 的包！
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import org.eclipse.paho.android.service.MqttAndroidClient;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;

import java.io.UnsupportedEncodingException;

public class MainActivity extends AppCompatActivity implements View.OnClickListener {

    // 绑定新 UI 的所有控件
    private EditText etTodoInput;
    private Button btnAddTodo, btnClearTodo;
    private Button btnTakePhoto, btnScreenToggle;
    private Button btnLightRed, btnLightGreen, btnLightBlue, btnLightWarm, btnLightOff;

    // 🟢 新增的相册和配置按钮
    private Button btnViewPhotos, btnConfigIp;

    // 👇 【核心修改】将这两个变量改为 public static，让 DashboardActivity 能“白嫖”它！ 👇
    public static MqttAndroidClient client;
    public static PahoMqttClient pahoMqttClient;
    // 👆 修改结束 👆

    private final String TAG = "MainActivity";

    private String MQTT_BROKER_URL = "";
    private final String CLIENT_ID = "Magic_App";
    private final String MQTT_CLIENT_UN = "";
    private final String MQTT_CLIENT_PW = "";
    private final String TOPIC_SUB = "/RaspberryPi/MagicMirror/AdrSub_MirPub/";
    private final String TOPIC_PUB = "/RaspberryPi/MagicMirror/AdrPub_MirSub/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 初始化控件
        etTodoInput = findViewById(R.id.et_todo_input);
        btnAddTodo = findViewById(R.id.btn_add_todo);
        btnClearTodo = findViewById(R.id.btn_clear_todo);
        btnTakePhoto = findViewById(R.id.btn_take_photo);
        btnScreenToggle = findViewById(R.id.btn_screen_toggle);
        btnLightRed = findViewById(R.id.btn_light_red);
        btnLightGreen = findViewById(R.id.btn_light_green);
        btnLightBlue = findViewById(R.id.btn_light_blue);
        btnLightWarm = findViewById(R.id.btn_light_warm);
        btnLightOff = findViewById(R.id.btn_light_off);

        // 🟢 找回新加的两个按钮
        btnViewPhotos = findViewById(R.id.btn_view_photos);
        btnConfigIp = findViewById(R.id.btn_config_ip);

        // 绑定点击事件
        btnAddTodo.setOnClickListener(this);
        btnClearTodo.setOnClickListener(this);
        btnTakePhoto.setOnClickListener(this);
        btnScreenToggle.setOnClickListener(this);
        btnLightRed.setOnClickListener(this);
        btnLightGreen.setOnClickListener(this);
        btnLightBlue.setOnClickListener(this);
        btnLightWarm.setOnClickListener(this);
        btnLightOff.setOnClickListener(this);

        // 🟢 绑定新按钮的点击事件
        btnViewPhotos.setOnClickListener(this);
        btnConfigIp.setOnClickListener(this);

        pahoMqttClient = new PahoMqttClient();

        // 启动时检查有没有存过网址
        String savedMqtt = getSavedMqttIp();
        if (savedMqtt.isEmpty()) {
            showIpDialog();
        } else {
            startMqttConnect(savedMqtt);
        }
    }

    // 🟢 弹出网址配置窗口
    private void showIpDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 10);

        final EditText inputMqtt = new EditText(this);
        inputMqtt.setHint("1. MQTT地址 (例: 127.0.0.1)");
        inputMqtt.setText(getSavedMqttIp());
        layout.addView(inputMqtt);

        final EditText inputWeb = new EditText(this);
        inputWeb.setHint("2. 相册地址 (保留)");
        inputWeb.setText(getSavedWebIp());
        layout.addView(inputWeb);

        new AlertDialog.Builder(this)
                .setTitle("设置魔镜连接地址")
                .setView(layout)
                .setCancelable(false)
                .setPositiveButton("保存并连接", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String mqtt = inputMqtt.getText().toString().trim();
                        String web = inputWeb.getText().toString().trim();

                        if (!mqtt.isEmpty() && !web.isEmpty()) {
                            saveIps(mqtt, web);
                            startMqttConnect(mqtt);
                        } else {
                            Toast.makeText(MainActivity.this, "两个地址都不能为空", Toast.LENGTH_SHORT).show();
                            showIpDialog();
                        }
                    }
                })
                .show();
    }

    private void saveIps(String mqtt, String web) {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = sp.edit();
        editor.putString("mqtt_ip", mqtt);
        editor.putString("web_ip", web);
        editor.apply();
    }

    private String getSavedMqttIp() {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        return sp.getString("mqtt_ip", "");
    }

    private String getSavedWebIp() {
        SharedPreferences sp = getSharedPreferences("MagicMirrorConfig", Context.MODE_PRIVATE);
        return sp.getString("web_ip", "");
    }

    private void startMqttConnect(String ip) {
        String cleanAddr = ip.replace("tcp://", "").replace("http://", "").trim();
        if (cleanAddr.contains(":")) {
            MQTT_BROKER_URL = "tcp://" + cleanAddr;
        } else {
            MQTT_BROKER_URL = "tcp://" + cleanAddr + ":1883";
        }
        Toast.makeText(this, "正在连接魔镜核心...", Toast.LENGTH_SHORT).show();

        try {
            if (client != null) {
                try { client.disconnect(); } catch (Exception e) {}
                client = null;
            }
            client = pahoMqttClient.getMqttClient(getApplicationContext(), MQTT_BROKER_URL, CLIENT_ID, MQTT_CLIENT_UN, MQTT_CLIENT_PW);
            mqttCallback();
            Intent intent = new Intent(MainActivity.this, MqttMessageService.class);
            intent.putExtra("MQTT_URL", MQTT_BROKER_URL);
            startService(intent);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "连接失败", Toast.LENGTH_SHORT).show();
        }
    }

    protected void mqttCallback() {
        client.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean b, String s) {
                Log.i(TAG, "connectComplete");
                Toast.makeText(MainActivity.this, "魔镜连接成功！", Toast.LENGTH_SHORT).show();
                try {
                    pahoMqttClient.subscribe(client, TOPIC_SUB, 0);
                } catch (MqttException e) {
                    e.printStackTrace();
                }
            }
            @Override
            public void connectionLost(Throwable throwable) {
                Log.i(TAG, "connectionLost");
                Toast.makeText(MainActivity.this, "与魔镜断开连接", Toast.LENGTH_SHORT).show();
            }
            @Override
            public void messageArrived(String topic, MqttMessage message) throws Exception {
                Log.i(TAG, "收到魔镜回复: " + message.toString());
            }
            @Override
            public void deliveryComplete(IMqttDeliveryToken iMqttDeliveryToken) {}
        });
    }

    private void MqttMsgPubProcess(String title, String message){
        String inputText = String.format("{\"source\":\"app\", \"content\":[[{\"title\":\"%s\",\"msg\":\"%s\"}]]}", title, message);
        if(client != null && client.isConnected()){
            try {
                pahoMqttClient.publishMessage(client, inputText, 0, TOPIC_PUB);
            } catch (MqttException | UnsupportedEncodingException e) {
                e.printStackTrace();
            }
        } else {
            Toast.makeText(MainActivity.this, "未连接魔镜", Toast.LENGTH_SHORT).show();
        }
    }

    // 处理所有按钮的点击事件
    @Override
    public void onClick(View v) {
        int id = v.getId();

        // 🟢 系统与相册
        if (id == R.id.btn_view_photos) {
            Intent intent = new Intent(MainActivity.this, DashboardActivity.class);
            startActivity(intent);
        }
        else if (id == R.id.btn_config_ip) {
            showIpDialog();
        }

        // 留言板逻辑
        else if (id == R.id.btn_add_todo) {
            String inputText = etTodoInput.getText().toString().trim();
            if (!inputText.isEmpty()) {
                MqttMsgPubProcess("addMirrorToDoItem", inputText);
                etTodoInput.setText(null);
                Toast.makeText(this, "已发送至魔镜留言板", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "不能发送空内容哦", Toast.LENGTH_SHORT).show();
            }
        }
        else if (id == R.id.btn_clear_todo) {
            MqttMsgPubProcess("addMirrorToDoItem", "清空");
            Toast.makeText(this, "已下达清空指令", Toast.LENGTH_SHORT).show();
        }

        // 硬件控制流
        else if (id == R.id.btn_take_photo) {
            MqttMsgPubProcess("appCommand", "拍照");
            Toast.makeText(this, "抓拍指令已发送至云端", Toast.LENGTH_SHORT).show();
        }
        else if (id == R.id.btn_screen_toggle) {
            MqttMsgPubProcess("appCommand", "息屏");
            Toast.makeText(this, "屏幕控制指令已发送", Toast.LENGTH_SHORT).show();
        }

        // 灯带控制
        else if (id == R.id.btn_light_red) {
            MqttMsgPubProcess("appCommand", "红灯");
        }
        else if (id == R.id.btn_light_green) {
            MqttMsgPubProcess("appCommand", "绿灯");
        }
        else if (id == R.id.btn_light_blue) {
            MqttMsgPubProcess("appCommand", "蓝灯");
        }
        else if (id == R.id.btn_light_warm) {
            MqttMsgPubProcess("appCommand", "暖光");
        }
        else if (id == R.id.btn_light_off) {
            MqttMsgPubProcess("appCommand", "关灯");
        }
    }
}