package com.zuoqirun.lyricscompanion;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.shape.MaterialShapeDrawable;

/** A focused parameter page for exactly one overlay display. */
@SuppressLint("SetTextI18n")
public final class DisplaySettingsActivity extends AppCompatActivity implements DisplaySlotHost {
    static final String EXTRA_SECONDARY = "secondary";
    /** SAF picker for the hand-picked artist portrait; any value works. */
    private static final int REQUEST_BACKGROUND = 0x51A2;
    private static final int REQUEST_GALLERY = 0x51A3;
    private static final int REQUEST_USER_PORTRAIT = 0x51A1;

    private boolean secondary;
    /** Which screen this page edits: 0 = 主屏, 1 = 副屏, 2+ = an extra screen. */
    private int displaySlot;
    private PanelPreview preview;
    private SettingsNavigator navigation;
    private boolean returningFromDetails;
    /** Artist owning the portrait picker result; survives the picker leaving the activity. */
    private String portraitArtist = "";

    @Override public SharedPreferences displaySlotPreferences() {
        return DisplaySlotContext.preferencesFor(this, displaySlot);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        secondary = getIntent().getBooleanExtra(EXTRA_SECONDARY, false);
        displaySlot = DisplaySlotContext.slotFrom(getIntent(), secondary);
        secondary = displaySlot > DisplaySlotRegistry.MAIN_SLOT;

        String currentStyle = AppPreferences.overlayStyle(this, secondary);
        navigation = new SettingsNavigator(this, "外观编辑",
                DisplaySlotRegistry.slotLabel(this, displaySlot) + " · " + styleName()
                       , currentStyle, new SettingsValues(this, secondary));
        navigation.toolbar.getMenu().add("更多").setOnMenuItemClickListener(item -> {
            new MaterialAlertDialogBuilder(this).setTitle("更多操作")
                    .setItems(new String[]{"复制外观到其它屏幕 / 样式", "样式库"}, (dialog, which) -> {
                        if (which == 0) SettingsCopyDialog.show(this, displaySlot, secondary);
                        else AppearancePresets.show(this, secondary, targetScreenSizeDp(), this::recreate);
                    })
                    .show();
            return true;
        });
        LinearLayout common = card("⚡ 快速调节");
        preview = new PanelPreview(this, secondary);
        navigation.attachPreview(preview);
        LinearLayout timing = card("⏱ 时间校正");
        LinearLayout panel = card("📝 文字与排版");
        LinearLayout motion = card("✨ 动效");
        LinearLayout position = card("🎮 位置与交互");

        String selectedStyle = AppPreferences.overlayStyle(this, secondary);
        boolean foliaStyle = FoliaModeCatalog.isStyle(selectedStyle);
        if ("default".equals(selectedStyle) || "pure".equals(selectedStyle)) {
            addToggle(panel, "显示歌手名", "show_artist", AppPreferences.displayBoolean(this, secondary, "show_artist", false));
        }
        if ("amll".equals(selectedStyle)) {
            addToggle(motion, "相邻行淡化", "amll_fade", AppPreferences.displayBoolean(this, secondary, "amll_fade", true));
            addToggle(motion, "相邻行模糊", "amll_blur", AppPreferences.displayBoolean(this, secondary, "amll_blur", true));
            addToggle(motion, "边缘渐隐", "amll_edge", AppPreferences.displayBoolean(this, secondary, "amll_edge", true));
        }
        boolean originalFolia = FoliaModeCatalog.isOriginalStyle(selectedStyle);
        if (foliaStyle) addHelp(motion, text("Folia 使用效果自带的辉光与动画，不应用通用歌词特效。"
                + "低配车机模式会关闭辉光和模糊；需要发光时可关闭低配模式并选择带辉光的 Folia 效果。", 12, 0xFF8392A8, false));
        Point screenDp = targetScreenSizeDp();
        int maximumWidth = Math.max(AppPreferences.minimumPanelWidthDp(this, secondary), screenDp.x);
        int maximumHeight = Math.max(AppPreferences.minimumPanelHeightDp(this, secondary), screenDp.y);
        addSeek(common, "悬浮窗宽度", AppPreferences.panelWidthKey(selectedStyle), AppPreferences.minimumPanelWidthDp(this, secondary),
                maximumWidth,
                AppPreferences.panelWidthDp(this, secondary), " dp",
                value -> AppPreferences.setPanelWidthDp(this, secondary, value));
        addSeek(common, "悬浮窗高度", AppPreferences.panelHeightKey(selectedStyle), AppPreferences.minimumPanelHeightDp(this, secondary),
                maximumHeight,
                AppPreferences.panelHeightDp(this, secondary), " dp",
                value -> AppPreferences.setPanelHeightDp(this, secondary, value));
        // 「允许移出屏幕边缘」（issue #49）：默认关，开启后可以贴到真正的屏幕边。
        addToggle(position, "允许面板移出屏幕边缘", AppPreferences.KEY_OVERLAY_ALLOW_OFFSCREEN,
                AppPreferences.overlayAllowOffscreen(this, secondary), null);
        addSeek(position, "可移出屏幕的比例", AppPreferences.KEY_OVERLAY_OFFSCREEN_PERCENT, 0, OverlayDragMath.PERCENT_LIMIT,
                AppPreferences.overlayOffscreenPercent(this, secondary), "%",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_OVERLAY_OFFSCREEN_PERCENT, value));
        for (String[] edge : new String[][]{{"左侧", AppPreferences.KEY_OVERLAY_SAFE_LEFT},
                {"右侧", AppPreferences.KEY_OVERLAY_SAFE_RIGHT}, {"顶部", AppPreferences.KEY_OVERLAY_SAFE_TOP},
                {"底部", AppPreferences.KEY_OVERLAY_SAFE_BOTTOM}}) {
            addSeek(position, edge[0] + "安全边距", edge[1], 0, 200,
                    AppPreferences.displayInt(this, secondary, edge[1], 0), " dp",
                    value -> AppPreferences.putDisplayInt(this, secondary, edge[1], value));
        }
        addHelp(position, text("按屏幕保存，仅影响悬浮窗。设置了安全边距的一侧优先避让系统栏；"
                + "空间不足时会缩小窗口可用区域。全屏页面不受影响。", 12, 0xFF8392A8, false));
        if (secondary) addChoice(position, "悬浮窗旋转", AppPreferences.KEY_OVERLAY_ROTATION,
                new String[]{"不旋转（默认）", "180°（HUD 倒置校正）"}, new String[]{"0", "180"},
                AppPreferences.displayString(this, secondary, AppPreferences.KEY_OVERLAY_ROTATION, "0"),
                value -> AppPreferences.putDisplayString(this, secondary, AppPreferences.KEY_OVERLAY_ROTATION, value));
        for (int memory = 1; memory <= 2; memory++) {
            final int target = memory;
            MaterialButton savePosition = new MaterialButton(this);
            savePosition.setText("保存位置、宽度和字号到记忆 " + memory);
            savePosition.setOnClickListener(v -> {
                Point size = targetScreenSizeDp();
                Display screen = targetDisplay();
                float density = (screen == null ? this : createDisplayContext(screen))
                        .getResources().getDisplayMetrics().density;
                int x = secondary ? Math.max(0, Math.round((size.x - AppPreferences.panelWidthDp(this, true))
                        * density / 2)) : dp(18);
                int y = secondary ? Math.round(size.y * density * .10f) : dp(100);
                AppPreferences.savePositionMemory(this, secondary, target, x, y, size.x >= size.y);
                SafeToast.show(this, "已保存记忆 " + target, Toast.LENGTH_SHORT);
            });
            position.addView(savePosition, new LinearLayout.LayoutParams(-1, -2));
            MaterialButton recallPosition = new MaterialButton(this);
            recallPosition.setText("切换到记忆 " + memory);
            recallPosition.setOnClickListener(v -> {
                Point size = targetScreenSizeDp();
                boolean restored = AppPreferences.restorePositionMemory(this, secondary, target, size.x >= size.y, size.x);
                SafeToast.show(this, restored ? "已切换到记忆 " + target
                        : "此记忆尚未保存，请先摆好位置并保存", Toast.LENGTH_SHORT);
                if (restored) recreate();
            });
            position.addView(recallPosition, new LinearLayout.LayoutParams(-1, -2));
        }
        addSeek(common, "字号", AppPreferences.KEY_TEXT_SCALE, 75, 220,
                AppPreferences.displayInt(this, secondary, AppPreferences.KEY_TEXT_SCALE, 100), "%",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_TEXT_SCALE, value));
        addSeek(common, "背景不透明度", AppPreferences.KEY_OPACITY, 0, 100,
                AppPreferences.displayInt(this, secondary, AppPreferences.KEY_OPACITY, 88), "%",
                value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_OPACITY, value));
        addCard(common, SettingsCatalog.Category.COMMON);
        if (!foliaStyle) {
            addSeek(panel, "歌名与歌手字号", AppPreferences.KEY_TITLE_SCALE, 60, 180,
                    AppPreferences.titleScale(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_TITLE_SCALE, value));
            // 歌手字号（issue #63）：0% = 跟随各样式原本比例，100% = 与歌名同号。
            addSeek(panel, "歌手字号（0 = 跟随样式）", AppPreferences.KEY_ARTIST_SCALE, 0, MetadataTypeScaleMath.MAX_PERCENT,
                    Math.max(0, AppPreferences.artistScale(this, secondary)), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_ARTIST_SCALE,
                            value <= 0 ? MetadataTypeScaleMath.UNSET : value));
            addSeek(panel, "下一句字号", AppPreferences.KEY_NEXT_LYRIC_SCALE, 45, 160,
                    AppPreferences.nextLyricScale(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_NEXT_LYRIC_SCALE, value));
            addSeek(panel, "下一句不透明度", AppPreferences.KEY_NEXT_LYRIC_OPACITY, 20, 100,
                    AppPreferences.nextLyricOpacity(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_NEXT_LYRIC_OPACITY, value));
            addSeek(panel, "上一句字号", AppPreferences.KEY_PREVIOUS_LYRIC_SCALE, 45, 160,
                    AppPreferences.previousLyricScale(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_PREVIOUS_LYRIC_SCALE, value));
            addSeek(panel, "上一句不透明度", AppPreferences.KEY_PREVIOUS_LYRIC_OPACITY, 0, 100,
                    AppPreferences.previousLyricOpacity(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_PREVIOUS_LYRIC_OPACITY, value));
            addChoice(panel, "内容垂直对齐（经典 / 纯净）", AppPreferences.KEY_CONTENT_ALIGN,
                    new String[]{"跟随样式（默认）", "顶部", "居中", "底部"},
                    new String[]{"", "top", "center", "bottom"},
                    AppPreferences.contentAlign(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_CONTENT_ALIGN, value));
            addHelp(panel, text("拖到屏幕顶端后选「顶部」，歌词才会贴到面板上沿。", 12, 0xFFD7E1EE, false));
            addChoice(panel, "歌词水平对齐（经典 / 紧凑 / 纯净 / 灵动岛）", AppPreferences.KEY_LYRIC_ALIGN,
                    new String[]{"跟随样式（默认）", "居中", "居左"},
                    new String[]{"", "center", "left"},
                    AppPreferences.lyricAlign(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_LYRIC_ALIGN, value));
            // 内容留白（issue #49）：0% = 文字尽量贴边，100% = 样式原样。
            addSeek(panel, "内容留白（0 = 贴边）", AppPreferences.KEY_CONTENT_PADDING_PERCENT, 0, ContentPaddingMath.MAX_PERCENT,
                    Math.max(0, AppPreferences.contentPaddingPercent(this, secondary)), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_CONTENT_PADDING_PERCENT,
                            value <= 0 ? 0 : value));
            // 长句显示方式（issue #47）：默认跑马灯；换行会吃掉相邻行位（顶部歌词条永远跑马灯）。
            addChoice(panel, "长句显示方式（紧凑 / 纯净）", AppPreferences.KEY_LONG_LINE_MODE,
                    new String[]{"横向跑马灯（默认）", "缩小字号", "换行", "截断并加省略号（保持字号）"},
                    new String[]{LongLineLayout.MODE_MARQUEE, LongLineLayout.MODE_SHRINK,
                            LongLineLayout.MODE_WRAP, LongLineLayout.MODE_ELLIPSIZE},
                    AppPreferences.longLineMode(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_LONG_LINE_MODE, value));
            if ("default".equals(AppPreferences.overlayStyle(this, secondary))) {
                addChoice(panel, "经典长句显示方式", AppPreferences.KEY_CLASSIC_LONG_LINE_MODE,
                        new String[]{"跟随原样（默认）", "跑马灯（不缩放）", "缩小字号", "换行"},
                        new String[]{"legacy", "marquee", "shrink", "wrap"},
                        AppPreferences.classicLongLineMode(this, secondary),
                        value -> AppPreferences.putDisplayString(this, secondary,
                                AppPreferences.KEY_CLASSIC_LONG_LINE_MODE, value));
                addToggle(panel, "经典歌名保持设定字号（长歌名跑马灯）",
                        AppPreferences.KEY_CLASSIC_KEEP_TITLE_SIZE,
                        AppPreferences.classicKeepTitleSize(this, secondary));
                addHelp(panel, text("歌名按实际字号预留高度；空间不足时请增大面板高度或减少歌词行数。",
                        12, 0xFFD7E1EE, false));
            }
            if ("island".equals(AppPreferences.overlayStyle(this, secondary))) {
                addSeek(panel, "胶囊高度上限", AppPreferences.KEY_ISLAND_MAX_HEIGHT, 72, 240,
                        AppPreferences.islandMaxHeight(this, secondary), " dp",
                        value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_ISLAND_MAX_HEIGHT, value));
                final View[][] rowDependents = new View[1][];
                MaterialSwitch automaticRows = addToggle(panel, "双行高度随下一句字号自动分配",
                        AppPreferences.KEY_ISLAND_AUTO_ROWS, AppPreferences.islandMainRowPercent(this, secondary) == 0,
                        () -> setDependentVisibility(AppPreferences.islandMainRowPercent(this, secondary) != 0,
                                rowDependents[0]));
                rowDependents[0] = addSeekRow(panel, "双行主行占比", AppPreferences.KEY_ISLAND_MAIN_ROW_PERCENT, 35, 85,
                        AppPreferences.displayInt(this, secondary, AppPreferences.KEY_ISLAND_MAIN_ROW_PERCENT, 65), "%",
                        value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_ISLAND_MAIN_ROW_PERCENT, value));
                setDependentVisibility(!automaticRows.isChecked(), rowDependents[0]);
                addChoice(panel, "胶囊第二行内容", AppPreferences.KEY_ISLAND_SECOND_ROW,
                        new String[]{"跟随原样（默认）", "歌名 / 歌手", "下一句歌词", "歌词翻译", "无"},
                        new String[]{"legacy", "title", "next", "translation", "none"},
                        AppPreferences.islandSecondRow(this, secondary),
                        value -> AppPreferences.putDisplayString(this, secondary,
                                AppPreferences.KEY_ISLAND_SECOND_ROW, value));
                addHelp(panel, text("高度受悬浮窗高度与上限共同限制；双行按行高分配，字号在行高内缩放。关闭自动分配后主行占比可设 35–85%；矮于 56dp 或过窄时退回单行。",
                        12, 0xFFD7E1EE, false));
            }
            addToggle(motion, "歌词切句动画（实时 / 时间轴）", AppPreferences.KEY_LIVE_LYRIC_ANIMATION,
                    AppPreferences.liveLyricAnimation(this, secondary));
            addSeek(motion, "歌词切句过渡时长", AppPreferences.KEY_LIVE_LYRIC_ANIMATION_DURATION, 0, 800,
                    AppPreferences.liveLyricAnimationDuration(this, secondary), " ms",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_LIVE_LYRIC_ANIMATION_DURATION, value));
            addHelp(motion, text("播放器实时歌词与带时间轴歌词均在换句时淡入并上移，可与平滑滚动叠加；不估算逐字时长，默认关闭，顶部歌词条不受影响。",
                    12, 0xFFD7E1EE, false));
            // 粒子量 and 逐字歌词及时擦除 belong to the dissolve: they are only offered while it is
            // switched on, and go away with it. The holder exists because the master toggle is built
            // before the rows it controls.
            final View[][] dependents = new View[1][];
            MaterialSwitch dissolve = addToggle(motion, "本句结束粒子消散",
                    AppPreferences.KEY_PREVIOUS_LYRIC_PARTICLES,
                    AppPreferences.previousLyricParticles(this, secondary),
                    () -> setDependentVisibility(
                            AppPreferences.previousLyricParticles(this, secondary), dependents[0]));
            View[] amountRow = addSeekRow(motion, "粒子量", AppPreferences.KEY_PARTICLE_AMOUNT, 20, 300,
                    AppPreferences.particleAmountPercent(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_PARTICLE_AMOUNT, value));
            MaterialSwitch wordErase = addToggle(motion, "逐字歌词及时擦除",
                    AppPreferences.KEY_WORD_DISSOLVE,
                    AppPreferences.wordDissolve(this, secondary), null);
            dependents[0] = new View[] { amountRow[0], amountRow[1], wordErase };
            setDependentVisibility(dissolve.isChecked(), dependents[0]);
            addToggle(panel, "显示播放器与歌词来源状态行", AppPreferences.KEY_SHOW_PLAYER_STATUS,
                    AppPreferences.showPlayerStatus(this, secondary));
            addToggle(panel, "显示进度条", AppPreferences.KEY_SHOW_PROGRESS,
                    AppPreferences.showProgress(this, secondary));
            String translationStyle = AppPreferences.overlayStyle(this, secondary);
            if ("default".equals(translationStyle) || "amll".equals(translationStyle)
                    || "pip".equals(translationStyle)) {
                addToggle(panel, "显示歌词翻译", AppPreferences.KEY_REFINED_SHOW_TRANSLATION,
                        AppPreferences.refinedShowTranslation(this, secondary));
            }
            addToggle(panel, "平滑滚动换句", AppPreferences.KEY_SMOOTH_LYRIC_SCROLL,
                    AppPreferences.smoothLyricScroll(this, secondary));
            addToggle(panel, "尾部拖长音重音", AppPreferences.KEY_TRAILING_ACCENT,
                    AppPreferences.trailingAccent(this, secondary));
        }
        if (foliaStyle) addToggle(panel, "显示进度条", AppPreferences.KEY_SHOW_PROGRESS,
                AppPreferences.showProgress(this, secondary));
        boolean extra = displaySlot >= DisplaySlotRegistry.FIRST_EXTRA_SLOT;
        addChoice(position, "位置锁定与触摸穿透", AppPreferences.KEY_OVERLAY_POSITION_LOCKED,
                extra ? new String[]{"自由拖动", "只锁位置，保留点击"}
                        : new String[]{"自由拖动", "只锁位置，保留点击", "穿透，保留播放按键", "完全穿透"},
                extra ? new String[]{"free", "fixed"} : new String[]{"free", "fixed", "controls", "through"},
                extra && AppPreferences.dragLocked(this, true) ? "fixed" : AppPreferences.interaction(this, secondary),
                mode -> AppPreferences.setInteraction(this, secondary, mode));
        if (!extra) addHelp(position, text("穿透时点两次右上角 × 即可解锁。Android 12 起穿透会让歌词略暗。",
                12, 0xFF8392A8, false));
        if (!foliaStyle) {
            if (SettingsCatalog.unsupportedReason(AppPreferences.KEY_STYLE_LYRIC_LINES, selectedStyle).isEmpty()) {
                addSeek(panel, "歌词显示行数", AppPreferences.KEY_STYLE_LYRIC_LINES, 1, 7,
                        AppPreferences.displayInt(this, secondary, AppPreferences.KEY_STYLE_LYRIC_LINES, 3), " 行",
                        value -> AppPreferences.putDisplayInt(this, secondary,
                                AppPreferences.KEY_STYLE_LYRIC_LINES, value));
            }
            // 当前句行位（issue #155）：默认居中；行数不足时按可用的行位自动退化。
            if (SettingsCatalog.unsupportedReason(AppPreferences.KEY_LYRIC_ANCHOR,
                    selectedStyle).isEmpty()) {
                addChoice(panel, "当前句行位", AppPreferences.KEY_LYRIC_ANCHOR,
                        new String[]{"居中（默认）", "第二行", "顶部"},
                        new String[]{"", "second", "top"},
                        AppPreferences.lyricAnchor(this, secondary),
                        value -> AppPreferences.setLyricAnchor(this, secondary, value));
                addHelp(panel, text("只改变当前句落在第几行，整块歌词仍按「内容垂直对齐」定位；"
                        + "歌词显示行数为 1 时看不到区别。", 12, 0xFF8392A8, false));
            }
            // 行间距（issue #138）：百分比只拉开相邻歌词行，字号仍按面板高度收缩。
            if (SettingsCatalog.unsupportedReason(AppPreferences.KEY_LYRIC_LINE_SPACING,
                    selectedStyle).isEmpty()) {
                addSeek(panel, "歌词行间距", AppPreferences.KEY_LYRIC_LINE_SPACING, 80, 200,
                        AppPreferences.lyricLineSpacing(this, secondary), "%",
                        value -> AppPreferences.setLyricLineSpacing(this, secondary, value));
                addHelp(panel, text("100% 为当前版面；只作用在相邻歌词行之间，歌名与翻译不跟着动。"
                        + "调大到放不下时会收住行距，不会偷偷缩小字号。", 12, 0xFF8392A8, false));
            }
            // 「文字效果」现在是通用外观项（issue #59）：Refined 之外也能选。
            addChoice(motion, "文字效果（当前样式）", AppPreferences.KEY_REFINED_TEXT_EFFECT,
                    new String[]{"无（各样式原样）", "文字阴影", "文字辉光"},
                    new String[]{"none", "shadow", "glow"},
                    AppPreferences.refinedTextEffect(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_REFINED_TEXT_EFFECT, value));
            LinearLayout effectParameters = new LinearLayout(this);
            effectParameters.setOrientation(LinearLayout.VERTICAL);
            LinearLayout effectMotion = new LinearLayout(this);
            effectMotion.setOrientation(LinearLayout.VERTICAL);
            LinearLayout effectSpeed = new LinearLayout(this);
            effectSpeed.setOrientation(LinearLayout.VERTICAL);
            String initialEffect = LyricEffectRules.normalize(AppPreferences.displayString(
                    this, secondary, AppPreferences.KEY_LYRIC_EFFECT, "none"));
            addChoice(motion, "歌词特效", AppPreferences.KEY_LYRIC_EFFECT, LyricEffectCatalog.labels(), LyricEffectCatalog.values(),
                    initialEffect, value -> {
                        AppPreferences.putDisplayString(this, secondary, AppPreferences.KEY_LYRIC_EFFECT, value);
                        effectParameters.setVisibility("none".equals(value) ? View.GONE : View.VISIBLE);
                        effectMotion.setVisibility(LyricEffectCatalog.find(value).animated ? View.VISIBLE : View.GONE);
                        effectSpeed.setVisibility("karaoke".equals(value) ? View.GONE : View.VISIBLE);
                    });
            addSeek(effectParameters, "特效强度", AppPreferences.KEY_LYRIC_EFFECT_STRENGTH, 0, 100,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_STRENGTH, 50), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_STRENGTH, value));
            addSeek(effectSpeed, "特效速度", AppPreferences.KEY_LYRIC_EFFECT_SPEED, 25, 300,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_SPEED, 100), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_SPEED, value));
            effectMotion.addView(effectSpeed);
            addChoice(effectMotion, "特效帧率", AppPreferences.KEY_LYRIC_EFFECT_FPS, new String[]{"关闭动画", "24 fps", "30 fps", "60 fps"},
                    new String[]{"0", "24", "30", "60"},
                    String.valueOf(AppPreferences.displayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_FPS, 30)),
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_LYRIC_EFFECT_FPS,
                            Integer.parseInt(value)));
            effectParameters.addView(effectMotion);
            motion.addView(effectParameters);
            effectParameters.setVisibility("none".equals(initialEffect) ? View.GONE : View.VISIBLE);
            effectMotion.setVisibility(LyricEffectCatalog.find(initialEffect).animated ? View.VISIBLE : View.GONE);
            effectSpeed.setVisibility("karaoke".equals(initialEffect) ? View.GONE : View.VISIBLE);
            addHelp(motion, text("按屏幕和样式独立保存。卡拉 OK 无逐字数据时按句长估算，停顿与长音可能有偏差；磨砂为半透明底衬，悬空为模拟纵深。镜像压缩在原行下沿，避免占用下一句。低帧率限制面板重绘；关闭动画保留镜像与磨砂静态项。", 12, 0xFF8392A8, false));
            // 无逐字时间轴时估算逐字进度（issue #21）。
            addToggle(motion, "无逐字时间轴时按本句时长估算逐字进度", AppPreferences.KEY_ESTIMATED_WORD_KARAOKE,
                    AppPreferences.estimatedWordKaraoke(this, secondary), null);
            addHelp(motion, text("普通 .lrc 按本句已播放比例逐字推进；长音与停顿会有偏差，默认关闭。", 12, 0xFFD7E1EE, false));
        }
        // 「正在匹配歌词」的呈现方式（issue #45）。
        final View[][] matchingDependents = new View[1][];
        addLabelEditor(motion, "等待播放", "label_waiting", "等待播放");
        addLabelEditor(motion, "匹配中", "label_matching", "正在匹配歌词…");
        addLabelEditor(motion, "未找到歌词", "label_missing", "暂无匹配歌词");
        addToggle(motion, "未找到歌词时隐藏占位文字", AppPreferences.KEY_HIDE_NO_LYRIC_PLACEHOLDER,
                AppPreferences.hideNoLyricPlaceholder(this, secondary));
        MaterialSwitch matching = addToggle(motion, "匹配歌词时显示动画",
                AppPreferences.KEY_MATCHING_ANIMATION,
                AppPreferences.matchingAnimation(this, secondary),
                () -> setDependentVisibility(
                        AppPreferences.matchingAnimation(this, secondary), matchingDependents[0]));
        addToggle(motion, "匹配期间歌词区留白", AppPreferences.KEY_HIDE_MATCHING_PLACEHOLDER,
                AppPreferences.hideMatchingPlaceholder(this, secondary));
        addHelp(motion, text("匹配期间隐藏歌词占位文字和匹配小点，保持原有版面；匹配成功后恢复歌词。", 12, 0xFF8392A8, false));
        View[] matchingDelayRow = addSeekRow(motion, "匹配超过多久才显示动画", AppPreferences.KEY_MATCHING_ANIMATION_DELAY, 0, 10,
                AppPreferences.matchingAnimationDelayMs(this, secondary) / 1_000, " 秒",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_MATCHING_ANIMATION_DELAY, value * 1_000));
        matchingDependents[0] = new View[] { matchingDelayRow[0], matchingDelayRow[1] };
        setDependentVisibility(matching.isChecked(), matchingDependents[0]);
        addHelp(motion, text("匹配期间面板底部显示发散小点；默认超过 3 秒才出现，动画约 30 fps。",
                12, 0xFFD7E1EE, false));
        // 等待/间奏时保留上一句（issue #147）：默认关，保持现在的 ♪ · · · 占位。
        if (SettingsCatalog.unsupportedReason(AppPreferences.KEY_HOLD_PREVIOUS_LYRIC,
                selectedStyle).isEmpty()) {
            addToggle(motion, "间奏时保留上一句", AppPreferences.KEY_HOLD_PREVIOUS_LYRIC,
                    AppPreferences.holdPreviousLyric(this, secondary), null);
            addHelp(motion, text("开启后间奏不再显示「♪ · · ·」，而是把间奏前的最后一句歌词暗一档保留；"
                    + "等待播放与匹配中的占位行为不变。", 12, 0xFFD7E1EE, false));
        }
        if ("pure".equals(AppPreferences.overlayStyle(this, secondary))) {
            addToggle(panel, "纯净模式显示歌名", AppPreferences.KEY_PURE_SHOW_TITLE,
                    AppPreferences.pureShowTitle(this, secondary));
            addToggle(panel, "纯净歌词显示翻译", AppPreferences.KEY_PURE_SHOW_TRANSLATION,
                    AppPreferences.pureShowTranslation(this, secondary));
        }
        addSeek(timing, "歌词时间校正", AppPreferences.KEY_LYRIC_OFFSET, -5000, 5000,
                AppPreferences.displayInt(this, secondary, AppPreferences.KEY_LYRIC_OFFSET, 0), " ms",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_LYRIC_OFFSET, value));
        addCard(timing, SettingsCatalog.Category.MAINTENANCE);
        addCard(panel, SettingsCatalog.Category.TEXT);
        addCard(motion, SettingsCatalog.Category.EFFECTS);
        addCard(position, SettingsCatalog.Category.INTERACTION);

        LinearLayout spectrum = card("✨ 律动与频谱");
        addToggle(spectrum, foliaStyle ? "跟随真实频谱" : "在当前歌词模式显示律动", AppPreferences.KEY_SPECTRUM_ENABLED,
                AppPreferences.spectrumEnabled(this, secondary));
        if (!foliaStyle) {
            addToggle(spectrum, "使用真实音频频谱（关闭为虚拟律动）",
                    AppPreferences.KEY_COMPACT_USE_REAL_SPECTRUM,
                    AppPreferences.compactUseRealSpectrum(this, secondary));
            addChoice(spectrum, "频谱样式", AppPreferences.KEY_SPECTRUM_STYLE,
                    new String[]{"经典柱状", "中心镜像", "胶囊律动", "点阵跳动", "连续波形"},
                    new String[]{"bars", "mirror", "capsule", "dots", "wave"},
                    AppPreferences.spectrumStyle(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_SPECTRUM_STYLE, value));
            addChoice(spectrum, "频谱颜色", AppPreferences.KEY_SPECTRUM_COLOR_MODE,
                    new String[]{"跟随歌词", "自定义单色", "HSL 彩虹", "跟随封面"},
                    new String[]{"lyric", "custom", "rainbow", "artwork"},
                    AppPreferences.spectrumColorMode(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_SPECTRUM_COLOR_MODE, value));
            // 段数与柱宽（issue #191）：真实采集仍是 32 段，这里只改画出来的柱数/柱宽。
            addChoice(spectrum, "频谱段数", AppPreferences.KEY_SPECTRUM_BANDS,
                    new String[]{"16 段", "24 段", "32 段（默认）", "48 段", "64 段"},
                    new String[]{"16", "24", "32", "48", "64"},
                    String.valueOf(AppPreferences.spectrumBands(this, secondary)),
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_SPECTRUM_BANDS,
                            AppPreferences.clampSpectrumBands(parseIntOrZero(value))));
            addSeek(spectrum, "柱宽", AppPreferences.KEY_SPECTRUM_BAR_WIDTH, 20, 100,
                    AppPreferences.spectrumBarWidthPercent(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_SPECTRUM_BAR_WIDTH,
                            AppPreferences.clampSpectrumBarWidth(value)));
            // 律动/频谱条的大小（issue #57）：0% = 沿用原来的 14–42dp / 面板高 15%。
            addSeek(spectrum, "律动高度（0 = 跟随样式）", AppPreferences.KEY_SPECTRUM_HEIGHT_PERCENT, 0, SpectrumLayoutMath.MAX_HEIGHT_PERCENT,
                    Math.max(0, AppPreferences.spectrumHeightPercent(this, secondary)), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_SPECTRUM_HEIGHT_PERCENT,
                            value <= 0 ? SpectrumLayoutMath.UNSET : value));
            addSeek(spectrum, "律动与底边留白", AppPreferences.KEY_SPECTRUM_GAP_DP, 0, SpectrumLayoutMath.MAX_GAP_DP,
                    AppPreferences.spectrumGapDp(this, secondary), " dp",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_SPECTRUM_GAP_DP, value));
        }
        if (foliaStyle) {
            addToggle(spectrum, "启用真实音频采集", AppPreferences.KEY_COMPACT_USE_REAL_SPECTRUM,
                    AppPreferences.compactUseRealSpectrum(this, secondary));
            spectrum.addView(text(originalFolia
                    ? "把真实音频频谱传入原版场景。需要在权限设置中授权录音，且 ROM 提供输出频谱；无信号时不生成虚拟节拍。"
                    : "回环与心象使用真实低频驱动。需要在权限设置中授权录音，且 ROM 提供输出频谱；无信号时保留原轨道，不生成虚拟节拍。",
                    12, 0xFF8392A8, false));
        }
        addCard(spectrum, SettingsCatalog.Category.EFFECTS);

        if ("island".equals(selectedStyle)) {
            addToggle(position, secondary ? "允许灵动岛显示播放按钮（需开启副屏播放控制）" : "灵动岛显示播放按钮",
                    AppPreferences.KEY_ISLAND_CONTROLS,
                    AppPreferences.displayBoolean(this, secondary, AppPreferences.KEY_ISLAND_CONTROLS, true));
        }
        if (!secondary) {
            LinearLayout controls = card("播放控制与全屏按钮");
            addSeek(controls, "播放按钮大小", AppPreferences.KEY_PLAYBACK_CONTROL_SCALE, 20, 160,
                    AppPreferences.playbackControlScale(this), "%",
                    value -> AppPreferences.get(this).edit()
                            .putInt(AppPreferences.KEY_PLAYBACK_CONTROL_SCALE, value).apply());
            // 按钮间距（issue #194）：原来恒为半径的 2.45–3.1 倍，车机上容易误触。
            addSeek(controls, "播放按钮间距", AppPreferences.KEY_PLAYBACK_CONTROL_SPACING, 60, 180,
                    AppPreferences.playbackControlSpacing(this), "%",
                    value -> AppPreferences.get(this).edit()
                            .putInt(AppPreferences.KEY_PLAYBACK_CONTROL_SPACING, value).apply());
            addSeek(controls, "播放按钮水平位置", AppPreferences.KEY_PLAYBACK_CONTROL_X, -AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.playbackControlX(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_PLAYBACK_CONTROL_X, value));
            addSeek(controls, "播放按钮垂直位置", AppPreferences.KEY_PLAYBACK_CONTROL_Y, -AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.playbackControlY(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_PLAYBACK_CONTROL_Y, value));
            addChoice(controls, "全屏右上角关闭按钮", AppPreferences.KEY_FULLSCREEN_CLOSE_MODE,
                    new String[]{"自动弱化", "始终显示"},
                    new String[]{"fade", "always"},
                    AppPreferences.fullscreenCloseMode(this),
                    value -> AppPreferences.get(this).edit()
                            .putString(AppPreferences.KEY_FULLSCREEN_CLOSE_MODE, value).apply());
            addChoice(controls, "锁定 / 穿透时右上角解锁叉", AppPreferences.KEY_OVERLAY_CLOSE_MODE,
                    new String[]{"弱化显示", "始终显示", "自动弱化（2 秒）"},
                    new String[]{"fade", "always", "auto_fade"},
                    AppPreferences.overlayCloseMode(this),
                    value -> AppPreferences.get(this).edit()
                            .putString(AppPreferences.KEY_OVERLAY_CLOSE_MODE, value).apply());
            addHelp(controls, text("解锁叉仅在对应屏幕开启锁定位置或触摸穿透时出现；点击用于解除锁定 / 穿透。"
                    + "「始终显示」也遵循此条件，关闭悬浮窗请使用主屏显示开关。显示方式对所有屏幕生效。",
                    12, 0xFFD7E1EE, false));
            addCard(controls, SettingsCatalog.Category.INTERACTION);
        } else {
            LinearLayout controls = card("副屏播放控制");
            addToggle(controls, "显示上一首 / 播放暂停 / 下一首按钮",
                    AppPreferences.KEY_SECONDARY_PLAYBACK_CONTROLS,
                    AppPreferences.displayBoolean(this, true, AppPreferences.KEY_SECONDARY_PLAYBACK_CONTROLS, false));
            // 副屏可以只留一两个键，不必去主屏关掉再两屏一起变（issue #72 / #30）。
            addToggle(controls, "上一首", AppPreferences.KEY_SHOW_PREVIOUS_BUTTON,
                    AppPreferences.showPreviousButton(this, true));
            addToggle(controls, "播放 / 暂停", AppPreferences.KEY_SHOW_PLAY_PAUSE_BUTTON,
                    AppPreferences.showPlayPauseButton(this, true));
            addToggle(controls, "下一首", AppPreferences.KEY_SHOW_NEXT_BUTTON,
                    AppPreferences.showNextButton(this, true));
            // 副屏自己的位置/大小（issue #73）：以前副屏只能跟着主屏的偏移走。
            addSeek(controls, "播放按钮大小", AppPreferences.KEY_PLAYBACK_CONTROL_SCALE, 20, 160,
                    AppPreferences.playbackControlScale(this), "%",
                    value -> AppPreferences.get(this).edit()
                            .putInt(AppPreferences.KEY_PLAYBACK_CONTROL_SCALE, value).apply());
            addSeek(controls, "播放按钮间距", AppPreferences.KEY_PLAYBACK_CONTROL_SPACING, 60, 180,
                    AppPreferences.playbackControlSpacing(this), "%",
                    value -> AppPreferences.get(this).edit()
                            .putInt(AppPreferences.KEY_PLAYBACK_CONTROL_SPACING, value).apply());
            addSeek(controls, "播放按钮水平位置", AppPreferences.KEY_PLAYBACK_CONTROL_X, -AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.playbackControlX(this, true), "%",
                    value -> AppPreferences.putDisplayInt(this, true,
                            AppPreferences.KEY_PLAYBACK_CONTROL_X, value));
            addSeek(controls, "播放按钮垂直位置", AppPreferences.KEY_PLAYBACK_CONTROL_Y, -AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.PLAYBACK_CONTROL_OFFSET_LIMIT,
                    AppPreferences.playbackControlY(this, true), "%",
                    value -> AppPreferences.putDisplayInt(this, true,
                            AppPreferences.KEY_PLAYBACK_CONTROL_Y, value));
            addCard(controls, SettingsCatalog.Category.INTERACTION);
        }

        // 残留会话（issue #204）：车机蓝牙或原厂播放器只给一次会话、之后不再更新进度时，
        // 面板会永远停在上一个播放器的歌词上。
        if (!secondary) {
            LinearLayout session = card("播放会话");
            addSeek(session, "无进度超过此时长后回到「等待音乐」",
                    AppPreferences.KEY_STALE_SESSION_SECONDS, 0,
                    SessionFreshnessRules.MAX_TIMEOUT_SECONDS,
                    AppPreferences.staleSessionSeconds(this), " 秒",
                    value -> AppPreferences.get(this).edit()
                            .putInt(AppPreferences.KEY_STALE_SESSION_SECONDS,
                                    SessionFreshnessRules.clampTimeoutSeconds(value)).apply());
            addHelp(session, text("车机蓝牙或原厂播放器只上报一次会话、之后不再更新进度时，面板回到「等待音乐」，"
                    + "不会一直显示上一个播放器的歌词。0 秒表示关闭该判定；每次判定都会写入诊断日志，"
                    + "随反馈的诊断快照一起上传。",
                    12, 0xFFD7E1EE, false));
            addCard(session, SettingsCatalog.Category.INTERACTION);
        }

        LinearLayout playbackFade = card("播放按钮自动淡化（所有屏幕）");
        MaterialSwitch fadeToggle = new MaterialSwitch(this);
        fadeToggle.setText("闲置数秒后淡化播放按钮");
        fadeToggle.setTextColor(Color.WHITE);
        fadeToggle.setChecked(AppPreferences.get(this).getBoolean(AppPreferences.KEY_PLAYBACK_FADE, false));
        fadeToggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_PLAYBACK_FADE, checked).apply();
            changed();
        });
        LinearLayout fadeRow = navigation.row(playbackFade, AppPreferences.KEY_PLAYBACK_FADE,
                "闲置数秒后淡化播放按钮");
        fadeRow.addView(fadeToggle);
        navigation.scopeNote(fadeRow, AppPreferences.KEY_PLAYBACK_FADE);
        addSeek(playbackFade, "淡化等待时间", AppPreferences.KEY_PLAYBACK_FADE_SECONDS, 1, 30,
                AppPreferences.get(this).getInt(AppPreferences.KEY_PLAYBACK_FADE_SECONDS, 3), " 秒",
                value -> AppPreferences.get(this).edit().putInt(AppPreferences.KEY_PLAYBACK_FADE_SECONDS, value).apply());
        playbackFade.addView(text("主屏、副屏、追加屏与全屏共用此选项。淡化至 20% 后仍可点击，触摸或鼠标悬浮时恢复。", 12, 0xFF8392A8, false));
        addCard(playbackFade, SettingsCatalog.Category.INTERACTION);

        LinearLayout sourceCorrection = card("按播放器校正");
        addSourceCorrection(sourceCorrection);
        addCard(sourceCorrection, SettingsCatalog.Category.MAINTENANCE);

        LinearLayout trackCorrection = card("当前歌曲校正");
        addTrackCorrection(trackCorrection);
        addCard(trackCorrection, SettingsCatalog.Category.MAINTENANCE);

        LinearLayout matchRules = card("匹配规则与规则市场");
        matchRules.addView(text("内置清洗规则会优先参与匹配；市场规则与个人规则可在这里编辑、启用，"
                + "也可以提交到规则市场审核。规则只影响用来匹配的歌名/歌手，不修改播放器显示的原始信息。",
                12, 0xFF8392A8, false));
        MaterialButton openMatchEditor = new MaterialButton(this);
        openMatchEditor.setText("打开匹配规则编辑器");
        openMatchEditor.setTextSize(13f);
        openMatchEditor.setTextColor(0xFFF1F5FA);
        openMatchEditor.setAllCaps(false);
        openMatchEditor.setCornerRadius(dp(15));
        openMatchEditor.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFF25364D));
        openMatchEditor.setOnClickListener(v ->
                startActivity(new Intent(this, MatchRuleEditorActivity.class)));
        LinearLayout.LayoutParams openMatchEditorParams = new LinearLayout.LayoutParams(-1, dp(48));
        openMatchEditorParams.topMargin = dp(10);
        matchRules.addView(openMatchEditor, openMatchEditorParams);
        MaterialButton openMatchMarket = new MaterialButton(this);
        openMatchMarket.setText("打开规则市场");
        openMatchMarket.setTextSize(13f);
        openMatchMarket.setTextColor(0xFFF1F5FA);
        openMatchMarket.setAllCaps(false);
        openMatchMarket.setCornerRadius(dp(15));
        openMatchMarket.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFF25364D));
        openMatchMarket.setOnClickListener(v ->
                startActivity(new Intent(this, MatchMarketActivity.class)));
        LinearLayout.LayoutParams openMatchMarketParams = new LinearLayout.LayoutParams(-1, dp(48));
        openMatchMarketParams.topMargin = dp(10);
        matchRules.addView(openMatchMarket, openMatchMarketParams);
        MaterialButton openMatchDiagnostics = new MaterialButton(this);
        openMatchDiagnostics.setText("查看匹配诊断");
        openMatchDiagnostics.setTextSize(13f);
        openMatchDiagnostics.setTextColor(0xFFF1F5FA);
        openMatchDiagnostics.setAllCaps(false);
        openMatchDiagnostics.setCornerRadius(dp(15));
        openMatchDiagnostics.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFF25364D));
        openMatchDiagnostics.setOnClickListener(v ->
                startActivity(new Intent(this, MatchDiagnosticsActivity.class)));
        LinearLayout.LayoutParams openMatchDiagnosticsParams =
                new LinearLayout.LayoutParams(-1, dp(48));
        openMatchDiagnosticsParams.topMargin = dp(10);
        matchRules.addView(openMatchDiagnostics, openMatchDiagnosticsParams);
        addCard(matchRules, SettingsCatalog.Category.MAINTENANCE);

        LinearLayout cache = card("🗂 歌词缓存");
        addChoice(cache, "缓存保留方式", AppPreferences.KEY_LYRIC_CACHE_POLICY,
                new String[]{"保留 30 天", "永久保留", "按容量自动淘汰（默认）"},
                new String[]{"30d", "forever", "capacity"},
                AppPreferences.lyricCachePolicy(this),
                value -> AppPreferences.get(this).edit()
                        .putString(AppPreferences.KEY_LYRIC_CACHE_POLICY, value).apply());
        addSeek(cache, "容量上限（仅自动淘汰）", AppPreferences.KEY_LYRIC_CACHE_LIMIT_MB, 16, 512,
                AppPreferences.lyricCacheLimitMb(this), " MB",
                value -> AppPreferences.get(this).edit()
                        .putInt(AppPreferences.KEY_LYRIC_CACHE_LIMIT_MB, value).apply());
        cache.addView(text("缓存歌词、翻译与逐字时间轴，再次播放优先读缓存；清除后重新联网匹配（各屏共用）。", 12, 0xFFD7E1EE, false));
        // 缓存占用与清除入口（issue #20）。
        TextView cacheUsage = text(cacheUsageLabel(), 13, 0xFF6EE7F2, false);
        cacheUsage.setPadding(0, dp(10), 0, dp(6));
        cache.addView(cacheUsage);
        MaterialButton clearCache = new MaterialButton(this);
        clearCache.setText("清除歌词缓存");
        clearCache.setTextSize(13f);
        clearCache.setTextColor(0xFFF1F5FA);
        clearCache.setAllCaps(false);
        clearCache.setCornerRadius(dp(15));
        clearCache.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0xFF25364D));
        clearCache.setOnClickListener(v -> confirmClearLyricCache(cacheUsage));
        LinearLayout clearRow = navigation.row(cache, "lyric_cache_clear", "清除歌词缓存");
        clearRow.addView(clearCache, new LinearLayout.LayoutParams(-1, dp(48)));
        navigation.scopeNote(clearRow, "lyric_cache_clear");
        cache.addView(text("「按容量自动淘汰」与「保留 30 天」都带 30 天上限，「永久保留」不受影响。", 12,
                0xFFD7E1EE, false));
        addCard(cache, SettingsCatalog.Category.MAINTENANCE);

        LinearLayout artwork = card("🎨 背景与封面");
        if (!"island".equals(selectedStyle) && !foliaStyle) {
            photoActions(artwork, false);
            addChoice(artwork, "图片背景裁切", "local_photo_fit",
                    new String[]{"铺满裁切", "完整图片"}, new String[]{"fill", "contain"},
                    AppPreferences.displayString(this, secondary, "local_photo_fit", "fill"),
                    v -> AppPreferences.putDisplayString(this, secondary, "local_photo_fit", v));
            addToggle(artwork, "使用当前封面或写真铺满背景", "photo_backdrop",
                    AppPreferences.displayBoolean(this, secondary, "photo_backdrop", false));
            addHelp(artwork, text("本屏静态背景优先。可调整背景亮度与柔化，柔化设为 0 可看清原图。灵动岛和 Folia 沿用专属背景。",
                    12, 0xFFD7E1EE, false));
        }
        {
            addChoice(artwork, "封面来源", ArtistPortraitRepository.SOURCE,
                    new String[]{"播放器专辑封面（默认）", "歌手写真，取不到回落专辑封面"},
                    new String[]{"album", "portrait"},
                    AppPreferences.displayString(this, secondary, ArtistPortraitRepository.SOURCE, "album"),
                    value -> AppPreferences.putDisplayString(this, secondary, ArtistPortraitRepository.SOURCE, value));
            if (android.os.Build.VERSION.SDK_INT >= 21) photoActions(artwork, true);
            addSeek(artwork, "写真轮播间隔", ArtistPortraitRepository.INTERVAL, 5, 60,
                    AppPreferences.displayInt(this, secondary, ArtistPortraitRepository.INTERVAL, 10), " 秒",
                    value -> AppPreferences.putDisplayInt(this, secondary, ArtistPortraitRepository.INTERVAL, value));
            addChoice(artwork, "写真裁切", ArtistPortraitRepository.FIT,
                    new String[]{"完整照片，居中留白", "铺满，允许裁切"}, new String[]{"contain", "fill"},
                    AppPreferences.displayString(this, secondary, ArtistPortraitRepository.FIT, "contain"),
                    value -> AppPreferences.putDisplayString(this, secondary, ArtistPortraitRepository.FIT, value));
            addHelp(artwork, text("开启后向 Wikidata / Wikimedia Commons 查询歌手名，最多轮播 6 张公开图片；"
                    + "本地缓存 7 天、总量最多 32 MiB，弱网或身份不明确时沿用专辑封面。"
                    + "低配车机只显示首张。图片各自的作者和许可见下方来源，不适用本项目代码许可。", 12, 0xFF8392A8, false));
            String playingArtist = MusicStateStore.snapshot(0).artist.trim();
            MaterialButton uploadPortrait = new MaterialButton(this);
            uploadPortrait.setText("上传这位歌手的写真");
            uploadPortrait.setTextSize(13f);
            uploadPortrait.setTextColor(0xFFF1F5FA);
            uploadPortrait.setAllCaps(false);
            uploadPortrait.setCornerRadius(dp(15));
            uploadPortrait.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(0xFF25364D));
            uploadPortrait.setOnClickListener(v -> pickPortrait());
            LinearLayout.LayoutParams uploadPortraitParams =
                    new LinearLayout.LayoutParams(-1, dp(48));
            uploadPortraitParams.topMargin = dp(8);
            artwork.addView(uploadPortrait, uploadPortraitParams);
            addHelp(artwork, text("上传的图片按歌手名匹配（大小写、首尾空格不影响），仅在本机使用，所有屏幕共用；"
                    + "同一歌手再次上传会替换旧图，未上传时优先使用本地写真目录。", 12, 0xFF8392A8, false));
            if (!playingArtist.isEmpty() && UserPortraitStore.has(this, playingArtist)) {
                MaterialButton clearPortrait = new MaterialButton(this);
                clearPortrait.setText("清除上传的写真");
                clearPortrait.setTextSize(13f);
                clearPortrait.setTextColor(0xFFF2A6B0);
                clearPortrait.setAllCaps(false);
                clearPortrait.setCornerRadius(dp(15));
                clearPortrait.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(0xFF25364D));
                clearPortrait.setOnClickListener(v -> confirmClearPortrait(playingArtist));
                LinearLayout.LayoutParams clearPortraitParams =
                        new LinearLayout.LayoutParams(-1, dp(48));
                clearPortraitParams.topMargin = dp(8);
                artwork.addView(clearPortrait, clearPortraitParams);
            }
            MaterialButton credits = new MaterialButton(this);
            credits.setText("写真来源与许可");
            credits.setOnClickListener(v -> {
                java.util.List<ArtistPortraitRepository.Photo> cached = ArtistPortraitRepository.cachedPhotos(
                        MusicStateStore.snapshot(0).artist);
                // Uploaded pictures are the user's own; only the Wikimedia entries need attribution.
                java.util.List<ArtistPortraitRepository.Photo> photos = new java.util.ArrayList<>();
                for (ArtistPortraitRepository.Photo photo : cached) if (!photo.uploaded()) photos.add(photo);
                if (photos.isEmpty()) { SafeToast.show(this, "暂无写真来源，请开启写真并播放有歌手信息的歌曲后重试", Toast.LENGTH_LONG); return; }
                String[] labels = new String[photos.size()];
                for (int i = 0; i < labels.length; i++) labels[i] = (i + 1) + ". " + photos.get(i).credit;
                new MaterialAlertDialogBuilder(this).setTitle("作者与图片许可 · 点击查看原图页")
                        .setItems(labels, (dialog, which) -> {
                            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(photos.get(which).page))); }
                            catch (RuntimeException error) { SafeToast.show(this, photos.get(which).page, Toast.LENGTH_LONG); }
                        }).setNegativeButton("关闭", null).show();
            });
            artwork.addView(credits, new LinearLayout.LayoutParams(-1, -2));
        }
        boolean island = "island".equals(AppPreferences.overlayStyle(this, secondary));
        // issue #197：封面开关做成所有面板样式共用的一套，按屏存一份；灵动岛几何不同，单独一个。
        if ("compact".equals(selectedStyle) || "refined".equals(selectedStyle) || "amll".equals(selectedStyle)) {
            addToggle(artwork, "显示歌名与歌手", AppPreferences.KEY_SHOW_METADATA,
                    AppPreferences.showMetadata(this, secondary));
        }
        if (!island) {
            addToggle(artwork, "显示封面（所有面板样式）", AppPreferences.KEY_SHOW_COVER,
                    AppPreferences.showCover(this, secondary));
            addHelp(artwork, text("紧凑、Refined、AMLL、PiP 与自定义布局共用；关掉后歌名 / 歌手与歌词照旧，封面区域整块收起。",
                    12, 0xFFD7E1EE, false));
        }
        if (island) {
            addChoice(artwork, "胶囊背景类型", AppPreferences.KEY_ISLAND_BACKGROUND,
                    new String[]{"纯色（原样）", "封面主色", "日夜底色渐变"},
                    new String[]{"solid", "artwork", "gradient"}, AppPreferences.islandBackground(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary, AppPreferences.KEY_ISLAND_BACKGROUND, value));
            addHelp(artwork, text("三种静态背景均跟随不透明度，0 为透明；无封面时回退纯色。胶囊不使用模糊、遮罩、渐隐或星空参数，圆角为高度一半。",
                    12, 0xFFD7E1EE, false));
            addToggle(artwork, "显示封面", AppPreferences.KEY_ISLAND_SHOW_COVER,
                    AppPreferences.islandShowCover(this, secondary));
            addHelp(artwork, text("关闭后不预留圆形封面区域，文字使用胶囊完整内宽；无封面时也遵守下方隐藏设置。",
                    12, 0xFFD7E1EE, false));
        }
        // 播放器不给封面时的行为（issue #50）。
        addChoice(artwork, "播放器不给封面时", AppPreferences.KEY_COVER_MISSING_MODE,
                new String[]{"显示占位方块", "隐藏封面区域（版面内收）"},
                new String[]{"placeholder", "hide"},
                AppPreferences.coverMissingMode(this, secondary),
                value -> AppPreferences.putDisplayString(this, secondary,
                        AppPreferences.KEY_COVER_MISSING_MODE, value));
        if (!island) {
            addSeek(artwork, "封面大小", AppPreferences.KEY_STYLE_COVER_SIZE, 60, 150,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_STYLE_COVER_SIZE, 100), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STYLE_COVER_SIZE, value));
            addSeek(artwork, "封面背景柔化", AppPreferences.KEY_STYLE_BLUR, 0, 128,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_STYLE_BLUR, 128), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_STYLE_BLUR, value));
            addSeek(artwork, "封面背景遮罩", AppPreferences.KEY_STYLE_DIM, 0, 80,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_STYLE_DIM, 38), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_STYLE_DIM, value));
            // 遮罩 0 = 不压暗（issue #58）；「完全不画遮罩」档用于「遮罩调 0 还是压暗」的老样式。
            addChoice(artwork, "遮罩方式", AppPreferences.KEY_STYLE_MASK_MODE,
                    new String[]{"按样式（默认）", "不画遮罩"},
                    new String[]{ArtworkBackgroundMath.MODE_AUTO, ArtworkBackgroundMath.MODE_OFF},
                    AppPreferences.styleMaskMode(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_STYLE_MASK_MODE, value));
            addSeek(artwork, "背景亮度", AppPreferences.KEY_STYLE_BRIGHTNESS, -ArtworkBackgroundMath.MAX_BRIGHTNESS,
                    ArtworkBackgroundMath.MAX_BRIGHTNESS,
                    AppPreferences.styleBrightness(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STYLE_BRIGHTNESS, value));
            // 面板圆角（issue #37）：0 = 直角矩形，可以把面板当成一整块实心色板。
            addSeek(artwork, "面板圆角（0 = 直角）", AppPreferences.KEY_CORNER_RADIUS_PERCENT, 0, 50, displayedCornerPercent(), "%",                value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_CORNER_RADIUS_PERCENT, value));
            addHelp(artwork, text("0% 为直角；配合「背景不透明度」100% 可整块盖住后面的界面。", 12,
                    0xFFD7E1EE, false));
        }
        // 面板边缘阴影（issue #56）：0 = 关掉，滑到最右最强；滑杆最左是「各样式原样」。
        addSeek(artwork, "面板阴影", AppPreferences.KEY_PANEL_SHADOW_PERCENT, 0, PanelShadowMath.MAX_PERCENT,
                Math.max(0, AppPreferences.panelShadowPercent(this, secondary)), "%",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_PANEL_SHADOW_PERCENT,
                        value <= 0 ? PanelShadowMath.UNSET : value));
        // 圆形封面（紧凑 / AMLL，issue #22）+ 碟片旋转。
        if (!island) {
            addToggle(artwork, "圆形封面（紧凑 / AMLL）", AppPreferences.KEY_ROUND_COVER,
                    AppPreferences.roundCover(this, secondary), null);
            addHelp(artwork, text("圆形封面只对紧凑与 AMLL 生效（Refined 关掉「方形专辑封面」即圆形）。", 12,
                    0xFFD7E1EE, false));
            // 封面与歌词上下排列（issue #134）：紧凑 / AMLL 的另一种竖排挡位，默认关。
            if (SettingsCatalog.unsupportedReason(AppPreferences.KEY_COVER_STACKED,
                    selectedStyle).isEmpty()) {
                addToggle(artwork, "封面与歌词上下排列", AppPreferences.KEY_COVER_STACKED,
                        AppPreferences.coverStacked(this, secondary), null);
                addHelp(artwork, text("开启后封面在上、歌名在封面下、歌词整幅排在下面；"
                        + "竖排时会自动限制封面大小，避免把歌词挤没。", 12, 0xFFD7E1EE, false));
            }
        }
        final View[][] coverDependents = new View[1][];
        MaterialSwitch coverSpin = addToggle(artwork, "圆形封面碟片旋转",
                AppPreferences.KEY_COVER_ROTATION,
                AppPreferences.coverRotation(this, secondary),
                () -> setDependentVisibility(AppPreferences.coverRotation(this, secondary),
                        coverDependents[0]));
        View[] periodRow = addSeekRow(artwork, "转一圈的秒数", AppPreferences.KEY_COVER_ROTATION_PERIOD_SECONDS, 3, 60,
                AppPreferences.coverRotationPeriodSeconds(this, secondary), " 秒",
                value -> AppPreferences.putDisplayInt(this, secondary,
                        AppPreferences.KEY_COVER_ROTATION_PERIOD_SECONDS, value));
        coverDependents[0] = new View[] { periodRow[0], periodRow[1] };
        setDependentVisibility(coverSpin.isChecked(), coverDependents[0]);
        addHelp(artwork, text("仅对圆形封面生效：按播放进度旋转，暂停即停；旋转期间约 60 fps，费电。", 12,
                0xFFD7E1EE, false));
        if (!island) {
            // 动态星空背景 + 发光歌词（issue #59）：背景类型里的「星空」档与它的四个参数。
            addChoice(artwork, "背景类型（Refined / 紧凑）", AppPreferences.KEY_REFINED_BACKGROUND_TYPE,
                    new String[]{"流体", "模糊", "渐变", "纯色", "无", "星空 / 星尘", "封面渐隐"},
                    new String[]{"fluid", "blur", "gradient", "solid", "none", "starfield", "cover_fade"},
                    AppPreferences.refinedBackgroundType(this, secondary),
                    value -> AppPreferences.putDisplayString(this, secondary,
                            AppPreferences.KEY_REFINED_BACKGROUND_TYPE, value));
            if (foliaStyle || "refined".equals(selectedStyle) || "compact".equals(selectedStyle)) {
                addChoice(artwork, "音频可视化背景层", AudioVisualRenderer.MODE,
                        new String[]{"关闭（默认）", "多色频谱飘带", "粒子频谱"}, new String[]{"off", "ribbons", "particles"},
                        AppPreferences.displayString(this, secondary, AudioVisualRenderer.MODE, "off"),
                        value -> AppPreferences.putDisplayString(this, secondary, AudioVisualRenderer.MODE, value));
                addChoice(artwork, "可视化配色", AudioVisualRenderer.COLORS,
                        new String[]{"多彩", "跟随歌词", "跟随封面强调色", "自定义频谱颜色"},
                        new String[]{"multi", "lyric", "artwork", "custom"},
                        AppPreferences.displayString(this, secondary, AudioVisualRenderer.COLORS, "multi"),
                        value -> AppPreferences.putDisplayString(this, secondary, AudioVisualRenderer.COLORS, value));
                String[] keys = {AudioVisualRenderer.STRENGTH, AudioVisualRenderer.FPS,
                        AudioVisualRenderer.DENSITY, AudioVisualRenderer.THICKNESS};
                String[] names = {"可视化强度", "可视化帧率", "粒子密度", "可视化线宽 / 粒子尺寸"};
                int[] mins = {0, 5, 20, 1}, maxs = {100, 30, 100, 6}, defaults = {50, 24, 50, 2};
                for (int i = 0; i < keys.length; i++) {
                    final String key = keys[i];
                    addSeek(artwork, names[i], key, mins[i], maxs[i], AppPreferences.displayInt(this, secondary, key, defaults[i]),
                            i == 1 ? " fps" : i == 3 ? " dp" : "%", value -> AppPreferences.putDisplayInt(this, secondary, key, value));
                }
                addHelp(artwork, text("使用「启用真实音频采集」的 FFT 频段驱动；未授权或采集失败时回落虚拟律动，"
                        + "暂停时静止。低配车机模式下停用此层，保留设置。背景不透明度为 0 时此层也不可见。", 12, 0xFF8392A8, false));
            }
            addSeek(artwork, "渐隐封面占比", AppPreferences.KEY_COVER_FADE_PERCENT, 40, 70,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_COVER_FADE_PERCENT, 55), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_COVER_FADE_PERCENT, value));
            addSeek(artwork, "封面渐隐长度", AppPreferences.KEY_COVER_FADE_LENGTH, 0, 40,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_COVER_FADE_LENGTH, 20), "% 面板高度",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_COVER_FADE_LENGTH, value));
            addSeek(artwork, "渐隐封面模糊（0 = 清晰）", AppPreferences.KEY_COVER_FADE_BLUR, 0, 100,
                    AppPreferences.displayInt(this, secondary, AppPreferences.KEY_COVER_FADE_BLUR, 0), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary, AppPreferences.KEY_COVER_FADE_BLUR, value));
            addToggle(artwork, "渐隐封面顶部对齐（关闭为居中裁切）", AppPreferences.KEY_COVER_FADE_TOP,
                    AppPreferences.displayBoolean(this, secondary, AppPreferences.KEY_COVER_FADE_TOP, true));
            addChoice(artwork, "封面渐隐底色", AppPreferences.KEY_COVER_FADE_COLOR,
                    new String[]{"日夜底色（在颜色页分别设置）", "封面主色"}, new String[]{"theme", "artwork"},
                    AppPreferences.displayString(this, secondary, AppPreferences.KEY_COVER_FADE_COLOR, "theme"),
                    value -> AppPreferences.putDisplayString(this, secondary, AppPreferences.KEY_COVER_FADE_COLOR, value));
            addHelp(artwork, text("封面渐隐沿用背景不透明度、亮度与遮罩；无封面时只显示底色。胶囊深色背景也跟随不透明度，0 即透明。",
                    12, 0xFFD7E1EE, false));
            addSeek(artwork, "星空密度", AppPreferences.KEY_STARFIELD_DENSITY, 10, 200,
                    AppPreferences.starfieldDensityPercent(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STARFIELD_DENSITY, value));
            addSeek(artwork, "星空流速", AppPreferences.KEY_STARFIELD_SPEED, 0, 200,
                    AppPreferences.starfieldSpeedPercent(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STARFIELD_SPEED, value));
            addSeek(artwork, "星点大小", AppPreferences.KEY_STARFIELD_SIZE, 30, 250,
                    AppPreferences.starfieldSizePercent(this, secondary), "%",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STARFIELD_SIZE, value));
            addSeek(artwork, "星空帧率", AppPreferences.KEY_STARFIELD_FPS, StarfieldField.MIN_FPS, StarfieldField.MAX_FPS,
                    AppPreferences.starfieldFps(this, secondary), " fps",
                    value -> AppPreferences.putDisplayInt(this, secondary,
                            AppPreferences.KEY_STARFIELD_FPS, value));
            addToggle(artwork, "星空跟随封面取色", AppPreferences.KEY_STARFIELD_FOLLOW_COVER,
                    AppPreferences.starfieldFollowCover(this, secondary), null);
            addToggle(artwork, "星空静止（省电档）", AppPreferences.KEY_STARFIELD_STILL,
                    AppPreferences.starfieldStill(this, secondary), null);
        }
        addCard(artwork, SettingsCatalog.Category.BACKGROUND);

        navigation.addLink("颜色与描边", "歌词、文字描边和日夜底色", () -> openDetails(
                new Intent(this, ColorSettingsActivity.class).putExtra(ColorSettingsActivity.EXTRA_SCOPE,
                        displaySlot < 2 ? displaySlot : displaySlot + 1)));
        Class<?> detail = "compact".equals(selectedStyle) ? CompactSettingsActivity.class
                : "refined".equals(selectedStyle) ? RefinedSettingsActivity.class
                : foliaStyle ? FoliaSettingsActivity.class : null;
        if (detail != null) navigation.addLink("样式专属设置", styleName() + " 的专用选项", () ->
                openDetails(new Intent(this, detail).putExtra(EXTRA_SECONDARY, secondary)
                        .putExtra(DisplaySlotContext.EXTRA_SLOT, displaySlot)));
        navigation.finish(savedInstanceState);
    }

    @Override protected void onResume() {
        super.onResume();
        if (returningFromDetails) {
            returningFromDetails = false;
            recreate();
            return;
        }
        if (preview != null) preview.reloadStyle();
        if (navigation != null) navigation.refresh();
        LyricsDisplayService.setSettingsVisible(this, true);
    }

    private void openDetails(Intent intent) {
        returningFromDetails = true;
        startActivity(intent);
    }

    private void photoActions(LinearLayout parent, boolean gallery) {
        String title = gallery ? "本地写真目录（所有屏幕）" : "本屏静态背景图片";
        String key = gallery ? LocalPhotos.TREE : LocalPhotos.BACKGROUND;
        boolean configured = gallery ? !AppPreferences.get(this).getString(key, "").isEmpty()
                : !AppPreferences.displayString(this, secondary, key, "").isEmpty();
        LinearLayout row = navigation.row(parent, key, title);
        MaterialButton choose = new MaterialButton(this);
        choose.setText((configured ? "更换" : "选择") + title);
        choose.setOnClickListener(v -> {
            Intent intent;
            if (gallery) {
                if (android.os.Build.VERSION.SDK_INT < 21) return;
                intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            } else {
                intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            }
            if (!gallery) intent.addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try {
                startActivityForResult(intent, gallery ? REQUEST_GALLERY : REQUEST_BACKGROUND);
            } catch (RuntimeException missing) {
                SafeToast.show(this, "系统没有可用的文件选择器", Toast.LENGTH_LONG);
            }
        });
        row.addView(choose, new LinearLayout.LayoutParams(-1, -2));
        if (gallery) row.addView(text("将「歌手名-01.jpg」「歌手名-02.png」放在目录第一层。优先使用手动上传的单张写真，其次本地目录，最后在线图库。每位最多 32 张，单张不超过 8 MiB。",
                12, 0xFFD7E1EE, false));
        if (!configured) return;
        MaterialButton clear = new MaterialButton(this);
        clear.setText(gallery ? "停用本地写真目录" : "移除本屏静态背景");
        clear.setOnClickListener(v -> {
            if (gallery) {
                LocalPhotos.selectTree(this, "");
            } else {
                AppPreferences.putDisplayString(this, secondary, key, "");
                LocalPhotos.background(this, displaySlot).delete();
            }
            changed();
            recreate();
        });
        row.addView(clear, new LinearLayout.LayoutParams(-1, -2));
    }

    /**
     * Opens the system picker for a hand-picked portrait of whatever artist is playing right now.
     *
     * <p>ACTION_OPEN_DOCUMENT keeps the picker inside the system UI and needs no storage
     * permission; older units without a documents provider fall back to ACTION_GET_CONTENT.
     */
    private void pickPortrait() {
        String artist = MusicStateStore.snapshot(0).artist.trim();
        if (artist.isEmpty()) {
            SafeToast.show(this, "先播放一首带歌手信息的歌，再回来上传写真", Toast.LENGTH_LONG);
            return;
        }
        portraitArtist = artist;
        Intent document = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(document, REQUEST_USER_PORTRAIT);
            return;
        } catch (android.content.ActivityNotFoundException ignored) { }
        Intent legacy = new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(legacy, REQUEST_USER_PORTRAIT);
        } catch (android.content.ActivityNotFoundException missing) {
            SafeToast.show(this, "没有找到可用的图片选择器", Toast.LENGTH_LONG);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null && data.getData() != null
                && (requestCode == REQUEST_GALLERY || requestCode == REQUEST_BACKGROUND)) {
            android.net.Uri picked = data.getData();
            if (!"content".equals(picked.getScheme())) return;
            if (requestCode == REQUEST_GALLERY && android.os.Build.VERSION.SDK_INT >= 21) {
                try {
                    getContentResolver().takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    LocalPhotos.selectTree(this, picked.toString());
                    changed();
                    recreate();
                } catch (RuntimeException error) {
                    SafeToast.show(this, "无法保留目录访问权限，请选择其他目录", Toast.LENGTH_LONG);
                }
            } else if (requestCode == REQUEST_BACKGROUND) {
                LocalPhotos.IO.execute(() -> {
                    boolean ok = LocalPhotos.saveBackground(this, displaySlot, picked);
                    if (ok) AppPreferences.putDisplayString(this, secondary, LocalPhotos.BACKGROUND,
                            displaySlot + ":" + System.currentTimeMillis());
                    runOnUiThread(() -> {
                        if (ok) AppPreferences.changed(this);
                        if (isFinishing() || isDestroyed()) return;
                        if (ok) recreate();
                        else SafeToast.show(this, "请选用 8 MiB 以内的图片", Toast.LENGTH_LONG);
                    });
                });
            }
            return;
        }
        if (requestCode != REQUEST_USER_PORTRAIT || resultCode != RESULT_OK || data == null
                || data.getData() == null || portraitArtist.isEmpty()) return;
        final android.net.Uri source = data.getData();
        final String artist = portraitArtist;
        SafeToast.show(this, "正在保存写真…", Toast.LENGTH_SHORT);
        new Thread(() -> {
            boolean saved = false;
            try (java.io.InputStream input = getContentResolver().openInputStream(source)) {
                saved = UserPortraitStore.save(this, artist, input);
            } catch (Exception ignored) { }
            final boolean copied = saved;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                SafeToast.show(this, copied
                        ? "已保存「" + artist + "」的写真"
                        : "保存失败：图片过大、格式不支持或复制中断", Toast.LENGTH_LONG);
                // The card owns a "clear" button that only exists once a picture is stored.
                if (copied) recreate();
            });
        }, "user-portrait").start();
    }

    private void confirmClearPortrait(String artist) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("清除上传的写真？")
                .setMessage("清除后优先使用本地写真目录，找不到时再查询 Wikimedia 公共图库。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除", (dialog, which) -> {
                    UserPortraitStore.clear(this, artist);
                    SafeToast.show(this, "已清除上传的写真", Toast.LENGTH_SHORT);
                    recreate();
                })
                .show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        navigation.save(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPause() {
        LyricsDisplayService.setSettingsVisible(this, false);
        super.onPause();
    }

    /** 当前这一屏正在编辑的样式，中文名用于标题与按钮（issue #39）。 */
    private String styleName() {
        return styleName(AppPreferences.overlayStyle(this, secondary));
    }

    static String styleName(String style) {
        if (FoliaModeCatalog.isStyle(style)) return FoliaModeCatalog.labelForStyle(style);
        if ("default".equals(style)) return "经典";
        if ("refined".equals(style)) return "Refined";
        if ("amll".equals(style)) return "AMLL";
        if ("compact".equals(style)) return "紧凑";
        if ("pip".equals(style)) return "极简";
        if ("pure".equals(style)) return "纯净";
        if ("island".equals(style)) return "灵动岛";
        if ("custom".equals(style)) return "自定义";
        return style;
    }

    /** 「当前占用 x MB · n 条」，缓存是全部屏幕共用的（issue #20）。 */
    private String cacheUsageLabel() {
        return "当前占用 " + formatBytes(LyricCache.cachedBytes(this)) + " · "
                + LyricCache.cachedEntries(this) + " 条";
    }

    private static String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024f * 1024f));
        }
        if (bytes >= 1024L) {
            return String.format(java.util.Locale.ROOT, "%.0f KB", bytes / 1024f);
        }
        return bytes + " B";
    }

    private void confirmClearLyricCache(TextView usage) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("清除歌词缓存")
                .setMessage("将删除所有已缓存的歌词、翻译、逐字时间轴与歌曲匹配结果；"
                        + "下次播放会重新联网搜索。已保存的设置不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除", (dialog, which) -> {
                    int removed = LyricCache.clearAll(this);
                    usage.setText(cacheUsageLabel());
                    SafeToast.show(this, removed == 0 ? "缓存本来就是空的"
                            : "已清除 " + removed + " 条歌词缓存", Toast.LENGTH_LONG);
                })
                .show();
    }

    /** 圆角设置还没动过时，显示当前样式原本的圆角百分比（issue #37）。 */
    private int displayedCornerPercent() {
        int stored = AppPreferences.cornerRadiusPercent(this, secondary);
        if (stored >= 0) return stored;
        String style = AppPreferences.overlayStyle(this, secondary);
        if ("compact".equals(style)) return 18;
        if ("pure".equals(style) || "pip".equals(style)) return 22;
        if ("classic".equals(style)) return 7;
        return 8;
    }

    private Point targetScreenSizeDp() {
        Display display = targetDisplay();
        Point pixels = new Point();
        if (display != null) display.getRealSize(pixels);
        android.content.Context displayContext = display == null ? this : createDisplayContext(display);
        float density = Math.max(0.1f,
                displayContext.getResources().getDisplayMetrics().density);
        return new Point(Math.max(1, Math.round(pixels.x / density)),
                Math.max(1, Math.round(pixels.y / density)));
    }

    private Display targetDisplay() {
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (!secondary || manager == null) return getWindowManager().getDefaultDisplay();
        if (displaySlot >= DisplaySlotRegistry.FIRST_EXTRA_SLOT) {
            java.util.List<DisplaySlotRegistry.Entry> entries = DisplaySlotRegistry.entries(this);
            int index = displaySlot - DisplaySlotRegistry.FIRST_EXTRA_SLOT;
            Display extra = index < entries.size() ? DisplaySlotRegistry.resolve(entries.get(index), manager) : null;
            return extra == null ? getWindowManager().getDefaultDisplay() : extra;
        }
        int preferredId = AppPreferences.displayId(this);
        if (preferredId >= 0) {
            Display preferred = manager.getDisplay(preferredId);
            if (preferred != null && preferred.getDisplayId() != Display.DEFAULT_DISPLAY) {
                return preferred;
            }
        }
        for (Display display : manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY) return display;
        }
        for (Display display : manager.getDisplays()) {
            if (display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY) return display;
        }
        return getWindowManager().getDefaultDisplay();
    }

    private LinearLayout card(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(16));
        MaterialShapeDrawable surface = new MaterialShapeDrawable();
        surface.setFillColor(android.content.res.ColorStateList.valueOf(0xFF101E31));
        surface.setCornerSize(dp(20));
        card.setBackground(surface);
        TextView cardTitle = text(title, 15, 0xFF6EE7F2, true);
        cardTitle.setPadding(0, 0, 0, dp(10));
        card.addView(cardTitle);
        return card;
    }

    private void addCard(LinearLayout card, SettingsCatalog.Category category) {
        String title = ((TextView) card.getChildAt(0)).getText().toString();
        navigation.addSection(card, category, title);
    }

    private void addHelp(LinearLayout parent, TextView note) {
        View last = parent.getChildAt(parent.getChildCount() - 1);
        if (last instanceof LinearLayout) ((LinearLayout) last).addView(note);
        else parent.addView(note);
    }

    private void addSeek(LinearLayout parent, String title, String key, int min, int max,
                         int initial, String suffix, IntConsumer consumer) {
        addSeekRow(parent, title, key, min, max, initial, suffix, consumer);
    }

    /**
     * Adds a seek row and hands back the views it created, so a setting that only applies while
     * another one is on can be hidden together with its label and value.
     *
     * @return the label row and the bar, in that order
     */
    private View[] addSeekRow(LinearLayout parent, String title, String key, int min, int max,
                              int initial, String suffix, IntConsumer consumer) {
        parent = navigation.row(parent, key, title);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, 0, 0);
        row.addView(text(title, 13, 0xFFD7E1EE, false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = text(formatValue(initial, suffix), 13, 0xFF6EE7F2, true);
        row.addView(value);
        navigation.value(value);
        parent.addView(row);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(clamp(initial, min, max) - min);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
        }
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int selected = min + progress;
                value.setText(formatValue(selected, suffix));
                if (!fromUser) return;
                consumer.accept(selected);
                changed();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        row.setMinimumHeight(dp(40));
        row.setOnClickListener(v -> {
            android.widget.EditText input = new android.widget.EditText(this);
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | (min < 0 ? android.text.InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
            input.setText(String.valueOf(min + seek.getProgress()));
            input.selectAll();
            androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                    .setTitle(title).setMessage("输入范围 " + min + " – " + max + suffix)
                    .setView(input).setNegativeButton("取消", null).setPositiveButton("应用", null).show();
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(button -> {
                try {
                    int number = Integer.parseInt(input.getText().toString().trim());
                    if (number >= min && number <= max) {
                        seek.setProgress(number - min);
                        consumer.accept(number);
                        changed();
                        dialog.dismiss();
                        return;
                    }
                } catch (NumberFormatException ignored) { }
                input.setError("请输入 " + min + " 到 " + max + " 之间的整数");
            });
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, dp(48)));
        navigation.scopeNote(parent, key);
        return new View[] { row, seek };
    }

    private void addLabelEditor(LinearLayout parent, String state, String key, String fallback) {
        String title = state + "占位文字";
        LinearLayout row = navigation.row(parent, key, title);
        MaterialButton edit = new MaterialButton(this);
        edit.setText(title);
        edit.setOnClickListener(v -> {
            android.widget.EditText input = new android.widget.EditText(this);
            input.setSingleLine(true);
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
            input.setText(AppPreferences.displayString(this, secondary, key, fallback));
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title)
                    .setMessage("留空可隐藏，最多 40 字。开启留白时优先留白。").setView(input)
                    .setPositiveButton("保存", (dialog, which) -> {
                        AppPreferences.putDisplayString(this, secondary, key, input.getText().toString().trim());
                        changed();
                    }).setNeutralButton("恢复默认", (dialog, which) -> {
                        AppPreferences.putDisplayString(this, secondary, key, fallback);
                        changed();
                    }).setNegativeButton("取消", null).show();
        });
        row.addView(edit, new LinearLayout.LayoutParams(-1, -2));
        navigation.scopeNote(row, key);
    }

    private void addToggle(LinearLayout parent, String title, String key, boolean initial) {
        addToggle(parent, title, key, initial, null);
    }

    private MaterialSwitch addToggle(LinearLayout parent, String title, String key,
                                     boolean initial, Runnable onToggled) {
        parent = navigation.row(parent, key, title);
        MaterialSwitch toggle = new MaterialSwitch(this);
        toggle.setText(title);
        toggle.setTextColor(0xFFF1F5FA);
        toggle.setTextSize(14f);
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setPadding(0, dp(8), 0, dp(8));
        toggle.setChecked(initial);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.putDisplayBoolean(this, secondary, key, checked);
            if (checked && AppPreferences.KEY_COMPACT_USE_REAL_SPECTRUM.equals(key)
                    && android.os.Build.VERSION.SDK_INT >= 23
                    && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                SafeToast.show(this,
                        "请在设置页“使用权限”中授予录音频谱权限",
                        android.widget.Toast.LENGTH_LONG);
            }
            if (onToggled != null) onToggled.run();
            changed();
        });
        toggle.setMinHeight(dp(48));
        parent.addView(toggle);
        navigation.scopeNote(parent, key);
        return toggle;
    }

    /** Shows or hides settings that only mean anything while another one is switched on. */
    private static void setDependentVisibility(boolean visible, View... views) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        for (View view : views) {
            if (view != null) view.setVisibility(visibility);
        }
    }

    private void addChoice(LinearLayout parent, String title, String key, String[] labels, String[] values,
                           String initial, StringConsumer consumer) {
        parent = navigation.row(parent, key, title);
        TextView label = text(title, 13, 0xFFD7E1EE, false);
        label.setPadding(0, 0, 0, dp(4));
        parent.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(initial)) { spinner.setSelection(i, false); break; }
        }
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            String selected = initial;
            @Override public void onItemSelected(AdapterView<?> parentView, View view,
                                                  int position, long id) {
                if (values[position].equals(selected)) return;
                selected = values[position];
                consumer.accept(values[position]);
                changed();
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
        navigation.scopeNote(parent, key);
    }

    private void addSourceCorrection(LinearLayout parent) {
        parent = navigation.row(parent, AppPreferences.KEY_LYRIC_SOURCE_OFFSET, "按播放器校正");
        navigation.scopeNote(parent, AppPreferences.KEY_LYRIC_SOURCE_OFFSET);
        TextView description = text("在本屏时间校正的基础上，为不同播放器单独微调。", 12,
                0xFF8392A8, false);
        description.setPadding(0, dp(10), 0, dp(4));
        parent.addView(description);
        String[] labels = {"网易云音乐", "QQ 音乐", "酷狗音乐", "酷我音乐", "汽水音乐", "咪咕音乐",
                "喜马拉雅", "东风皓瀚播放器", "其他播放器"};
        String[] sourceIds = {"netease", "qqmusic", "kugou", "kuwo", "soda", "migu",
                "ximalaya", "dftc_media", "media"};
        String active = MusicStateStore.activeSourceId();
        int initialIndex = sourceIndex(sourceIds, active);
        final String[] selectedSource = {sourceIds[initialIndex]};

        Spinner picker = new Spinner(this);
        picker.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        picker.setSelection(initialIndex);
        parent.addView(picker, new LinearLayout.LayoutParams(-1, dp(44)));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);
        row.addView(text("所选播放器额外校正", 14, 0xFFD7E1EE, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = text("0 ms", 13, 0xFF6EE7F2, true);
        row.addView(value);
        parent.addView(row);
        SeekBar seek = new SeekBar(this);
        seek.setMax(10_000);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
        }
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int offsetMs = progress - 5_000;
                value.setText(formatValue(offsetMs, " ms"));
                if (!fromUser) return;
                AppPreferences.putLyricSourceOffsetMs(DisplaySettingsActivity.this, secondary,
                        selectedSource[0], offsetMs);
                changed();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, dp(38)));
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView, android.view.View view,
                                                 int position, long id) {
                selectedSource[0] = sourceIds[position];
                int offsetMs = AppPreferences.lyricSourceOffsetMs(DisplaySettingsActivity.this,
                        secondary, selectedSource[0]);
                seek.setProgress(offsetMs + 5_000);
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        seek.setProgress(AppPreferences.lyricSourceOffsetMs(this, secondary, selectedSource[0])
                + 5_000);
    }

    private void addTrackCorrection(LinearLayout parent) {
        parent = navigation.row(parent, SettingsCatalog.TRACK_OFFSET, "当前歌曲校正");
        navigation.scopeNote(parent, SettingsCatalog.TRACK_OFFSET);
        boolean hasTrack = !MusicStateStore.activeLyricOffsetKey().isEmpty();
        TextView description = text(hasTrack
                ? "仅为当前歌曲额外校正；切换歌曲后自动读取对应记录。"
                : "播放歌曲后可为这首歌单独校正。", 12, 0xFF8392A8, false);
        parent.addView(description);
        TextView value = text(formatValue(AppPreferences.lyricTrackOffsetMs(this), " ms"),
                13, 0xFF6EE7F2, true);
        parent.addView(value);
        SeekBar seek = new SeekBar(this);
        seek.setMax(10_000);
        seek.setEnabled(hasTrack);
        seek.setProgress(AppPreferences.lyricTrackOffsetMs(this) + 5_000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int offsetMs = progress - 5_000;
                value.setText(formatValue(offsetMs, " ms"));
                if (!fromUser) return;
                AppPreferences.putLyricTrackOffsetMs(DisplaySettingsActivity.this, offsetMs);
                changed();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, dp(38)));
    }

    private static int sourceIndex(String[] sourceIds, String sourceId) {
        for (int i = 0; i < sourceIds.length; i++) {
            if (sourceIds[i].equals(sourceId)) return i;
        }
        return sourceIds.length - 1;
    }

    private void changed() {
        preview.reloadStyle();
        navigation.refresh();
        AppPreferences.changed(this);
        AudioSpectrumSource.sync(this);
        LyricsDisplayService.setSettingsVisible(this, true);
        if (secondary) LyricsDisplayService.refreshSecondary(this);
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

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** 下拉选择里存的是字符串，解析失败按 0 处理，由 clamp* 回落到默认值。 */
    private static int parseIntOrZero(String value) {
        if (value == null) return 0;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String formatValue(int value, String suffix) {
        return (value > 0 && " ms".equals(suffix) ? "+" : "") + value + suffix;
    }

    private interface IntConsumer { void accept(int value); }
    private interface StringConsumer { void accept(String value); }
}
