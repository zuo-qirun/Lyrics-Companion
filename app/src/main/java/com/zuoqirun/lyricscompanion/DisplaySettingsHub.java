package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;

import java.util.EnumMap;

/** One selected display object, one settings surface; no preference writes or duplicate switches. */
final class DisplaySettingsHub extends LinearLayout {
    private final LinearLayout destinations;
    private final EnumMap<DisplaySettingsRoute.Target, String> states =
            new EnumMap<>(DisplaySettingsRoute.Target.class);
    private final LinearLayout details;
    private final EnumMap<DisplaySettingsRoute.Target, MaterialButton> buttons =
            new EnumMap<>(DisplaySettingsRoute.Target.class);
    private final EnumMap<DisplaySettingsRoute.Target, LinearLayout> pages =
            new EnumMap<>(DisplaySettingsRoute.Target.class);
    private DisplaySettingsRoute.Target selected;
    private boolean wide;

    DisplaySettingsHub(Context context, DisplaySettingsRoute.Target initial) {
        super(context);
        setOrientation(VERTICAL);
        setBaselineAligned(false);
        selected = initial;
        destinations = new LinearLayout(context);
        destinations.setOrientation(VERTICAL);
        details = new LinearLayout(context);
        details.setOrientation(VERTICAL);
        for (DisplaySettingsRoute.Target target : DisplaySettingsRoute.Target.values()) {
            MaterialButton button = new MaterialButton(context);
            button.setText(target.title);
            button.setTextSize(14);
            button.setAllCaps(false);
            button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            button.setPadding(dp(6), dp(8), dp(6), dp(8));
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(dp(58));
            button.setCornerRadius(dp(16));
            button.setRippleColor(ColorStateList.valueOf(0x33FFFFFF));
            button.setOnClickListener(v -> select(target));
            buttons.put(target, button);
            LinearLayout page = new LinearLayout(context);
            page.setOrientation(VERTICAL);
            pages.put(target, page);
            details.addView(page, new LayoutParams(-1, -2));
        }
        addView(destinations, new LayoutParams(-1, -2));
        addView(details, new LayoutParams(-1, -2));
        arrange(false);
        select(initial);
    }

    void addPanel(DisplaySettingsRoute.Target target, View panel) {
        LayoutParams params = new LayoutParams(-1, -2);
        params.topMargin = dp(12);
        pages.get(target).addView(panel, params);
    }

    DisplaySettingsRoute.Target selected() { return selected; }

    void select(DisplaySettingsRoute.Target target) {
        selected = target;
        for (DisplaySettingsRoute.Target candidate : DisplaySettingsRoute.Target.values()) {
            boolean active = candidate == target;
            pages.get(candidate).setVisibility(active ? VISIBLE : GONE);
            MaterialButton button = buttons.get(candidate);
            button.setSelected(active);
            button.setTextColor(active ? SettingsStyleHelper.COLOR_VALUE : SettingsStyleHelper.COLOR_TEXT_PRIMARY);
            button.setBackgroundTintList(ColorStateList.valueOf(active
                    ? SettingsStyleHelper.COLOR_SELECTED : SettingsStyleHelper.COLOR_CARD_BG));
        }
    }

    void setStatus(DisplaySettingsRoute.Target target, String status) {
        MaterialButton button = buttons.get(target);
        states.put(target, status);
        String title = wide ? target.title : compactTitle(target);
        String label = title + "\n" + status;
        if (label.contentEquals(button.getText())) return;
        android.text.SpannableString styled = new android.text.SpannableString(label);
        int color = "已开启".equals(status) ? SettingsStyleHelper.COLOR_ON
                : "待授权".equals(status) ? 0xFFFFBD67 : SettingsStyleHelper.COLOR_TEXT_SECONDARY;
        styled.setSpan(new android.text.style.ForegroundColorSpan(color),
                title.length() + 1, label.length(), 0);
        styled.setSpan(new android.text.style.RelativeSizeSpan(.84f),
                title.length() + 1, label.length(), 0);
        button.setText(styled);
        button.setContentDescription(target.title + "，" + status + "，" + target.description);
    }

    private String compactTitle(DisplaySettingsRoute.Target target) {
        switch (target) {
            case SECONDARY: return "副屏";
            case TOP: return "顶部条";
            case SPECTRUM: return "底部频谱";
            default: return "主屏";
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        boolean next = DisplaySettingsRoute.useSideList(Math.round(w / getResources().getDisplayMetrics().density));
        if (next != wide) post(() -> {
            if (next != wide) arrange(next);
        });
    }

    private void arrange(boolean useSideList) {
        wide = useSideList;
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        setGravity(Gravity.TOP);
        destinations.removeAllViews();
        // Detach from the old row before reparenting on a width change.
        for (MaterialButton button : buttons.values()) {
            if (button.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) button.getParent()).removeView(button);
            }
        }
        destinations.setLayoutParams(wide ? new LayoutParams(dp(212), -2) : new LayoutParams(-1, -2));
        LayoutParams detailParams = wide ? new LayoutParams(0, -2, 1f) : new LayoutParams(-1, -2);
        detailParams.leftMargin = wide ? dp(16) : 0;
        details.setLayoutParams(detailParams);
        destinations.setOrientation(wide ? VERTICAL : HORIZONTAL);
        int index = 0;
        for (DisplaySettingsRoute.Target target : DisplaySettingsRoute.Target.values()) {
            MaterialButton button = buttons.get(target);
            button.setGravity(wide ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
            button.setPadding(dp(wide ? 16 : 2), dp(8), dp(wide ? 16 : 2), dp(8));
            LayoutParams params = wide ? new LayoutParams(-1, -2) : new LayoutParams(0, -2, 1f);
            if (!wide && index++ > 0) params.leftMargin = dp(5);
            destinations.addView(button, params);
            if (states.containsKey(target)) setStatus(target, states.get(target));
        }
    }

    private int dp(int value) { return SettingsStyleHelper.dp(getContext(), value); }
}
