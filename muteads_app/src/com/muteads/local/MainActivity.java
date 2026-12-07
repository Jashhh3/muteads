package com.muteads.local;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 42;

    private TextView statusText;
    private TextView statsText;
    private TextView logText;
    private EditText targetInput;
    private EditText rulesInput;
    private Button toggleBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            updateUi();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String target = intent.getStringExtra("target");
        if (target != null && !target.trim().isEmpty()) {
            BlockRules.setTargetPackage(this, target.trim());
            targetInput.setText(target.trim());
        }
        String blocklist = intent.getStringExtra("blocklist");
        if (blocklist != null && !blocklist.trim().isEmpty()) {
            BlockRules.setPatternsText(this, blocklist);
            rulesInput.setText(BlockRules.getPatternsText(this));
        }
        if (intent.getBooleanExtra("autostart", false)) {
            startMuteAds();
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0E1412"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, dp(42), pad, pad);

        TextView title = new TextView(this);
        title.setText("MuteAds");
        title.setTextSize(24);
        title.setTextColor(Color.parseColor("#E6F4EE"));
        root.addView(title);

        statusText = new TextView(this);
        statusText.setTextSize(15);
        statusText.setPadding(0, dp(6), 0, dp(6));
        root.addView(statusText);

        statsText = new TextView(this);
        statsText.setTextSize(14);
        statsText.setTextColor(Color.parseColor("#A3B8B0"));
        statsText.setPadding(0, 0, 0, dp(14));
        root.addView(statsText);

        toggleBtn = new Button(this);
        toggleBtn.setOnClickListener(v -> {
            if (MuteAdsVpnService.isRunning.get()) {
                stopMuteAds();
            } else {
                startMuteAds();
            }
        });
        root.addView(toggleBtn);

        TextView targetLabel = new TextView(this);
        targetLabel.setText("Target App Packages (comma-separated, or * for all)");
        targetLabel.setTextColor(Color.parseColor("#C2D4CD"));
        targetLabel.setPadding(0, dp(18), 0, dp(4));
        root.addView(targetLabel);

        targetInput = new EditText(this);
        targetInput.setText(BlockRules.getTargetPackage(this));
        targetInput.setTextColor(Color.WHITE);
        targetInput.setBackgroundColor(Color.parseColor("#18221F"));
        targetInput.setPadding(dp(10), dp(10), dp(10), dp(10));
        targetInput.setSingleLine(true);
        root.addView(targetInput);

        TextView rulesLabel = new TextView(this);
        rulesLabel.setText("Blocked Ad Domains (one per line)");
        rulesLabel.setTextColor(Color.parseColor("#C2D4CD"));
        rulesLabel.setPadding(0, dp(14), 0, dp(4));
        root.addView(rulesLabel);

        rulesInput = new EditText(this);
        rulesInput.setText(BlockRules.getPatternsText(this));
        rulesInput.setTextColor(Color.WHITE);
        rulesInput.setBackgroundColor(Color.parseColor("#18221F"));
        rulesInput.setPadding(dp(10), dp(10), dp(10), dp(10));
        rulesInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        rulesInput.setMinLines(5);
        rulesInput.setMaxLines(8);
        root.addView(rulesInput);

        Button saveBtn = new Button(this);
        saveBtn.setText("Save Rules");
        saveBtn.setOnClickListener(v -> {
            BlockRules.setTargetPackage(this, targetInput.getText().toString());
            BlockRules.setPatternsText(this, rulesInput.getText().toString());
            if (MuteAdsVpnService.isRunning.get()) {
                startMuteAds();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(8);
        root.addView(saveBtn, lp);

        TextView logLabel = new TextView(this);
        logLabel.setText("Recent Filter Activity");
        logLabel.setTextColor(Color.parseColor("#C2D4CD"));
        logLabel.setPadding(0, dp(16), 0, dp(4));
        root.addView(logLabel);

        logText = new TextView(this);
        logText.setTextSize(12);
        logText.setTextColor(Color.parseColor("#8FA99F"));
        logText.setBackgroundColor(Color.parseColor("#111917"));
        logText.setPadding(dp(10), dp(10), dp(10), dp(10));
        root.addView(logText);

        scroll.addView(root);
        setContentView(scroll);
    }

    private void startMuteAds() {
        BlockRules.setTargetPackage(this, targetInput.getText().toString());
        BlockRules.setPatternsText(this, rulesInput.getText().toString());
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN);
        } else {
            onActivityResult(REQ_VPN, RESULT_OK, null);
        }
    }

    private void stopMuteAds() {
        Intent i = new Intent(this, MuteAdsVpnService.class);
        i.setAction(MuteAdsVpnService.ACTION_STOP);
        startService(i);
        updateUi();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            i.putExtra(MuteAdsVpnService.EXTRA_TARGET, BlockRules.getTargetPackage(this));
            startForegroundService(i);
            updateUi();
        }
    }

    private void updateUi() {
        boolean running = MuteAdsVpnService.isRunning.get();
        statusText.setText(running
            ? "Status: ACTIVE (" + MuteAdsVpnService.getActiveTarget() + ")"
            : "Status: STOPPED");
        statusText.setTextColor(running ? Color.parseColor("#34D399") : Color.parseColor("#F87171"));
        toggleBtn.setText(running ? "Stop Ad Protection" : "Start Ad Protection");
        statsText.setText("Blocked: " + MuteAdsVpnService.blockedCount.get()
            + "   Allowed: " + MuteAdsVpnService.allowedCount.get());
        List<String> evts = MuteAdsVpnService.getRecentEvents();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(evts.size(), 18); i++) {
            if (i > 0) sb.append('\n');
            sb.append(evts.get(i));
        }
        logText.setText(sb.length() == 0 ? "No requests captured yet." : sb.toString());
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }
}
