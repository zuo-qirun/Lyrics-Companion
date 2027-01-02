package com.zuoqirun.lyricscompanion;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.materialswitch.MaterialSwitch;

/** Display-scoped controls for the compact lyric presentation. */
@SuppressLint("SetTextI18n")
public final class CompactSettingsActivity extends SettingsActivity implements DisplaySlotHost {
    static final String EXTRA_SECONDARY = "secondary";
    private boolean secondary;
    private int displaySlot;
    private PanelPreview preview;
    private SettingsNavigator navigation;

    @Override public SharedPreferences displaySlotPreferences() {
        return DisplaySlotContext.preferencesFor(this, displaySlot);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        secondary = getIntent().getBooleanExtra(EXTRA_SECONDARY, false);
        displaySlot = DisplaySlotContext.slotFrom(getIntent(), secondary);
        secondary = displaySlot > DisplaySlotRegistry.MAIN_SLOT;
        // The launcher is intentionally conditional. Finishing here also prevents stale
        // shortcuts from editing a style that is no longer selected.
        if (!"compact".equals(AppPreferences.overlayStyle(this, secondary))) {
            finish();
            return;
        }
        navigation = new SettingsNavigator(this, "紧凑专属设置",
                DisplaySlotRegistry.slotLabel(this, displaySlot) + " · 紧凑", "compact", new SettingsValues(this, secondary));
        preview = new PanelPreview(this, secondary);
        navigation.attachPreview(preview);

        LinearLayout content = card("歌词内容");
        addToggle(content, "显示下一句歌词（双行）", AppPreferences.KEY_COMPACT_SHOW_NEXT_LINE,
                AppPreferences.compactShowNextLine(this, secondary));
        addToggle(content, "显示歌词翻译（替代下一句）",
                AppPreferences.KEY_REFINED_SHOW_TRANSLATION,
                AppPreferences.refinedShowTranslation(this, secondary));
        navigation.addSection(content, SettingsCatalog.Category.COMMON, "歌词内容");

        TextView note = text("紧凑歌词按窗口宽高自动缩放；双行模式优先显示本句与下一句。", 12,
                0xFFB2B4BF, false);
        note.setPadding(dp(4), dp(14), dp(4), 0);
        content.addView(note);
        navigation.finish(state);
    }

    @Override protected void onResume() {
        super.onResume();
        LyricsDisplayService.setSettingsVisible(this, true);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (navigation != null) navigation.save(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPause() {
        LyricsDisplayService.setSettingsVisible(this, false);
        super.onPause();
    }

    private void addToggle(LinearLayout parent, String title, String key, boolean initial) {
        parent = navigation.row(parent, key, title);
        MaterialSwitch toggle = SettingsStyleHelper.toggle(this, title, "");
        toggle.setChecked(initial);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.putDisplayBoolean(this, secondary, key, checked);
            changed();
        });
        parent.addView(toggle);
        navigation.scopeNote(parent, key);
    }

    private void changed() {
        if (preview != null) preview.reloadStyle();
        if (navigation != null) navigation.refresh();
        AppPreferences.changed(this);
        AudioSpectrumSource.sync(this);
        LyricsDisplayService.setSettingsVisible(this, true);
        if (secondary) LyricsDisplayService.refreshSecondary(this);
    }

    private LinearLayout card(String title) {
        return SettingsStyleHelper.createCard(this, title);
    }

    private TextView text(String text, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

}
