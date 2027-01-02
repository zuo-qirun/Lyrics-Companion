package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static com.zuoqirun.lyricscompanion.SettingsStyleHelper.*;

/** A single accessible action with independent label, supporting text and live value. */
@android.annotation.SuppressLint("ViewConstructor") // Rows always require a title and an action.
final class SettingsRow extends LinearLayout {
    private final TextView value;

    SettingsRow(Context context, String title, String detail, Runnable action) {
        this(context, null, 0, title, detail, action);
    }

    SettingsRow(Context context, SettingsIcon.Symbol symbol, int tint,
                String title, String detail, Runnable action) {
        super(context);
        setBaselineAligned(false);
        setGravity(Gravity.CENTER_VERTICAL);
        int outer = symbol == null ? 0 : dp(context, 14);
        setPadding(outer, dp(context, 10), outer, dp(context, 10));
        setMinimumHeight(dp(context, symbol == null ? 52 : 58));
        if (symbol != null) {
            ImageView icon = new ImageView(context);
            icon.setImageDrawable(new SettingsIcon(symbol, 0xFFFFFFFF, dp(context, 21)));
            icon.setBackground(fill(context, tint, 9));
            icon.setScaleType(ImageView.ScaleType.CENTER);
            LayoutParams params = new LayoutParams(dp(context, 32), dp(context, 32));
            params.rightMargin = dp(context, 13);
            addView(icon, params);
        }
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(VERTICAL);
        text.addView(createText(context, title, 16, COLOR_TEXT_PRIMARY, false));
        if (detail != null && !detail.isEmpty()) {
            TextView note = createText(context, detail, 13, COLOR_TEXT_SECONDARY, false);
            note.setPadding(0, dp(context, 3), 0, 0);
            text.addView(note);
        }
        addView(text, new LayoutParams(0, -2, 1f));
        value = createText(context, "", 14, COLOR_TEXT_SECONDARY, false);
        value.setPadding(dp(context, 6), 0, dp(context, 4), 0);
        value.setVisibility(GONE);
        addView(value, new LayoutParams(-2, -2));
        ImageView arrow = new ImageView(context);
        arrow.setImageDrawable(new SettingsIcon(SettingsIcon.Symbol.NEXT, 0xFF94959F, dp(context, 16)));
        addView(arrow, new LayoutParams(dp(context, 18), dp(context, 18)));
        touch(this, symbol == null ? 10 : 16);
        setOnClickListener(v -> action.run());
    }

    void setValue(String status, int color) {
        if (!status.contentEquals(value.getText())) value.setText(status);
        value.setVisibility(status.isEmpty() ? GONE : VISIBLE);
        if (value.getCurrentTextColor() != color) value.setTextColor(color);
    }

    void showPermission(boolean granted) {
        setValue(granted ? "已授权" : "去授权", granted ? COLOR_ON : COLOR_VALUE);
    }
}
