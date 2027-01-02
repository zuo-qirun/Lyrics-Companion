package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** A slider and exact numeric input share one range and commit path. */
@android.annotation.SuppressLint("SetTextI18n")
final class SettingsSlider {
    interface Listener { void accept(int value); }

    private SettingsSlider() {}

    static void add(LinearLayout parent, String title, int min, int max, int initial,
                    String suffix, Listener consumer) {
        add(parent, title, min, max, initial, suffix, consumer, true);
    }

    // Resizing a system window should happen once at the end of a drag.
    static void addOnRelease(LinearLayout parent, String title, int min, int max, int initial,
                             String suffix, Listener consumer) {
        add(parent, title, min, max, initial, suffix, consumer, false);
    }

    private static void add(LinearLayout parent, String title, int min, int max, int initial,
                            String suffix, Listener consumer, boolean live) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, 0, 0);
        row.addView(SettingsStyleHelper.createText(context, title, 16, 0xFFF6F6FA, false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = SettingsStyleHelper.createText(context, formatValue(initial, suffix), 15, SettingsStyleHelper.COLOR_VALUE, true);
        row.addView(value);
        parent.addView(row);
        SeekBar seek = new SeekBar(context);
        seek.setMax(max - min);
        seek.setProgress(Math.max(min, Math.min(max, initial)) - min);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF74B9FF));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF74B9FF));
        }
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int selected = min + progress;
                value.setText(formatValue(selected, suffix));
                if (fromUser && (live || !dragging)) consumer.accept(selected);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (!live) consumer.accept(min + bar.getProgress());
            }
        });
        row.setMinimumHeight(SettingsStyleHelper.dp(context, 48));
        SettingsStyleHelper.touch(row, 10);
        seek.setContentDescription(title);
        row.setOnClickListener(v -> {
            android.widget.EditText input = new android.widget.EditText(context);
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | (min < 0 ? android.text.InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
            input.setText(String.valueOf(min + seek.getProgress()));
            input.selectAll();
            androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                    .setTitle(title).setMessage("输入范围 " + min + " – " + max + suffix)
                    .setView(input).setNegativeButton("取消", null).setPositiveButton("应用", null).show();
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(button -> {
                try {
                    int number = Integer.parseInt(input.getText().toString().trim());
                    if (number >= min && number <= max) {
                        seek.setProgress(number - min);
                        consumer.accept(number);
                        dialog.dismiss();
                        return;
                    }
                } catch (NumberFormatException ignored) { }
                input.setError("请输入 " + min + " 到 " + max + " 之间的整数");
            });
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, SettingsStyleHelper.dp(context, 48)));
    }

    static String formatValue(int value, String suffix) {
        return (value > 0 && " ms".equals(suffix) ? "+" : "") + value + suffix;
    }

}
