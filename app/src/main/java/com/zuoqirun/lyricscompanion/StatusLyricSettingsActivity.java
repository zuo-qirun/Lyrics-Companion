package com.zuoqirun.lyricscompanion;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.view.View;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;

/** Settings for the transparent lyric strip embedded around the system status area. */
@SuppressLint("SetTextI18n")
public final class StatusLyricSettingsActivity extends SettingsActivity {
    private LyricsPanelView previewPanel;
    private LinearLayout rowMode;
    private LinearLayout nextLine;
    private TextView blurNote;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF101114);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("顶部歌词条");
        toolbar.setSubtitle("仅调整顶部歌词条");
        toolbar.setTitleTextColor(Color.WHITE);
        toolbar.setSubtitleTextColor(0xFFA9B6C8);
        toolbar.setNavigationIcon(new SettingsIcon(SettingsIcon.Symbol.BACK, SettingsStyleHelper.COLOR_VALUE, dp(24)));
        toolbar.setNavigationContentDescription("返回");
        toolbar.setNavigationOnClickListener(v -> finish());
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(70)));

        LinearLayout preview = card("预览");
        previewPanel = new LyricsPanelView(this, false, false, true);
        previewPanel.enableSettingsPreview();
        preview.addView(previewPanel, new LinearLayout.LayoutParams(-1, dp(86)));
        addCard(root, preview);

        LinearLayout layout = card("布局与字号");
        addSeek(layout, "歌词字号", 60, 200, AppPreferences.topLyricFontScale(this), "%",
                AppPreferences.KEY_TOP_LYRIC_FONT_SCALE);
        addSeek(layout, "显示区域宽度", TopLyricLayout.MIN_REGION_PERCENT, 100, AppPreferences.topLyricRegionPercent(this), "%",
                AppPreferences.KEY_TOP_LYRIC_REGION_PERCENT);
        addChoice(layout, "垂直位置", new String[]{"沿用原位置", "屏幕贴顶", "系统状态栏同高（单行）"},
                new String[]{"legacy", "top", "status"}, AppPreferences.KEY_TOP_LYRIC_PLACEMENT, "legacy");
        rowMode = group(layout);
        addChoice(rowMode, "歌词行数", new String[]{"双行", "单行", "自动（有翻译或下一句时双行）"},
                new String[]{"double", "single", "auto"}, AppPreferences.KEY_TOP_LYRIC_ROWS, "double");
        addChoice(layout, "区域水平对齐", new String[]{"居中", "靠左", "靠右"},
                new String[]{"center", "left", "right"}, AppPreferences.KEY_TOP_LYRIC_ALIGN, "center");
        int horizontalRange = AppPreferences.topLyricMaxOffsetDp(this);
        addSeek(layout, "左侧留白", 0, horizontalRange,
                AppPreferences.get(this).getInt(AppPreferences.KEY_TOP_LYRIC_LEFT_MARGIN, 0), " dp",
                AppPreferences.KEY_TOP_LYRIC_LEFT_MARGIN);
        addSeek(layout, "右侧留白", 0, horizontalRange,
                AppPreferences.get(this).getInt(AppPreferences.KEY_TOP_LYRIC_RIGHT_MARGIN, 0), " dp",
                AppPreferences.KEY_TOP_LYRIC_RIGHT_MARGIN);
        addSeek(layout, "水平偏移", -horizontalRange, horizontalRange,
                AppPreferences.topLyricOffsetXDp(this), " dp",
                AppPreferences.KEY_TOP_LYRIC_OFFSET_X_DP);
        addSeek(layout, "垂直偏移", -240, 240, AppPreferences.topLyricOffsetYDp(this), " dp",
                AppPreferences.KEY_TOP_LYRIC_OFFSET_Y_DP);
        nextLine = group(layout);
        addSeek(nextLine, "第二行字号", 45, 160, AppPreferences.topLyricNextFontScale(this), "%",
                AppPreferences.KEY_TOP_LYRIC_NEXT_FONT_SCALE);
        addToggle(nextLine, "第二行优先显示翻译",
                AppPreferences.KEY_TOP_LYRIC_SHOW_TRANSLATION,
                AppPreferences.topLyricShowTranslation(this));
        addToggle(layout, "显示律动条", AppPreferences.KEY_TOP_LYRIC_SPECTRUM,
                AppPreferences.topLyricSpectrum(this));
        TextView layoutNote = text("左右留白可避开车况和时钟。与状态栏同高时只能显示一行。", 12,
                0xFFB2B4BF, false);
        layoutNote.setLineSpacing(0f, 1.2f);
        layoutNote.setPadding(0, dp(8), 0, 0);
        layout.addView(layoutNote);
        addCard(root, layout);

        LinearLayout textEffects = card("文字特效");
        LinearLayout effectParameters = new LinearLayout(this);
        effectParameters.setOrientation(LinearLayout.VERTICAL);
        LinearLayout effectMotion = new LinearLayout(this);
        effectMotion.setOrientation(LinearLayout.VERTICAL);
        LinearLayout effectSpeed = new LinearLayout(this);
        effectSpeed.setOrientation(LinearLayout.VERTICAL);
        String initialEffect = LyricEffectRules.normalize(AppPreferences.get(this)
                .getString(AppPreferences.KEY_TOP_LYRIC_EFFECT, "none"));
        addChoiceValue(textEffects, "顶部条文字特效", LyricEffectCatalog.labels(),
                LyricEffectCatalog.values(), initialEffect, value -> {
                    AppPreferences.get(this).edit().putString(AppPreferences.KEY_TOP_LYRIC_EFFECT, value).apply();
                    updateEffectParameters(value, effectParameters, effectMotion, effectSpeed);
                });
        addSeek(effectParameters, "特效强度", 0, 100,
                AppPreferences.get(this).getInt(AppPreferences.KEY_TOP_LYRIC_EFFECT_STRENGTH, 50), "%",
                AppPreferences.KEY_TOP_LYRIC_EFFECT_STRENGTH);
        addSeek(effectSpeed, "特效速度", 25, 300,
                AppPreferences.get(this).getInt(AppPreferences.KEY_TOP_LYRIC_EFFECT_SPEED, 100), "%",
                AppPreferences.KEY_TOP_LYRIC_EFFECT_SPEED);
        effectMotion.addView(effectSpeed);
        addChoiceValue(effectMotion, "特效帧率", new String[]{"关闭动画", "24 fps", "30 fps", "60 fps"},
                new String[]{"0", "24", "30", "60"},
                String.valueOf(AppPreferences.get(this).getInt(AppPreferences.KEY_TOP_LYRIC_EFFECT_FPS, 30)),
                value -> AppPreferences.setTopLyricInt(this, AppPreferences.KEY_TOP_LYRIC_EFFECT_FPS,
                        Integer.parseInt(value)));
        effectParameters.addView(effectMotion);
        textEffects.addView(effectParameters);
        updateEffectParameters(initialEffect, effectParameters, effectMotion, effectSpeed);
        textEffects.addView(text("15 项特效及参数只作用于顶部歌词条。卡拉 OK 无逐字数据时按句长估算，速度跟随播放；关闭动画停用动态项，保留镜像与磨砂。低帧率也会限制本条的逐字、粒子与律动重绘。", 12,
                0xFFB2B4BF, false));
        addCard(root, textEffects);
        LinearLayout effects = card("歌词粒子与消散");
        // The strip is its own display object: the dissolve family below is stored separately
        // from the main screen, so tuning the main overlay no longer changes the strip.
        final View[][] dependents = new View[1][];
        MaterialSwitch particles = addToggle(effects, "本句结束粒子消散",
                AppPreferences.KEY_TOP_LYRIC_PARTICLES, AppPreferences.topLyricParticles(this),
                () -> setDependentVisibility(
                        AppPreferences.topLyricParticles(this), dependents[0]));
        View[] amountRow = addSeekRow(effects, "粒子量", 20, 300,
                AppPreferences.topLyricParticleAmount(this), "%",
                AppPreferences.KEY_TOP_LYRIC_PARTICLE_AMOUNT);
        MaterialSwitch wordErase = addToggle(effects, "逐字歌词及时擦除",
                AppPreferences.KEY_TOP_LYRIC_WORD_DISSOLVE,
                AppPreferences.topLyricWordDissolve(this), null);
        dependents[0] = new View[] { amountRow[0], amountRow[1], wordErase };
        setDependentVisibility(particles.isChecked(), dependents[0]);
        addSeek(effects, "上一句不透明度", 0, 100,
                AppPreferences.topLyricPreviousOpacity(this), "%",
                AppPreferences.KEY_TOP_LYRIC_PREVIOUS_OPACITY);
        TextView effectsNote = text("这些选项只作用于顶部歌词条，不影响主屏；首次调整前沿用主屏设置。",
                12, 0xFFB2B4BF, false);
        effectsNote.setLineSpacing(0f, 1.2f);
        effectsNote.setPadding(0, dp(8), 0, 0);
        effects.addView(effectsNote);
        addCard(root, effects);

        LinearLayout colors = card("颜色与描边");
        colors.addView(new SettingsRow(this, "顶部条颜色与描边", "仅影响顶部歌词条", () ->
                startActivity(new android.content.Intent(this, ColorSettingsActivity.class)
                        .putExtra(ColorSettingsActivity.EXTRA_SCOPE, 2))));
        addCard(root, colors);

        LinearLayout background = card("背景样式");
        addChoice(background, "顶部条配色环境", new String[]{"跟随应用 / 系统昼夜", "浅色背景（固定深色歌词）", "深色背景（固定浅色歌词）"},
                new String[]{"auto", "light", "dark"}, AppPreferences.KEY_TOP_LYRIC_COLOR_ENVIRONMENT, "auto");
        TextView colorEnvironmentNote = text("系统昼夜模式与桌面状态栏图标颜色可能不同。动态壁纸或地图下看不清时，可在这里单独指定顶部条配色环境；应用无法读取其他窗口的实际图标颜色。", 12, 0xFFB2B4BF, false);
        colorEnvironmentNote.setPadding(0, dp(8), 0, dp(8));
        background.addView(colorEnvironmentNote);
        addBackgroundChoice(background);
        blurNote = text("毛玻璃需要系统支持跨窗口模糊，不支持时降级为浅色半透明。", 12,
                0xFFB2B4BF, false);
        blurNote.setPadding(0, dp(8), 0, 0);
        background.addView(blurNote);
        refreshLayoutOptions();
        addCard(root, background);

        setContentView(scroll);
        CustomFontStore.applyToViewTree(this, scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        LyricsDisplayService.setSettingsVisible(this, true);
    }

    @Override protected void onPause() {
        LyricsDisplayService.setSettingsVisible(this, false);
        super.onPause();
    }

    private void addSeek(LinearLayout parent, String title, int min, int max, int initial,
                         String suffix, String key) {
        addSeekRow(parent, title, min, max, initial, suffix, key);
    }

    /** Same row, but the caller gets the views it needs to show or hide a dependent setting. */
    private View[] addSeekRow(LinearLayout parent, String title, int min, int max, int initial,
                              String suffix, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, 0);
        row.addView(text(title, 14, 0xFFD7E1EE, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = text(format(initial, suffix), 13, 0xFF74B9FF, true);
        row.addView(value);
        parent.addView(row);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(Math.max(min, Math.min(max, initial)) - min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int selected = min + progress;
                value.setText(format(selected, suffix));
                if (!user) return;
                AppPreferences.setTopLyricInt(StatusLyricSettingsActivity.this, key, selected);
                updatePreview();
                AppPreferences.changed(StatusLyricSettingsActivity.this);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, dp(38)));
        return new View[] { row, seek };
    }

    /** Rows that only matter while the feature they belong to is on. */
    private static void setDependentVisibility(boolean visible, View[] views) {
        if (views == null) return;
        for (View view : views) {
            if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private MaterialSwitch addToggle(LinearLayout parent, String title, String key,
                                     boolean initial) {
        return addToggle(parent, title, key, initial, null);
    }

    private MaterialSwitch addToggle(LinearLayout parent, String title, String key,
                                     boolean initial, Runnable afterChange) {
        MaterialSwitch toggle = SettingsStyleHelper.toggle(this, title, "");
        toggle.setChecked(initial);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(key, checked).apply();
            updatePreview();
            AudioSpectrumSource.sync(this);
            AppPreferences.changed(this);
            if (afterChange != null) afterChange.run();
        });
        parent.addView(toggle);
        return toggle;
    }

    private void addBackgroundChoice(LinearLayout parent) {
        String[] labels = {"完全透明", "毛玻璃", "紧凑单行背景"};
        String[] values = {"transparent", "blur", "compact"};
        addChoice(parent, "背景样式", labels, values, AppPreferences.KEY_TOP_LYRIC_BACKGROUND,
                AppPreferences.topLyricBackground(this));
    }

    private void addChoice(LinearLayout parent, String title, String[] labels, String[] values,
                           String key, String fallback) {
        addChoiceValue(parent, title, labels, values, AppPreferences.get(this).getString(key, fallback),
                value -> AppPreferences.get(this).edit().putString(key, value).apply());
    }

    private interface ChoiceChange { void accept(String value); }

    /** Shared spinner handling keeps integer choices stored as integers, including FPS. */
    private void addChoiceValue(LinearLayout parent, String title, String[] labels, String[] values,
                                String initial, ChoiceChange onChange) {
        parent.addView(text(title, 14, 0xFFD7E1EE, true));
        Spinner spinner = SettingsStyleHelper.choice(this);
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        for (int i = 0; i < values.length; i++) if (values[i].equals(initial)) {
            spinner.setSelection(i, false); break;
        }
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            String selected = initial;
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  android.view.View view, int position, long id) {
                if (values[position].equals(selected)) return;
                selected = values[position];
                onChange.accept(selected);
                refreshLayoutOptions();
                updatePreview();
                AppPreferences.changed(StatusLyricSettingsActivity.this);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void updateEffectParameters(String value, View parameters, View motion, View speed) {
        parameters.setVisibility("none".equals(value) ? View.GONE : View.VISIBLE);
        motion.setVisibility(LyricEffectCatalog.find(value).animated ? View.VISIBLE : View.GONE);
        speed.setVisibility("karaoke".equals(value) ? View.GONE : View.VISIBLE);
    }

    private LinearLayout group(LinearLayout parent) {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        parent.addView(group);
        return group;
    }

    private void refreshLayoutOptions() {
        boolean status = "status".equals(AppPreferences.get(this)
                .getString(AppPreferences.KEY_TOP_LYRIC_PLACEMENT, "legacy"));
        String rows = AppPreferences.get(this).getString(AppPreferences.KEY_TOP_LYRIC_ROWS, "double");
        rowMode.setVisibility(status ? View.GONE : View.VISIBLE);
        nextLine.setVisibility(TopLyricLayout.secondRow(rows, status, true) ? View.VISIBLE : View.GONE);
        blurNote.setVisibility("blur".equals(AppPreferences.topLyricBackground(this)) ? View.VISIBLE : View.GONE);
    }

    private void updatePreview() {
        if (previewPanel != null) previewPanel.reloadStyle();
    }

    private LinearLayout card(String title) {
        return SettingsStyleHelper.createCard(this, title);
    }

    private void addCard(LinearLayout root, LinearLayout card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(14);
        root.addView(card, params);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String format(int value, String suffix) {
        return (value > 0 && " dp".equals(suffix) ? "+" : "") + value + suffix;
    }

}
