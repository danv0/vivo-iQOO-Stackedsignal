package com.sdmnx.signalstyle;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public class SettingsActivity extends Activity {

    private static final int RANGE_MIN = -10;
    private static final int RANGE_MAX = 10;

    private SharedPreferences sp;
    private CheckBox cbKeep5g;
    private CheckBox cbArrows;
    private TextView tip;
    private TextView marginLabel;
    private SeekBar marginBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences(Config.PREF, MODE_PRIVATE);

        int pad = (int) (getResources().getDisplayMetrics().density * 20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("堆叠信号");
        title.setTextSize(22);
        title.setPadding(0, 0, 0, pad / 2);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("竖条 = 卡1 · 圆点 = 卡2");
        sub.setTextSize(13);
        sub.setTextColor(Color.GRAY);
        sub.setPadding(0, 0, 0, pad);
        root.addView(sub);

        cbKeep5g = new CheckBox(this);
        cbKeep5g.setText("保留「5G」文字（系统原生）");
        cbKeep5g.setChecked(sp.getBoolean(Config.KEY_KEEP_5G, true));
        root.addView(cbKeep5g);

        cbArrows = new CheckBox(this);
        cbArrows.setText("显示上下行箭头");
        cbArrows.setChecked(sp.getBoolean(Config.KEY_ARROWS, true));
        root.addView(cbArrows);

        marginLabel = new TextView(this);
        marginLabel.setTextSize(14);
        marginLabel.setPadding(0, pad / 2, 0, 0);
        root.addView(marginLabel);

        marginBar = new SeekBar(this);
        marginBar.setMax(RANGE_MAX - RANGE_MIN);
        marginBar.setProgress(Math.max(RANGE_MIN, Math.min(RANGE_MAX, getMarginDp())) - RANGE_MIN);
        marginBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int dp = progress + RANGE_MIN;
                marginLabel.setText("信号左边距：" + (dp > 0 ? "+" + dp : String.valueOf(dp)) + " dp");
                if (!fromUser) return;
                sp.edit().putInt(Config.KEY_MARGIN, dp).apply();
                notifyChanged();
                updateTip();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        root.addView(marginBar);
        marginLabel.setText("信号左边距：" + getMarginDp() + " dp");

        android.widget.Button restart = new android.widget.Button(this);
        restart.setText("一键重启系统界面");
        restart.setAllCaps(false);
        restart.setPadding(0, pad / 2, 0, pad / 2);
        restart.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                restartSystemUi();
            }
        });
        root.addView(restart);

        tip = new TextView(this);
        tip.setTextSize(12);
        tip.setTextColor(Color.GRAY);
        tip.setPadding(0, pad, 0, 0);
        root.addView(tip);

        CompoundButton.OnCheckedChangeListener l =
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        sp.edit()
                          .putBoolean(Config.KEY_KEEP_5G, cbKeep5g.isChecked())
                          .putBoolean(Config.KEY_ARROWS, cbArrows.isChecked())
                          .putInt(Config.KEY_MARGIN, getMarginDp())
                          .apply();
                        notifyChanged();
                        updateTip();
                    }
                };
        cbKeep5g.setOnCheckedChangeListener(l);
        cbArrows.setOnCheckedChangeListener(l);

        ScrollView sv = new ScrollView(this);
        sv.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        updateTip();
        notifyChanged();
    }


    private void notifyChanged() {
        try {
            getContentResolver().notifyChange(Config.CONFIG_URI, null);
        } catch (Throwable ignored) { }
    }

    private void updateTip() {
        tip.setText("改完约 1 秒内生效（需模块已被 LSPosed 加载）。\n"
                + "当前：5G 文字 " + (cbKeep5g.isChecked() ? "显示" : "隐藏")
                + " · 箭头 " + (cbArrows.isChecked() ? "显示" : "隐藏")
                + " · 边距 " + getMarginDp() + " dp"
                + "\n\n5G/箭头都是系统原生的，模块只替换信号图标本身。"
                + "\nWiFi 下会自动隐藏 5G（避免和图标重叠）。"
                + "\n作用域需勾选 com.android.systemui");
        tip.setGravity(Gravity.START);
    }

    private int getMarginDp() {
        return sp.getInt(Config.KEY_MARGIN, 0);
    }


    private void restartSystemUi() {
        final android.app.AlertDialog[] holder = new android.app.AlertDialog[1];
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    holder[0] = new android.app.AlertDialog.Builder(SettingsActivity.this)
                            .setTitle("堆叠信号")
                            .setMessage("正在重启系统界面…\n如果弹出 root 授权请点允许。")
                            .setCancelable(false)
                            .setPositiveButton("好", null)
                            .create();
                    holder[0].show();
                } catch (Throwable ignored) { }
            }
        });
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = runSu("kill -9 $(/system/bin/pidof com.android.systemui)");
                if (!ok) {
                    ok = runSu("/system/bin/pkill -9 -f com.android.systemui");
                }
                if (ok) {
                    dismissQuietly(holder[0]);
                } else {
                    dismissQuietly(holder[0]);
                    showDialog("重启失败：root 授权被拒绝。\n请在 KernelSU / Magisk 里给「堆叠信号」授权后再试。");
                }
            }
        }).start();
    }

    private void dismissQuietly(final android.app.AlertDialog d) {
        if (d == null) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try { d.dismiss(); } catch (Throwable ignored) { }
            }
        });
    }


    private void showDialog(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    new android.app.AlertDialog.Builder(SettingsActivity.this)
                            .setTitle("堆叠信号")
                            .setMessage(msg)
                            .setPositiveButton("好", null)
                            .show();
                } catch (Throwable ignored) { }
            }
        });
    }

    private boolean runSu(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            return p.waitFor() == 0;
        } catch (Throwable t) {
            return false;
        }
    }
}
