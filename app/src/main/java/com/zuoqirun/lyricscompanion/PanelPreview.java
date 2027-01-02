package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;

/** Measure the real renderer in panel coordinates, then fit it inside the editor. */
@android.annotation.SuppressLint("ViewConstructor") // Programmatic only, requires a display scope.
final class PanelPreview extends FrameLayout {
    private final LyricsPanelView panel;
    private final boolean secondary;
    private final boolean topStrip;

    PanelPreview(Context context, boolean secondary) {
        this(context, secondary, false);
    }

    PanelPreview(Context context, boolean secondary, boolean topStrip) {
        super(context);
        this.secondary = secondary;
        this.topStrip = topStrip;
        panel = new LyricsPanelView(context, secondary, false, topStrip);
        panel.enableSettingsPreview();
        addView(panel, new LayoutParams(1, 1, Gravity.CENTER));
        setBackground(SettingsStyleHelper.fill(context, 0xFF17181C, 18));
        reloadStyle();
    }

    void reloadStyle() {
        panel.reloadStyle();
        float density = getResources().getDisplayMetrics().density;
        int width = topStrip ? getResources().getConfiguration().screenWidthDp
                : AppPreferences.panelWidthDp(getContext(), secondary);
        int height = topStrip ? 86 : AppPreferences.panelHeightDp(getContext(), secondary);
        LayoutParams params = (LayoutParams) panel.getLayoutParams();
        // Limit backing bitmaps on high-density phones and large external displays.
        float scale = Math.min(density, 1600f / Math.max(1, Math.max(width, height)));
        int w = Math.max(1, Math.round(width * scale));
        int h = Math.max(1, Math.round(height * scale));
        if (w != params.width || h != params.height) {
            params.width = w;
            params.height = h;
            panel.setLayoutParams(params);
            setContentDescription("预览 " + width + " × " + height + " dp");
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        float fit = Math.min(getWidth() / (float) panel.getWidth(), getHeight() / (float) panel.getHeight());
        panel.setScaleX(fit);
        panel.setScaleY(fit);
    }
}
