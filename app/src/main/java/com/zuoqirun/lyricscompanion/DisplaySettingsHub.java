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
            button.setText(target.title + "\n" + target.description);
            button.setTextSize(14);
            button.setAllCaps(false);
            button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            button.setPadding(dp(14), dp(10), dp(14), dp(10));
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(dp(80));
            button.setCornerRadius(dp(16));
            button.setStrokeWidth(dp(1));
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
            button.setTextColor(active ? 0xFF6EE7F2 : 0xFFD7E1EE);
            button.setBackgroundTintList(ColorStateList.valueOf(active ? 0xFF123345 : 0xFF101E31));
            button.setStrokeColor(ColorStateList.valueOf(active ? 0xFF429CA8 : 0xFF26374D));
        }
    }

    void setStatus(DisplaySettingsRoute.Target target, String status) {
        MaterialButton button = buttons.get(target);
        String label = target.title + "\n" + status;
        if (!label.contentEquals(button.getText())) button.setText(label);
        button.setContentDescription(target.title + "，" + status + "，打开此显示对象的设置");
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
        LinearLayout row = null;
        int index = 0;
        for (DisplaySettingsRoute.Target target : DisplaySettingsRoute.Target.values()) {
            if (wide || index % 2 == 0) {
                row = new LinearLayout(getContext());
                row.setBaselineAligned(false);
                destinations.addView(row, new LayoutParams(-1, -2));
            }
            LayoutParams params = new LayoutParams(0, -2, 1f);
            if (!wide && index % 2 != 0) params.leftMargin = dp(8);
            row.addView(buttons.get(target), params);
            index++;
        }
    }

    private int dp(int value) { return SettingsStyleHelper.dp(getContext(), value); }
}
