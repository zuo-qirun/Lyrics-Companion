package com.zuoqirun.lyricscompanion;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.shape.MaterialShapeDrawable;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@SuppressLint("SetTextI18n")
public final class MainActivity extends AppCompatActivity implements OnboardingTour.Host {
    private static final int REQUEST_CUSTOM_FONT = 2417;
    private static final int REQUEST_FONT_STORAGE = 2422;
    private static final ExecutorService FONT_EXECUTOR = Executors.newSingleThreadExecutor();
    private String pendingFontDirectory = "";
    private static final int REQUEST_RECORD_AUDIO = 2418;
    private static final int REQUEST_LOCAL_LYRIC_DIRECTORY = 2419;
    private static final int REQUEST_BLUETOOTH_CONNECT = 2420;
    private static final int REQUEST_LOCAL_LYRIC_STORAGE = 2421;
    private static final String STATE_SELECTED_SECTION = "selected_section";
    private static final String[] SECTION_LABELS = {"首页", "外观", "歌词", "设置"};
    private static final String[] SECTION_TITLES = {"歌词伴侣", "外观与屏幕", "歌词来源与校准", "应用设置"};
    private static final String[] SECTION_DESCRIPTIONS = {
            "先完成必要权限，打开需要的歌词出口，再通过实时预览确认效果",
            "按主屏、副屏和顶部歌词条查找尺寸、样式、颜色与位置设置",
            "管理词库优先级、本地歌词、蓝牙识别和匹配修正",
            "管理启动与交互、诊断、更新、数据、反馈和开源信息"
    };
    private static final String UPDATE_MANIFEST_URL =
            "https://lyrics-companion.zuoqirun.top/update.json";
    /** 测试版通道的清单：只包含 GitHub prerelease，正式版通道看不到它。 */
    private static final String UPDATE_MANIFEST_URL_BETA =
            "https://lyrics-companion.zuoqirun.top/update-beta.json";
    private static final String UPDATE_HISTORY_URL =
            "https://lyrics-companion.zuoqirun.top/versions";
    private static final String SOURCE_REPOSITORY_URL =
            "https://github.com/zuo-qirun/Lyrics-Companion";
    private static final String REFINED_REPOSITORY_URL =
            "https://github.com/solstice23/refined-now-playing-netease";
    private static final String PIPWINDOW_REPOSITORY_URL =
            "https://github.com/Lukoning/PiPWindow";
    private static final String AMLL_REPOSITORY_URL =
            "https://github.com/amll-dev/applemusic-like-lyrics";
    private static final String FOLIA_REPOSITORY_URL =
            "https://github.com/chthollyphile/folia-major";
    private static final ExecutorService UPDATE_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final long LISTENER_HEALTH_MAX_AGE_MS = 3_000L;
    private static final long LISTENER_INITIAL_RECONNECT_DELAY_MS = 2_500L;
    private static final long LISTENER_RECONNECT_INTERVAL_MS = 1_000L;
    private static final long LISTENER_RECONNECT_WINDOW_MS = 30_000L;
    private static final int PERMISSION_CHECK_NOTIFICATION = 1;
    private static final int PERMISSION_CHECK_OVERLAY = 1 << 1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView permissionStatus;
    private TextView musicStatus;
    private TextView displayStatus;
    /** Rows for the additional screens that can show lyrics at the same time as the main/secondary. */
    private LinearLayout extraDisplayHost;
    private LinearLayout extraDisplayDirectoryHost;
    /** One style selector per extra screen, plus the buttons of its style-specific page. */
    private LinearLayout extraStyleHost;
    private final List<ExtraStyleRow> extraStyleRows = new ArrayList<>();
    /** Which screen the position joystick moves; 副屏 until an extra screen is picked. */
    private int joystickSlot = DisplaySlotRegistry.SECONDARY_SLOT;
    private LinearLayout joystickTargetHost;
    /** issue #136：数值微调当前的单轴锁定模式（同时 / 仅 X / 仅 Y），也同步给摇杆。 */
    private int positionStepAxis = SecondaryPositionJoystickView.PositionStepMath.AXIS_BOTH;
    private SecondaryPositionJoystickView joystickView;
    private LinearLayout positionXRow;
    private LinearLayout positionYRow;
    /** issue #152：全局开关需要在 onResume 时跟持久化值同步。 */
    private MaterialSwitch autoLaunchPlayerSwitch;
    private TextView updateStatus;
    private TextView onlineStatus;
    private TextView feedbackReplyStatus;
    private MaterialSwitch mainOverlaySwitch;
    private MaterialSwitch secondaryOverlaySwitch;
    private MaterialSwitch launchOverlaySwitch;
    private MaterialSwitch autoStartSwitch;
    private MaterialButton mainRefinedSettingsButton;
    private MaterialButton secondaryRefinedSettingsButton;
    private MaterialButton mainCompactSettingsButton;
    private MaterialButton secondaryCompactSettingsButton;
    private MaterialButton mainFoliaSettingsButton;
    private MaterialButton secondaryFoliaSettingsButton;
    private Spinner displaySpinner;
    private PanelPreview previewPanel;
    private TextView playbackSummary;
    private MaterialButton permissionShortcut;
    private TextView globalFontSummary;
    private TextView sectionHeading;
    private TextView sectionDescription;
    private ScrollView mainScroll;
    /** 最近一次系统插边，布局完成前先记下来，post 后再算一遍（issue #163 / #164）。 */
    private int settingsNavInsetLeftPx;
    private int settingsNavInsetRightPx;
    /** 分类栏列宽（dp）与正文最小可读宽度（dp）：留白加大时据此收窄。 */
    private static final int SETTINGS_NAV_WIDTH_DP = 104;
    private static final int SETTINGS_MIN_CONTENT_WIDTH_DP = 160;
    private final List<View> sectionPages = new ArrayList<>();
    private final List<MaterialButton> sectionButtons = new ArrayList<>();
    private int selectedSection;
    private boolean bindingUi;
    private boolean updateBusy;
    private boolean onlineBusy;
    private boolean feedbackBusy;
    private boolean diagnosticBusy;
    private boolean feedbackReplyDialogVisible;
    private boolean activityResumed;
    private boolean stoppingAndExiting;
    private int pendingPermissionFaqCheck;
    private boolean permissionFaqDialogVisible;
    private boolean listenerReconnectScheduled;
    private long listenerReconnectDeadlineElapsedMs;
    private boolean launcherDispatch;
    private boolean conciseSettingsMode;
    private OnboardingTour onboarding;
    private final java.util.Map<String, View> onboardingTargets = new java.util.HashMap<>();
    private android.view.ViewTreeObserver.OnGlobalLayoutListener onboardingLayout;

    private final Runnable statusRefresh = new Runnable() {
        @Override public void run() {
            try {
                refreshStatus();
                if (onboarding != null) onboarding.refreshStatus();
            } catch (RuntimeException error) {
                // 状态栏只是诊断展示；某个系统查询在个别车机上抛异常时不能把整个界面带走。
                DiagnosticLog.record(MainActivity.this, "MainActivity",
                        "刷新状态失败（已忽略）: " + error);
            }
            handler.postDelayed(this, 700L);
        }
    };

    private final Runnable communityRefresh = new Runnable() {
        @Override public void run() {
            refreshOnlineStatus();
            handler.postDelayed(this, 30_000L);
        }
    };

    private final Runnable listenerReconnect = new Runnable() {
        @Override public void run() {
            listenerReconnectScheduled = false;
            if (!activityResumed || !hasNotificationAccess()
                    || MusicNotificationListener.isHealthy(LISTENER_HEALTH_MAX_AGE_MS)) {
                return;
            }
            MusicNotificationListener.requestReconnect(MainActivity.this);
            if (SystemClock.elapsedRealtime() < listenerReconnectDeadlineElapsedMs) {
                listenerReconnectScheduled = true;
                handler.postDelayed(this, LISTENER_RECONNECT_INTERVAL_MS);
            } else {
                listenerReconnectScheduled = false;
            }
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        // The companion's dense control surface is intentionally a stable dark workspace.
        // Overlay lyrics can still use the separately selected light/dark environment.
        getDelegate().setLocalNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(savedInstanceState);
        boolean startOnboarding = isLauncherIntent() && OnboardingState.pending(this)
                || (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent() != null && getIntent().getBooleanExtra("show_onboarding", false);
        if (getIntent() != null) getIntent().removeExtra("show_onboarding");
        if (savedInstanceState != null) {
            selectedSection = savedInstanceState.getInt(STATE_SELECTED_SECTION, 0);
            pendingFontDirectory = savedInstanceState.getString("pending_font_directory", "");
        }
        boolean launcherIntent = isLauncherIntent();
        DiagnosticLog.record(this, "MainActivity", "create launcher=" + launcherIntent
                + " restore=" + (savedInstanceState != null)
                + " iconOverlay=" + AppPreferences.launchOverlayOnIcon(this));
        if (launcherIntent) {
            AppPreferences.get(this).edit().remove("launch_overlay_target").apply();
            AppPreferences.setServiceStoppedByUser(this, false);
        }
        if (launcherIntent && !startOnboarding && !OnboardingTour.restoring(savedInstanceState) && dispatchLauncherOverlay()) {
            launcherDispatch = true;
            DiagnosticLog.record(this, "MainActivity", "finish reason=launcher_overlay_dispatch");
            SafeToast.show(this, "已恢复悬浮歌词；30 秒内再点图标进入设置", Toast.LENGTH_LONG);
            finish();
            return;
        }
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF07111F);
            getWindow().setNavigationBarColor(0xFF07111F);
        }
        setContentView(buildContent());
        onboarding = new OnboardingTour(this, this);
        onboarding.restore(savedInstanceState, startOnboarding);
        CustomFontStore.applyToViewTree(this, findViewById(android.R.id.content));
        MusicStateStore.initialize(this);
        handler.postDelayed(this::showCommunityAnnouncementIfNeeded, 300L);
        handler.postDelayed(() -> checkForUpdates(false), 2_000L);
        if (savedInstanceState == null && Intent.ACTION_VIEW.equals(getIntent().getAction())
                && getIntent().getData() != null) {
            confirmFontImport(getIntent().getData());
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_SELECTED_SECTION, selectedSection);
        outState.putString("pending_font_directory", pendingFontDirectory);
        if (onboarding != null) onboarding.save(outState);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onResume() {
        super.onResume();
        DiagnosticLog.record(this, "MainActivity", "resume dispatch=" + launcherDispatch);
        if (launcherDispatch) return;
        activityResumed = true;
        if (!AppPreferences.avrcpEnabled(this)) BluetoothAvrcpReceiver.reset();
        ensureNotificationListenerConnected();
        bindPreferences();
        refreshDisplayChoices();
        refreshPreview();
        refreshFeedbackReplies();
        LyricsDisplayService.startOrRefresh(this);
        LyricsDisplayService.setSettingsVisible(this, true);
        if (onboarding != null) onboarding.resume();
        handler.removeCallbacks(statusRefresh);
        handler.post(statusRefresh);
        handler.removeCallbacks(communityRefresh);
        handler.post(communityRefresh);
        // Some ROMs update the permission state a moment after their Settings page closes.
        // Check after that hand-off so a newly granted switch never produces a false warning.
        handler.postDelayed(this::promptPermissionFaqIfStillMissing, 350L);
    }

    @Override protected void onPause() {
        DiagnosticLog.record(this, "MainActivity", "pause finishing=" + isFinishing());
        if (launcherDispatch) {
            super.onPause();
            return;
        }
        activityResumed = false;
        clearOnboardingLayout();
        if (onboarding != null) onboarding.pause();
        listenerReconnectScheduled = false;
        handler.removeCallbacks(listenerReconnect);
        handler.removeCallbacks(statusRefresh);
        handler.removeCallbacks(communityRefresh);
        if (!stoppingAndExiting) LyricsDisplayService.setSettingsVisible(this, false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        activityResumed = false;
        clearOnboardingLayout();
        if (onboarding != null) onboarding.destroy();
        handler.removeCallbacksAndMessages(null);
        DiagnosticLog.record(this, "MainActivity", "destroy finishing=" + isFinishing()
                + " changingConfiguration=" + isChangingConfigurations());
        super.onDestroy();
    }

    private boolean isLauncherIntent() {
        Intent intent = getIntent();
        return intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
    }

    @Override public View target(int step) {
        switch (step) {
            case 0: return findViewById(R.id.main_navigation);
            case 1: return onboardingTargets.get("mode");
            case 2: return onboardingTargets.get("music_permission");
            case 3: return onboardingTargets.get("overlay_permission");
            case 4: return conciseSettingsMode ? onboardingTargets.get("quick_main") : mainOverlaySwitch;
            case 5: return onboardingTargets.get("display_settings");
            case 6: return onboardingTargets.get("preview");
            default: return onboardingTargets.get("diagnosis");
        }
    }

    @Override public void prepare(int step, Runnable ready) {
        int section = step >= 1 && step <= 3 ? 3
                : step == 5 ? 1 : step == 7 ? 2 : 0;
        selectSection(section, false);
        afterOnboardingLayout(() -> {
            if (onboarding == null || !onboarding.isActive()) return;
            View target = target(step);
            android.view.ViewParent parent = target == null ? null : target.getParent();
            while (parent != null && parent != mainScroll) parent = parent.getParent();
            if (parent == mainScroll && target != null) {
                int[] location = new int[2], viewport = new int[2];
                target.getLocationOnScreen(location); mainScroll.getLocationOnScreen(viewport);
                mainScroll.scrollTo(0, Math.max(0, location[1] - viewport[1] + mainScroll.getScrollY() - dp(24)));
            }
            ready.run();
        });
    }

    private void afterOnboardingLayout(Runnable action) {
        clearOnboardingLayout();
        if (mainScroll == null) return;
        onboardingLayout = () -> { clearOnboardingLayout(); action.run(); };
        mainScroll.getViewTreeObserver().addOnGlobalLayoutListener(onboardingLayout);
        mainScroll.requestLayout();
    }

    private void clearOnboardingLayout() {
        if (onboardingLayout != null && mainScroll != null && mainScroll.getViewTreeObserver().isAlive()) {
            mainScroll.getViewTreeObserver().removeOnGlobalLayoutListener(onboardingLayout);
        }
        onboardingLayout = null;
    }

    @Override public String description(int step) {
        switch (step) {
            case 0: return "从高亮的导航栏切换首页、外观、歌词与设置页面。接下来会带你找到真实设置的位置；引导不会自动修改你的设置。";
            case 1: return "精简模式保留主屏常用入口，完整模式提供副屏、顶部条和高级参数。切换模式会保留已有设置；随时都能在这里切回来。";
            case 2: return "这里开启系统的通知使用权，用来读取播放器提供的歌名与进度。\n当前："
                    + (hasNotificationAccess() ? "已授权。" : "未授权。")
                    + "从系统设置返回后，引导会留在这一步。";
            case 3: return "这里允许歌词显示在其它应用上方。\n当前：" + (canDrawOverlays() ? "已授权。" : "未授权。")
                    + "若提示未知来源或受限设置，请按系统说明到应用信息中允许获取权限，再回来授权。";
            case 4: return "权限准备好后，在这里打开主屏悬浮歌词。点击高亮开关或下方操作按钮会立即按正常设置生效；只点下一步不会替你打开。";
            case 5: return "从这个入口调整主屏的尺寸、字号、透明度、样式和配色。可以进入设置试一试，返回后继续引导；副屏参数在完整模式中单独管理。";
            case 6: return "这个区域下方显示当前样式的实时预览。先看清效果，再微调布局；样式库里的预设可作为起点，之后仍能分别调整。";
            default: return "没有歌词时先查看上方的音乐状态与诊断，区分权限、歌名、进度和歌词匹配问题。这个按钮可以修正歌曲信息后重新匹配。完成后会回到开始引导的位置。";
        }
    }

    @Override public String actionLabel(int step) {
        switch (step) {
            case 1: return conciseSettingsMode ? "切换到完整模式" : "切换到精简模式";
            case 2: return "打开音乐读取权限";
            case 3: return "打开悬浮窗权限";
            case 4: return "操作主屏开关";
            case 5: return "打开主屏参数";
            case 7: return "修正歌曲信息";
            default: return null;
        }
    }

    @Override public void performAction(int step) {
        if (step == 1) switchSettingsMode(!conciseSettingsMode);
        else {
            View target = target(step);
            if (target != null) target.performClick();
        }
    }

    @Override public int section() { return selectedSection; }
    @Override public int scrollY() { return mainScroll == null ? 0 : mainScroll.getScrollY(); }
    @Override public void closed(int section, int scrollY) {
        selectSection(section, false);
        afterOnboardingLayout(() -> mainScroll.scrollTo(0, scrollY));
        handler.postDelayed(this::showCommunityAnnouncementIfNeeded, 300L);
        handler.postDelayed(() -> checkForUpdates(false), 2000L);
    }

    private boolean dispatchLauncherOverlay() {
        if (!AppPreferences.launchOverlayOnIcon(this)) return false;
        long now = SystemClock.elapsedRealtime();
        android.content.SharedPreferences preferences = AppPreferences.get(this);
        long last = preferences.getLong(AppPreferences.KEY_LAUNCH_OVERLAY_LAST_AT, 0L);
        if (last > 0L && now >= last && now - last <= 30_000L) {
            preferences.edit().remove(AppPreferences.KEY_LAUNCH_OVERLAY_LAST_AT).apply();
            return false;
        }
        if (!LyricsDisplayService.startRememberedFromLauncher(this)) return false;
        preferences.edit().putLong(AppPreferences.KEY_LAUNCH_OVERLAY_LAST_AT, now).apply();
        return true;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_LOCAL_LYRIC_DIRECTORY) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception error) {
                SafeToast.show(this, "未能保留目录授权，请重新选择或手动填写歌词目录路径。",
                        Toast.LENGTH_LONG);
                return;
            }
            AppPreferences.addLocalLyricDirectory(this, uri.toString());
            MusicStateStore.reloadLyrics(this);
            SafeToast.show(this, "已添加本地歌词目录，共 "
                    + AppPreferences.localLyricDirectoryUris(this).size() + " 个", Toast.LENGTH_SHORT);
            return;
        }
        if (requestCode != REQUEST_CUSTOM_FONT || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        importFont(uri);
    }

    private void confirmFontImport(Uri uri) {
        new MaterialAlertDialogBuilder(this).setTitle("导入全局字体")
                .setMessage("将所选字体应用到界面与全部歌词？")
                .setNegativeButton("取消", null)
                .setPositiveButton("导入", (dialog, which) -> importFont(uri)).show();
    }

    private void importFont(Uri uri) {
        try {
            String name = CustomFontStore.importFont(this, uri);
            AppPreferences.changed(this);
            SafeToast.show(this, "已全局应用字体：" + name, Toast.LENGTH_SHORT);
            recreate();
        } catch (Exception error) {
            SafeToast.show(this, error.getMessage() == null ? "导入字体失败" : error.getMessage(),
                    Toast.LENGTH_LONG);
        }
    }

    private void showCommunityAnnouncementIfNeeded() {
        if (onboarding != null && onboarding.isActive()) return;
        if (isFinishing() || isDestroyed()) return;
        if (AppPreferences.get(this).getBoolean(
                AppPreferences.KEY_COMMUNITY_ANNOUNCEMENT_DISMISSED, false)) {
            showSafetyNoticeIfNeeded();
            return;
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("公告")
                .setMessage("歌词伴侣反馈交流群\n1049772727")
                .setNegativeButton("关闭", null)
                .setPositiveButton("关闭并不再提示", (ignoredDialog, which) -> AppPreferences.get(this)
                        .edit().putBoolean(AppPreferences.KEY_COMMUNITY_ANNOUNCEMENT_DISMISSED,
                                true).apply())
                .create();
        dialog.setOnShowListener(ignored -> setDialogTitleColor(dialog, Color.BLACK));
        dialog.setOnDismissListener(ignored -> showSafetyNoticeIfNeeded());
        dialog.show();
    }

    private void showSafetyNoticeIfNeeded() {
        if (isFinishing() || isDestroyed() || AppPreferences.get(this).getBoolean(
                AppPreferences.KEY_SAFETY_NOTICE_SEEN, false)) return;
        showSafetyNotice();
    }

    private void showSafetyNotice() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("车机使用须知")
                .setMessage("本应用只读取播放器状态并绘制 Android 悬浮歌词，不控制车辆行驶、转向、制动等安全系统。\n\n"
                        + "请在停车时完成权限和布局设置，驾驶中不要操作屏幕。不同车机的权限、自启动和播放器实现可能导致悬浮窗无法自动恢复；歌词内容和时间请以原播放器为准。")
                .setPositiveButton("知道了", (ignored, which) -> AppPreferences.get(this).edit()
                        .putBoolean(AppPreferences.KEY_SAFETY_NOTICE_SEEN, true).apply())
                .create();
        dialog.show();
    }

    private static void setDialogTitleColor(AlertDialog dialog, int color) {
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) title.setTextColor(color);
    }

    /**
     * 分类栏的摆放（issue #70）：车机自己的左侧系统悬浮栏会压在竖排分类栏上，「显示 / 歌词 / 高级」
     * 点不到。这类悬浮栏是系统 / 桌面层窗口，{@code WindowInsets} 一般报不出来，所以这里做两件事：
     * 允许把分类栏挪到右边，并按「系统插边 / 手动留白取较大者」在起始侧补留白。
     */
    private void applySettingsNavPlacement(View shell) {
        if (!(shell instanceof LinearLayout)) return;
        final LinearLayout shellLayout = (LinearLayout) shell;
        final View navigation = shellLayout.findViewById(R.id.main_navigation);
        final View scroll = shellLayout.findViewById(R.id.main_scroll);
        if (navigation == null || scroll == null) return;
        boolean landscape = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        final String side = AppPreferences.settingsNavSide(this);
        if (SettingsNavLayout.reordersNav(landscape) && SettingsNavLayout.navOnRight(side)) {
            // 重新挂一遍：ScrollView 保持 layout_weight=1，分类栏落到右侧。
            shellLayout.removeAllViews();
            shellLayout.addView(scroll);
            shellLayout.addView(navigation);
        }
        final int manualInsetPx = Math.round(AppPreferences.settingsNavInsetDp(this)
                * getResources().getDisplayMetrics().density);
        settingsNavInsetLeftPx = 0;
        settingsNavInsetRightPx = 0;
        applySettingsNavMetrics(shellLayout, navigation, side, manualInsetPx);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(shellLayout,
                (view, insets) -> {
                    settingsNavInsetLeftPx = insets.getSystemWindowInsetLeft();
                    settingsNavInsetRightPx = insets.getSystemWindowInsetRight();
                    applySettingsNavMetrics(shellLayout, navigation, side, manualInsetPx);
                    return insets;
                });
        // 布局完成前拿不到真实宽度，post 之后再按可用空间算一次留白上限。
        shellLayout.post(() -> applySettingsNavMetrics(shellLayout, navigation, side,
                manualInsetPx));
    }

    /**
     * 应用分类栏留白与页面左边距（issue #163 / #164）。
     *
     * <p>留白加在分类栏外侧的 margin 上：以前加进内部 padding，104dp 的固定列宽被吃光后
     * 文字和按钮会整条消失（#163）。分类栏在左时整页一起右移，分类栏在右或竖屏时只移动
     * 正文（#164）；手动值与系统左插边取较大者。
     */
    private void applySettingsNavMetrics(LinearLayout shellLayout, View navigation, String side,
                                         int manualInsetPx) {
        if (navigation == null) return;
        boolean landscape = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        boolean onRight = SettingsNavLayout.navOnRight(side);
        float density = getResources().getDisplayMetrics().density;
        int manualPageInsetPx = Math.round(AppPreferences.settingsPageInsetDp(this) * density);
        int pageInsetPx = SettingsNavLayout.pageInsetPx(manualPageInsetPx, settingsNavInsetLeftPx);

        // 分类栏留白只在横屏的竖排分类栏上生效；竖屏是底部一行，不该被推窄。
        int margin = 0;
        if (landscape) {
            int desired = SettingsNavLayout.startPaddingPx(onRight, settingsNavInsetLeftPx,
                    settingsNavInsetRightPx, manualInsetPx);
            int navWidthPx = navigation.getWidth() > 0 ? navigation.getWidth()
                    : dp(SETTINGS_NAV_WIDTH_DP);
            int shellWidthPx = shellLayout.getWidth();
            int availablePx = shellWidthPx > 0 && !onRight
                    ? shellWidthPx - pageInsetPx : shellWidthPx;
            margin = SettingsNavLayout.clampNavMarginPx(desired, availablePx, navWidthPx,
                    dp(SETTINGS_MIN_CONTENT_WIDTH_DP));
        }
        ViewGroup.LayoutParams rawParams = navigation.getLayoutParams();
        if (rawParams instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) rawParams;
            params.leftMargin = onRight ? 0 : margin;
            params.rightMargin = onRight ? margin : 0;
            navigation.setLayoutParams(params);
        }

        View content = shellLayout.findViewById(R.id.main_content);
        if (content == null) return;
        if (landscape && !onRight) {
            // 分类栏在左：整页（分类栏 + 正文）一起右移。
            shellLayout.setPadding(pageInsetPx, 0, 0, 0);
            content.setPadding(dp(20), content.getPaddingTop(),
                    content.getPaddingRight(), content.getPaddingBottom());
        } else {
            shellLayout.setPadding(0, 0, 0, 0);
            content.setPadding(dp(20) + pageInsetPx, content.getPaddingTop(),
                    content.getPaddingRight(), content.getPaddingBottom());
        }
    }

    private View buildContent() {
        onboardingTargets.clear();
        sectionPages.clear();
        sectionButtons.clear();
        conciseSettingsMode = AppPreferences.conciseSettingsMode(this);
        View shell = getLayoutInflater().inflate(R.layout.activity_main, null, false);
        applySettingsNavPlacement(shell);
        LinearLayout root = shell.findViewById(R.id.main_content);
        LinearLayout pageHost = shell.findViewById(R.id.main_page_host);
        mainScroll = shell.findViewById(R.id.main_scroll);
        MaterialToolbar toolbar = shell.findViewById(R.id.main_toolbar);
        toolbar.setTitle("歌词伴侣");
        toolbar.setSubtitle(null);
        shell.findViewById(R.id.main_eyebrow).setVisibility(View.GONE);
        toolbar.setTitleTextColor(Color.WHITE);
        toolbar.setSubtitleTextColor(0xFFA9B6C8);
        sectionHeading = shell.findViewById(R.id.main_section_heading);
        sectionDescription = shell.findViewById(R.id.main_section_description);
        sectionDescription.setLineSpacing(0f, 1.18f);

        LinearLayout previewCard = card();
        TextView previewLabel = sectionLabel("主屏预览");
        onboardingTargets.put("preview", previewLabel);
        previewCard.addView(previewLabel);
        MaterialButton presets = button("样式库", false);
        presets.setOnClickListener(v -> AppearancePresets.show(this, false,
                new android.graphics.Point(getResources().getDisplayMetrics().widthPixels
                        * 160 / getResources().getDisplayMetrics().densityDpi,
                        getResources().getDisplayMetrics().heightPixels * 160 / getResources().getDisplayMetrics().densityDpi),
                () -> { bindPreferences(); refreshPreview(); }));
        playbackSummary = text("", 13, 0xFFA9B6C8, false);
        playbackSummary.setMaxLines(2);
        playbackSummary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        playbackSummary.setPadding(0, dp(6), 0, 0);
        previewCard.addView(playbackSummary);
        previewPanel = new PanelPreview(this, false);
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(-1,
                previewHeightPx());
        previewLp.topMargin = dp(10);
        previewCard.addView(previewPanel, previewLp);
        LinearLayout actions = new LinearLayout(this);
        MaterialButton edit = button("调整外观", true);
        edit.setOnClickListener(v -> startActivity(new Intent(this, DisplaySettingsActivity.class)));
        actions.addView(edit, weightedButton());
        LinearLayout.LayoutParams presetParams = weightedButton();
        presetParams.leftMargin = dp(10);
        actions.addView(presets, presetParams);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(12);
        previewCard.addView(actions, actionParams);
        permissionShortcut = button("", false);
        permissionShortcut.setOnClickListener(v -> {
            selectSection(3);
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
        });

        LinearLayout accessCard = card();
        accessCard.addView(sectionLabel("使用权限"));
        permissionStatus = text("", 14, 0xFFD8E1EE, false);
        permissionStatus.setPadding(0, dp(8), 0, dp(12));
        accessCard.addView(permissionStatus);
        addPermissionRow(accessCard, "音乐读取权限", true, v -> openNotificationAccess(),
                "悬浮窗权限", false, v -> openOverlayPermission());
        addPermissionRow(accessCard, "录音频谱权限", false, v -> requestRecordAudioPermission(),
                "蓝牙读取权限", false, v -> requestBluetoothPermission());
        addPermissionRow(accessCard, "使用情况访问", false, v -> openUsageAccessSettings(),
                "通知显示权限", false, v -> requestPostNotificationPermission());
        addPermissionRow(accessCard, "安装更新权限", false, v -> openUnknownAppSources(),
                "默认应用设置", false, v -> openDefaultAppsSettings());
        MaterialButton appPermissionSettings = button("应用权限 / 自启动设置", false);
        appPermissionSettings.setOnClickListener(v -> openApplicationDetails());
        LinearLayout.LayoutParams appPermissionParams = new LinearLayout.LayoutParams(-1, dp(48));
        appPermissionParams.topMargin = dp(8);
        accessCard.addView(appPermissionSettings, appPermissionParams);
        addRealSpectrumRateSelector(accessCard);

        LinearLayout lyricCard = card();
        lyricCard.addView(sectionLabel("歌词匹配"));
        MaterialSwitch playerCatalogFallback = toggle("回退到播放器同源词库");
        addLyricCatalogSelector(lyricCard, playerCatalogFallback);
        playerCatalogFallback.setChecked(AppPreferences.playerCatalogFallback(this));
        playerCatalogFallback.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_PLAYER_CATALOG_FALLBACK, checked).apply();
            MusicStateStore.reloadLyrics(this);
        });
        lyricCard.addView(playerCatalogFallback);
        MaterialSwitch localLyrics = toggle("优先匹配本地歌词（.lrc / 内嵌标签）");
        localLyrics.setChecked(AppPreferences.localLyricEnabled(this));
        localLyrics.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_LOCAL_LYRIC_ENABLED, checked).apply();
            MusicStateStore.reloadLyrics(this);
        });
        lyricCard.addView(localLyrics);
        MaterialButton localLyricDirectory = button("选择本地音乐目录", false);
        localLyricDirectory.setOnClickListener(v -> openLocalLyricDirectoryPicker());
        LinearLayout.LayoutParams localDirectoryParams = new LinearLayout.LayoutParams(-1, dp(48));
        localDirectoryParams.topMargin = dp(8);
        lyricCard.addView(localLyricDirectory, localDirectoryParams);
        MaterialButton manageLocalDirectories = button("管理已授权的本地音乐目录", false);
        manageLocalDirectories.setOnClickListener(v -> manageLocalLyricDirectories());
        lyricCard.addView(manageLocalDirectories, new LinearLayout.LayoutParams(-1, dp(48)));
        MaterialButton localLyricPath = button("手动填写歌词目录路径", false);
        localLyricPath.setOnClickListener(v -> editLocalLyricDirectoryPath());
        lyricCard.addView(localLyricPath, new LinearLayout.LayoutParams(-1, dp(48)));
        // U 盘 / 视频场景的引导（issue #62）：播放器可能压根不发布元数据，只能靠同名 .lrc 或目录授权。
        TextView localLyricHint = text("U 盘歌曲：把同名 .lrc 放在歌曲同目录，或在这里添加多个授权目录（包含子目录）；"
                + "播放器不发布歌名时本应用也读不到（可在「音乐状态与诊断」里看到结论）。",
                12, 0xFF74869D, false);
        localLyricHint.setPadding(0, dp(6), 0, 0);
        lyricCard.addView(localLyricHint);
        MaterialSwitch avrcp = toggle("蓝牙 AVRCP 歌曲识别");
        avrcp.setChecked(AppPreferences.avrcpEnabled(this));
        avrcp.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_AVRCP_ENABLED, checked).apply();
            if (checked && Build.VERSION.SDK_INT >= 31
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                SafeToast.show(this, "请在设置页“使用权限”中授予蓝牙读取权限",
                        Toast.LENGTH_LONG);
            } else if (!checked) {
                BluetoothAvrcpReceiver.reset();
            }
        });
        lyricCard.addView(avrcp);
        // issue #44：匹配到的歌词长时间不滚动时，改用播放器实时歌词。
        MaterialSwitch stuckFallback = toggle("匹配歌词长时间不滚动时改用播放器实时歌词");
        stuckFallback.setChecked(AppPreferences.stuckLyricFallback(this));
        stuckFallback.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.setStuckLyricFallback(this, checked);
            MusicStateStore.reloadLyrics(this);
        });
        lyricCard.addView(stuckFallback);
        MaterialSwitch compositeIdentity = toggle("从歌手栏综合识别歌名（蓝牙/未知通道）",
                "歌名栏被播放器写成歌词、歌手栏写成「歌名 - 歌手」时才需要；元数据本来就规范的播放器"
                        + "勾选后可能改写歌名，导致本地 .lrc 匹配不到，也会把歌名当成实时歌词显示");
        compositeIdentity.setChecked(AppPreferences.compositeIdentityFromArtist(this));
        compositeIdentity.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_COMPOSITE_IDENTITY_FROM_ARTIST, checked).apply();
        });
        lyricCard.addView(compositeIdentity);
        // issue #154：读取播放器自己缓存的歌词（只写全局开关；歌词读取逻辑在词库/本地歌词那边）。
        MaterialSwitch playerLyricCache = toggle("读取播放器歌词缓存",
                "把播放器自带的歌词缓存也作为歌词来源（默认关闭，不改现有词库 / 本地歌词流程）");
        playerLyricCache.setChecked(AppPreferences.playerLyricCache(this));
        playerLyricCache.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.setPlayerLyricCache(this, checked);
            AppPreferences.changed(this);
        });
        lyricCard.addView(playerLyricCache);

        // issue #153：车机开着 VPN/HTTP 代理时六个在线词库会一起返回 0 条，这里给一个直连开关。
        LinearLayout networkCard = card();
        networkCard.addView(sectionLabel("网络与代理"));
        MaterialSwitch networkDirect = toggle("网络直连（忽略系统代理）",
                "车机开着 VPN/代理时网络歌词可能全部搜不到；打开后词库请求直连");
        networkDirect.setChecked(AppPreferences.networkDirect(this));
        networkDirect.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.setNetworkDirect(this, checked);
            SafeToast.show(this, checked
                    ? "已开启网络直连：词库请求将忽略系统代理"
                    : "已关闭网络直连：词库请求恢复使用系统代理", Toast.LENGTH_SHORT);
            // 让正在显示的歌立刻按新模式重试，不用等下一首。
            MusicStateStore.reloadLyrics(this);
            refreshStatus();
        });
        networkCard.addView(networkDirect);
        TextView networkDirectNote = text(
                "只让本应用自己的 HTTP 请求（词库、更新、社区、封面）绕开系统代理；"
                        + "不会关闭 VPN 隧道，也不影响其它应用。", 12, 0xFF8392A8, false);
        networkDirectNote.setPadding(0, dp(8), 0, 0);
        networkDirectNote.setLineSpacing(0f, 1.25f);
        networkCard.addView(networkDirectNote);

        LinearLayout outputCard = card();
        outputCard.addView(sectionLabel("歌词显示开关"));
        mainOverlaySwitch = toggle("主屏悬浮窗",
                "可拖动；双击返回，长按锁定并穿透，点 × 恢复");
        mainOverlaySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_MAIN_OVERLAY, checked).apply();
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            AppPreferences.changed(this);
            AudioSpectrumSource.sync(this);
            LyricsDisplayService.setSettingsVisible(this, true);
        });
        outputCard.addView(mainOverlaySwitch);
        secondaryOverlaySwitch = toggle("副屏歌词", "直接在选中的非默认 Display 上创建独立悬浮层");
        secondaryOverlaySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_SECONDARY_OVERLAY, checked).apply();
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            AppPreferences.changed(this);
            AudioSpectrumSource.sync(this);
            LyricsDisplayService.setSettingsVisible(this, true);
        });
        outputCard.addView(secondaryOverlaySwitch);

        LinearLayout startupCard = card();
        startupCard.addView(sectionLabel("启动与交互"));
        launchOverlaySwitch = toggle("点击图标启动悬浮窗",
                "首次点击恢复歌词，30 秒内再点进入主界面");
        launchOverlaySwitch.setChecked(AppPreferences.launchOverlayOnIcon(this));
        launchOverlaySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_LAUNCH_OVERLAY_ON_ICON, checked)
                    .remove(AppPreferences.KEY_LAUNCH_OVERLAY_LAST_AT)
                    .apply();
        });
        startupCard.addView(launchOverlaySwitch);
        autoStartSwitch = toggle("开机 / 亮屏自启动悬浮窗",
                "重启或每次亮屏时恢复已记忆的歌词");
        autoStartSwitch.setChecked(AppPreferences.autoStartOverlays(this));
        autoStartSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_AUTO_START_OVERLAYS, checked).apply();
            if (checked) {
                boolean addedDefaultTarget = AppPreferences.ensureAutoStartOverlayTarget(this);
                AppPreferences.setServiceStoppedByUser(this, false);
                if (addedDefaultTarget && mainOverlaySwitch != null) {
                    mainOverlaySwitch.setChecked(true);
                }
            }
            LyricsDisplayService.startOrRefresh(this);
        });
        startupCard.addView(autoStartSwitch);
        MaterialSwitch returnToPlayer = toggle("轻触悬浮窗返回播放器",
                "关闭时打开歌词伴侣；无法打开播放器时会自动回到歌词伴侣");
        returnToPlayer.setChecked(AppPreferences.tapOverlayReturnsToPlayer(this));
        returnToPlayer.setOnCheckedChangeListener((button, checked) -> AppPreferences.get(this)
                .edit().putBoolean(AppPreferences.KEY_TAP_OVERLAY_RETURNS_TO_PLAYER, checked)
                .apply());
        startupCard.addView(returnToPlayer);
        // issue #152：打开指定播放器时自动拉起歌词（全局开关，默认关 + 目标播放器包名）。
        autoLaunchPlayerSwitch = toggle("打开指定播放器时自动显示歌词",
                "识别前台应用需要「使用情况访问」权限；每段前台只自动拉起一次");
        autoLaunchPlayerSwitch.setChecked(AppPreferences.autoLaunchPlayer(this));
        autoLaunchPlayerSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingUi) return;
            AppPreferences.setAutoLaunchPlayer(this, checked);
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            if (checked && !ForegroundAppDetector.hasUsageAccess(this)) {
                SafeToast.show(this,
                        "请在设置页“使用权限”中授予使用情况访问权限，否则识别不到前台播放器",
                        Toast.LENGTH_LONG);
            }
            AppPreferences.changed(this);
        });
        startupCard.addView(autoLaunchPlayerSwitch);
        MaterialButton autoLaunchPackageButton = button(autoLaunchPackageLabel(), false);
        autoLaunchPackageButton.setOnClickListener(
                v -> showAutoLaunchPackagePicker(autoLaunchPackageButton));
        LinearLayout.LayoutParams autoLaunchPackageParams =
                new LinearLayout.LayoutParams(-1, dp(48));
        autoLaunchPackageParams.topMargin = dp(10);
        startupCard.addView(autoLaunchPackageButton, autoLaunchPackageParams);
        TextView autoLaunchNote = text(
                "开关默认关闭，只对选中的播放器生效。选中播放器回到前台时自动打开主屏歌词；"
                        + "同一段前台只拉起一次，手动关掉后不会立刻再次弹出。", 12, 0xFF8392A8, false);
        autoLaunchNote.setPadding(0, dp(8), 0, 0);
        autoLaunchNote.setLineSpacing(0f, 1.25f);
        startupCard.addView(autoLaunchNote);
        addPlaybackControlToggles(startupCard);

        LinearLayout visibilityCard = card();
        visibilityCard.addView(sectionLabel("可见性与特殊输出"));
        MaterialButton visibilityRules = button("悬浮窗隐藏与自动隐藏规则", true);
        visibilityRules.setOnClickListener(v -> startActivity(
                new Intent(this, OverlayVisibilitySettingsActivity.class)));
        LinearLayout.LayoutParams visibilityRuleParams = new LinearLayout.LayoutParams(-1, dp(48));
        visibilityRuleParams.topMargin = dp(10);
        visibilityCard.addView(visibilityRules, visibilityRuleParams);

        MaterialSwitch topLyricStrip = toggle("通知栏显示歌词",
                "在桌面顶部透明显示双行歌词；需悬浮窗权限");
        topLyricStrip.setChecked(AppPreferences.topLyricStrip(this));
        outputCard.addView(topLyricStrip);
        topLyricStrip.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_TOP_LYRIC_STRIP, checked).apply();
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            AppPreferences.changed(this);
        });
        MaterialSwitch bottomSpectrum = toggle("独立底部频谱条",
                "固定在屏幕底边，不随歌词悬浮窗移动；样式与主屏显示参数一致");
        bottomSpectrum.setChecked(AppPreferences.bottomSpectrum(this));
        bottomSpectrum.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit()
                    .putBoolean(AppPreferences.KEY_BOTTOM_SPECTRUM, checked).apply();
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            AppPreferences.changed(this);
            LyricsDisplayService.startOrRefresh(this);
        });
        outputCard.addView(bottomSpectrum);
        MaterialButton statusLyricSettings = button("通知栏歌词详细设置", false);
        statusLyricSettings.setOnClickListener(v -> startActivity(
                new Intent(this, StatusLyricSettingsActivity.class)));
        LinearLayout.LayoutParams statusLyricSettingsParams = new LinearLayout.LayoutParams(-1, dp(48));
        statusLyricSettingsParams.topMargin = dp(8);
        visibilityCard.addView(statusLyricSettings, statusLyricSettingsParams);

        MaterialButton stopService = button("关闭服务并退出", false);
        stopService.setOnClickListener(v -> confirmStopServiceAndExit());
        LinearLayout.LayoutParams stopServiceParams = new LinearLayout.LayoutParams(-1, dp(48));
        stopServiceParams.topMargin = dp(12);
        startupCard.addView(stopService, stopServiceParams);

        LinearLayout screenCard = card();
        screenCard.addView(sectionLabel("副屏与位置"));
        TextView displayLabel = text("投屏屏幕", 13, 0xFF93A4B9, true);
        displayLabel.setPadding(0, dp(14), 0, dp(5));
        screenCard.addView(displayLabel);
        displaySpinner = new Spinner(this, Spinner.MODE_DIALOG);
        displaySpinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        screenCard.addView(displaySpinner, new LinearLayout.LayoutParams(-1, dp(52)));
        displayStatus = text("", 13, 0xFF8392A8, false);
        displayStatus.setPadding(0, dp(5), 0, 0);
        screenCard.addView(displayStatus);

        // Beyond the main overlay and the one secondary there was no way to drive a second extra
        // screen — a HUD next to the driving display, for instance. Any number of further
        // displays can now be switched on here, each with its own parameters.
        TextView extraLabel = text("其它屏幕同时显示", 13, 0xFF93A4B9, true);
        extraLabel.setPadding(0, dp(18), 0, 0);
        screenCard.addView(extraLabel);
        TextView extraHelp = text("更多显示器可各自显示歌词，各有一套样式与位置。",
                12, 0xFF74869D, false);
        extraHelp.setPadding(0, dp(4), 0, dp(6));
        screenCard.addView(extraHelp);
        extraDisplayHost = new LinearLayout(this);
        extraDisplayHost.setOrientation(LinearLayout.VERTICAL);
        screenCard.addView(extraDisplayHost);

        TextView joystickLabel = text("副屏位置微调", 13, 0xFF93A4B9, true);
        joystickLabel.setPadding(0, dp(16), 0, 0);
        screenCard.addView(joystickLabel);
        TextView joystickHelp = text("按住摇杆移动，松手回中。下面还可以按像素数值微调。", 12,
                0xFF74869D, false);
        joystickHelp.setPadding(0, dp(4), 0, dp(4));
        screenCard.addView(joystickHelp);
        // With several extra screens the joystick needs to know which one it is moving; with only
        // the secondary it stays the plain joystick it always was.
        joystickTargetHost = new LinearLayout(this);
        joystickTargetHost.setOrientation(LinearLayout.VERTICAL);
        screenCard.addView(joystickTargetHost);
        joystickView = new SecondaryPositionJoystickView(this);
        joystickView.setAxisMode(positionStepAxis);
        joystickView.setListener((dx, dy) -> LyricsDisplayService.moveSecondaryBy(this, joystickSlot,
                SecondaryPositionJoystickView.PositionStepMath.horizontalDelta(positionStepAxis, dx),
                SecondaryPositionJoystickView.PositionStepMath.verticalDelta(positionStepAxis, dy)));
        LinearLayout.LayoutParams joystickParams = new LinearLayout.LayoutParams(dp(148), dp(148));
        joystickParams.gravity = Gravity.CENTER_HORIZONTAL;
        screenCard.addView(joystickView, joystickParams);
        addSecondaryPositionStepper(screenCard);

        LinearLayout styleCard = card();
        styleCard.addView(sectionLabel("主屏 / 副屏 / 其它屏幕样式"));
        addStyleSelector(styleCard, "主屏悬浮窗样式", DisplaySlotRegistry.MAIN_SLOT);
        addStyleSelector(styleCard, "副屏歌词样式", DisplaySlotRegistry.SECONDARY_SLOT);
        extraStyleHost = new LinearLayout(this);
        extraStyleHost.setOrientation(LinearLayout.VERTICAL);
        styleCard.addView(extraStyleHost);
        MaterialButton fullscreenLyrics = button("全屏展示主屏样式", true);
        fullscreenLyrics.setOnClickListener(v -> startActivity(
                new Intent(this, FullscreenLyricsActivity.class)));
        LinearLayout.LayoutParams fullscreenParams = new LinearLayout.LayoutParams(-1, dp(50));
        fullscreenParams.topMargin = dp(10);
        styleCard.addView(fullscreenLyrics, fullscreenParams);
        mainRefinedSettingsButton = button("主屏 Refined Now Playing 详细设置", false);
        mainRefinedSettingsButton.setOnClickListener(v -> {
            startActivity(new Intent(this, RefinedSettingsActivity.class));
        });
        LinearLayout.LayoutParams defaultSettingsParams = new LinearLayout.LayoutParams(-1, dp(50));
        defaultSettingsParams.topMargin = dp(10);
        styleCard.addView(mainRefinedSettingsButton, defaultSettingsParams);
        secondaryRefinedSettingsButton = button("\u526f\u5c4f Refined Now Playing \u8be6\u7ec6\u8bbe\u7f6e", false);
        secondaryRefinedSettingsButton.setOnClickListener(v -> {
            startActivity(new Intent(this, RefinedSettingsActivity.class)
                    .putExtra(RefinedSettingsActivity.EXTRA_SECONDARY, true));
        });
        styleCard.addView(secondaryRefinedSettingsButton, new LinearLayout.LayoutParams(-1, dp(50)));
        mainCompactSettingsButton = button("主屏紧凑歌词详细设置", false);
        mainCompactSettingsButton.setOnClickListener(v -> startActivity(
                new Intent(this, CompactSettingsActivity.class)));
        LinearLayout.LayoutParams compactMainParams = new LinearLayout.LayoutParams(-1, dp(50));
        compactMainParams.topMargin = dp(10);
        styleCard.addView(mainCompactSettingsButton, compactMainParams);
        secondaryCompactSettingsButton = button("副屏紧凑歌词详细设置", false);
        secondaryCompactSettingsButton.setOnClickListener(v -> startActivity(
                new Intent(this, CompactSettingsActivity.class)
                        .putExtra(CompactSettingsActivity.EXTRA_SECONDARY, true)));
        styleCard.addView(secondaryCompactSettingsButton, new LinearLayout.LayoutParams(-1, dp(50)));
        mainFoliaSettingsButton = button("主屏 Folia 详细设置", false);
        mainFoliaSettingsButton.setOnClickListener(v -> startActivity(
                new Intent(this, FoliaSettingsActivity.class)));
        styleCard.addView(mainFoliaSettingsButton, new LinearLayout.LayoutParams(-1, dp(50)));
        secondaryFoliaSettingsButton = button("副屏 Folia 详细设置", false);
        secondaryFoliaSettingsButton.setOnClickListener(v -> startActivity(
                new Intent(this, FoliaSettingsActivity.class)
                        .putExtra(FoliaSettingsActivity.EXTRA_SECONDARY, true)));
        styleCard.addView(secondaryFoliaSettingsButton, new LinearLayout.LayoutParams(-1, dp(50)));
        updateRefinedSettingsVisibility();
        addDisplaySettingsLaunchers(styleCard);

        LinearLayout appearanceCard = card();
        appearanceCard.addView(sectionLabel("颜色、主题与字体"));
        addThemeSelector(appearanceCard);
        MaterialButton colors = button("歌词颜色、描边与频谱颜色", true);
        colors.setOnClickListener(v -> startActivity(new Intent(this, ColorSettingsActivity.class)));
        LinearLayout.LayoutParams colorParams = new LinearLayout.LayoutParams(-1, dp(48));
        colorParams.topMargin = dp(10);
        appearanceCard.addView(colors, colorParams);
        addGlobalFontControls(appearanceCard);

        LinearLayout updateCard = card();
        updateCard.addView(sectionLabel("应用更新"));
        updateStatus = text(localVersionText(), 13, 0xFFD8E1EE, false);
        updateStatus.setLineSpacing(0f, 1.18f);
        updateStatus.setPadding(0, dp(9), 0, dp(8));
        updateCard.addView(updateStatus);
        LinearLayout updateButtons = new LinearLayout(this);
        updateButtons.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton checkUpdate = button("检查 / 立即更新", true);
        checkUpdate.setOnClickListener(v -> checkForUpdates(true));
        updateButtons.addView(checkUpdate, weightedButton());
        MaterialButton versionHistory = button("历史版本", false);
        versionHistory.setOnClickListener(v -> openUrl(UPDATE_HISTORY_URL));
        LinearLayout.LayoutParams historyParams = weightedButton();
        historyParams.leftMargin = dp(10);
        updateButtons.addView(versionHistory, historyParams);
        updateCard.addView(updateButtons);
        // 有用户反馈「只能下载、不弹安装」：留一个手动入口，省得重新下载一遍。
        MaterialButton openDownloadedApk = button("打开已下载的安装包", false);
        openDownloadedApk.setOnClickListener(v -> AppUpdater.openDownloadedApk(this,
                message -> runOnUiThread(() -> {
                    if (updateStatus != null) updateStatus.setText(message + "\n" + localVersionText());
                })));
        LinearLayout.LayoutParams openApkParams = weightedButton();
        openApkParams.topMargin = dp(10);
        updateCard.addView(openDownloadedApk, openApkParams);
        MaterialSwitch betaChannel = toggle("加入测试版更新通道",
                "测试版是最新构建，可能不稳定；随时可以切回正式版");
        betaChannel.setChecked(UpdateChannelRules.isBeta(AppPreferences.updateChannel(this)));
        betaChannel.setOnCheckedChangeListener((button, checked) ->
                changeUpdateChannel(checked, button));
        updateCard.addView(betaChannel);

        LinearLayout openSourceCard = card();
        openSourceCard.addView(sectionLabel("开源与致谢"));
        TextView openSourceSummary = text(
                "基于 GPL-3.0 开源；Refined、AMLL、PiPWindow 与 Folia 样式参考或改编自对应开源项目。",
                13, 0xFFD8E1EE, false);
        openSourceSummary.setLineSpacing(0f, 1.2f);
        openSourceSummary.setPadding(0, dp(9), 0, dp(10));
        openSourceCard.addView(openSourceSummary);

        MaterialButton sourceRepository = button("歌词伴侣源码 · GPL-3.0", true);
        sourceRepository.setOnClickListener(v -> openUrl(SOURCE_REPOSITORY_URL));
        openSourceCard.addView(sourceRepository, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView referenceLabel = text("样式参考项目", 12, 0xFF93A4B9, true);
        referenceLabel.setPadding(0, dp(13), 0, dp(5));
        openSourceCard.addView(referenceLabel);
        MaterialButton refinedRepository = button("Refined Now Playing · MIT", false);
        refinedRepository.setOnClickListener(v -> openUrl(REFINED_REPOSITORY_URL));
        openSourceCard.addView(refinedRepository, new LinearLayout.LayoutParams(-1, dp(48)));
        MaterialButton pipWindowRepository = button("PiPWindow · GPL-3.0", false);
        pipWindowRepository.setOnClickListener(v -> openUrl(PIPWINDOW_REPOSITORY_URL));
        LinearLayout.LayoutParams pipWindowParams = new LinearLayout.LayoutParams(-1, dp(48));
        pipWindowParams.topMargin = dp(6);
        openSourceCard.addView(pipWindowRepository, pipWindowParams);
        MaterialButton amllRepository = button("Apple Music-like Lyrics · AGPL-3.0", false);
        amllRepository.setOnClickListener(v -> openUrl(AMLL_REPOSITORY_URL));
        LinearLayout.LayoutParams amllParams = new LinearLayout.LayoutParams(-1, dp(48));
        amllParams.topMargin = dp(6);
        openSourceCard.addView(amllRepository, amllParams);
        MaterialButton foliaRepository = button("Folia · AGPL-3.0", false);
        foliaRepository.setOnClickListener(v -> openUrl(FOLIA_REPOSITORY_URL));
        LinearLayout.LayoutParams foliaParams = new LinearLayout.LayoutParams(-1, dp(48));
        foliaParams.topMargin = dp(6);
        openSourceCard.addView(foliaRepository, foliaParams);
        MaterialButton notices = button("第三方开源声明", false);
        notices.setOnClickListener(v -> openUrl(thirdPartyNoticesUrl()));
        LinearLayout.LayoutParams noticesParams = new LinearLayout.LayoutParams(-1, dp(48));
        noticesParams.topMargin = dp(6);
        openSourceCard.addView(notices, noticesParams);

        LinearLayout resetCard = card();
        resetCard.addView(sectionLabel("数据与重置"));
        TextView resetSummary = text(
                "恢复显示、歌词、启动等默认设置；反馈记录保留。",
                12, 0xFF8392A8, false);
        resetSummary.setPadding(0, dp(9), 0, dp(10));
        resetCard.addView(resetSummary);
        MaterialButton resetSettings = button("恢复默认设置", false);
        resetSettings.setOnClickListener(v -> confirmResetSettings());
        resetCard.addView(resetSettings, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout communityCard = card();
        communityCard.addView(sectionLabel("社区与反馈"));
        onlineStatus = text("当前在线：正在连接…", 14, 0xFFD8E1EE, true);
        onlineStatus.setPadding(0, dp(9), 0, dp(3));
        communityCard.addView(onlineStatus);
        TextView onlinePrivacy = text("匿名安装 ID 仅用于去重。", 12,
                0xFF8392A8, false);
        onlinePrivacy.setPadding(0, 0, 0, dp(10));
        communityCard.addView(onlinePrivacy);
        MaterialButton feedback = button("意见反馈", false);
        feedback.setOnClickListener(v -> showFeedbackDialog());
        communityCard.addView(feedback, new LinearLayout.LayoutParams(-1, dp(48)));
        MaterialButton configurationShare = button("配置分享码", false);
        configurationShare.setOnClickListener(v -> showConfigurationShareDialog());
        LinearLayout.LayoutParams configurationShareParams = new LinearLayout.LayoutParams(-1, dp(48));
        configurationShareParams.topMargin = dp(10);
        communityCard.addView(configurationShare, configurationShareParams);
        MaterialButton safety = button("车机使用须知", false);
        safety.setOnClickListener(v -> showSafetyNotice());
        LinearLayout.LayoutParams safetyParams = new LinearLayout.LayoutParams(-1, dp(48));
        safetyParams.topMargin = dp(10);
        communityCard.addView(safety, safetyParams);
        addSupportControls(communityCard);

        LinearLayout stateCard = card();
        stateCard.addView(sectionLabel("音乐状态与诊断"));
        musicStatus = text("等待播放器…", 14, 0xFFD8E1EE, false);
        musicStatus.setLineSpacing(0f, 1.2f);
        musicStatus.setPadding(0, dp(9), 0, 0);
        stateCard.addView(musicStatus);
        MaterialButton rematchLyrics = button("修正歌曲信息并重新匹配", false);
        onboardingTargets.put("diagnosis", rematchLyrics);
        rematchLyrics.setOnClickListener(v -> showLyricRematchDialog());
        LinearLayout.LayoutParams rematchParams = new LinearLayout.LayoutParams(-1, dp(48));
        rematchParams.topMargin = dp(12);
        stateCard.addView(rematchLyrics, rematchParams);

        MaterialButton matchRulesButton = button("匹配规则", false);
        matchRulesButton.setOnClickListener(v ->
                startActivity(new Intent(this, MatchRuleEditorActivity.class)));
        LinearLayout.LayoutParams matchRulesParams = new LinearLayout.LayoutParams(-1, dp(48));
        matchRulesParams.topMargin = dp(10);
        stateCard.addView(matchRulesButton, matchRulesParams);

        MaterialButton matchMarketButton = button("规则市场", false);
        matchMarketButton.setOnClickListener(v ->
                startActivity(new Intent(this, MatchMarketActivity.class)));
        LinearLayout.LayoutParams matchMarketParams = new LinearLayout.LayoutParams(-1, dp(48));
        matchMarketParams.topMargin = dp(10);
        stateCard.addView(matchMarketButton, matchMarketParams);

        MaterialButton matchDiagnosticsButton = button("匹配诊断", false);
        matchDiagnosticsButton.setOnClickListener(v ->
                startActivity(new Intent(this, MatchDiagnosticsActivity.class)));
        LinearLayout.LayoutParams matchDiagnosticsParams = new LinearLayout.LayoutParams(-1, dp(48));
        matchDiagnosticsParams.topMargin = dp(10);
        stateCard.addView(matchDiagnosticsButton, matchDiagnosticsParams);

        LinearLayout settingsModeCard = buildSettingsModeCard();
        LinearLayout quickControlCard = buildQuickControlCard();
        LinearLayout displayDirectoryCard = buildDisplayDirectoryCard();

        LinearLayout homePage = sectionPage();
        homePage.addView(permissionShortcut, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout switches = conciseSettingsMode ? quickControlCard : outputCard;
        if (useSideNavigation()) {
            LinearLayout placement = sectionPage();
            addSettingsNavPlacementSelector(placement);
            placement.setVisibility(View.GONE);
            MaterialButton adjustNavigation = button("调整分类栏位置", false);
            adjustNavigation.setOnClickListener(v -> {
                boolean expand = placement.getVisibility() != View.VISIBLE;
                placement.setVisibility(expand ? View.VISIBLE : View.GONE);
                adjustNavigation.setText(expand ? "收起分类栏设置" : "调整分类栏位置");
            });
            switches.addView(adjustNavigation, new LinearLayout.LayoutParams(-1, -2));
            switches.addView(placement);
        }
        if (useSideNavigation() && getResources().getConfiguration().screenWidthDp >= 800) {
            LinearLayout dashboard = new LinearLayout(this);
            dashboard.setBaselineAligned(false);
            dashboard.addView(previewCard, new LinearLayout.LayoutParams(0, -2, 1.35f));
            LinearLayout.LayoutParams controls = new LinearLayout.LayoutParams(0, -2, 1f);
            controls.leftMargin = dp(14);
            dashboard.addView(switches, controls);
            homePage.addView(dashboard, cardMargins());
        } else {
            homePage.addView(previewCard, cardMargins());
            homePage.addView(switches, cardMargins());
        }

        LinearLayout displayPage = sectionPage();
        if (conciseSettingsMode) {
            TextView hint = text("先调整尺寸、字号与不透明度；外观和交互选项可在设置页内按分类查找。", 13,
                    0xFF8392A8, false);
            hint.setPadding(0, dp(10), 0, dp(4));
            displayPage.addView(hint);
            displayPage.addView(buildQuickDisplayCard(), cardMargins());
        } else if (useSideNavigation()) {
            LinearLayout displayColumns = new LinearLayout(this);
            displayColumns.setOrientation(LinearLayout.HORIZONTAL);
            displayColumns.setBaselineAligned(false);
            LinearLayout leftColumn = sectionPage();
            LinearLayout rightColumn = sectionPage();
            leftColumn.addView(displayDirectoryCard, cardMargins());
            leftColumn.addView(screenCard, cardMargins());
            leftColumn.addView(visibilityCard, cardMargins());
            rightColumn.addView(styleCard, cardMargins());
            rightColumn.addView(appearanceCard, cardMargins());
            displayColumns.addView(leftColumn, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams rightColumnParams =
                    new LinearLayout.LayoutParams(0, -2, 1f);
            rightColumnParams.leftMargin = dp(14);
            displayColumns.addView(rightColumn, rightColumnParams);
            displayPage.addView(displayColumns, new LinearLayout.LayoutParams(-1, -2));
        } else {
            displayPage.addView(displayDirectoryCard, cardMargins());
            displayPage.addView(screenCard, cardMargins());
            displayPage.addView(visibilityCard, cardMargins());
            displayPage.addView(styleCard, cardMargins());
            displayPage.addView(appearanceCard, cardMargins());
        }

        LinearLayout lyricsPage = sectionPage();
        lyricsPage.addView(lyricCard, cardMargins());
        lyricsPage.addView(networkCard, cardMargins());
        lyricsPage.addView(stateCard, cardMargins());
        LinearLayout systemPage = sectionPage();
        systemPage.addView(accessCard, cardMargins());
        systemPage.addView(settingsModeCard, cardMargins());
        systemPage.addView(buildResourceProfileCard(), cardMargins());
        if (conciseSettingsMode) {
            systemPage.addView(updateCard, cardMargins());
        } else {
            systemPage.addView(startupCard, cardMargins());
            systemPage.addView(communityCard, cardMargins());
            systemPage.addView(updateCard, cardMargins());
            systemPage.addView(resetCard, cardMargins());
            systemPage.addView(openSourceCard, cardMargins());
        }

        TextView footnote = text("歌词来自系统媒体信息与音乐通知；不准时可用「修正歌曲信息并重新匹配」。", 12,
                0xFF66788F, false);
        footnote.setLineSpacing(0f, 1.25f);
        LinearLayout.LayoutParams footnoteParams = new LinearLayout.LayoutParams(-1, -2);
        footnoteParams.topMargin = dp(16);
        systemPage.addView(footnote, footnoteParams);

        sectionPages.add(homePage);
        sectionPages.add(displayPage);
        sectionPages.add(lyricsPage);
        sectionPages.add(systemPage);
        for (View page : sectionPages) {
            pageHost.addView(page, new LinearLayout.LayoutParams(-1, -2));
        }

        bindSectionNavigation(shell);
        selectSection(Math.max(0, Math.min(selectedSection, sectionPages.size() - 1)));
        return shell;
    }

    private LinearLayout buildSettingsModeCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("设置模式"));
        TextView summary = text(conciseSettingsMode
                        ? "精简模式：只显示日常开关和常用入口。"
                        : "完整模式：显示全部显示、样式、颜色与系统选项。",
                13, 0xFFD8E1EE, false);
        summary.setPadding(0, dp(8), 0, dp(10));
        summary.setLineSpacing(0f, 1.18f);
        card.addView(summary);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton concise = button("精简模式", conciseSettingsMode);
        concise.setOnClickListener(v -> switchSettingsMode(true));
        row.addView(concise, weightedButton());
        MaterialButton complete = button("完整模式", !conciseSettingsMode);
        complete.setOnClickListener(v -> switchSettingsMode(false));
        LinearLayout.LayoutParams completeParams = weightedButton();
        completeParams.leftMargin = dp(10);
        row.addView(complete, completeParams);
        onboardingTargets.put("mode", row);
        card.addView(row);
        MaterialButton onboarding = button("首次使用向导", false);
        onboarding.setOnClickListener(v -> { if (this.onboarding != null) this.onboarding.start(); });
        card.addView(onboarding, new LinearLayout.LayoutParams(-1, -2));
        addSettingsUiScaleSelector(card);
        if (!useSideNavigation()) addSettingsNavPlacementSelector(card);
        return card;
    }

    /**
     * 分类栏位置控制必须放在「总览」这一页（issue #70）：车机左侧悬浮栏挡住分类栏时，「显示」那一栏
     * 本身就点不进去，控制项要是放在那儿就等于没有。总览页的按钮实测还能点。
     */
    private void addSettingsNavPlacementSelector(LinearLayout parent) {
        TextView label = sectionLabel("分类栏位置（横屏）");
        label.setPadding(0, dp(16), 0, dp(4));
        parent.addView(label);
        final String[] values = {SettingsNavLayout.SIDE_LEFT, SettingsNavLayout.SIDE_RIGHT};
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        spinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this,
                new String[]{"左侧（默认）", "右侧"}));
        String current = AppPreferences.settingsNavSide(this);
        spinner.setSelection(SettingsNavLayout.navOnRight(current) ? 1 : 0, false);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  View view, int position, long id) {
                if (values[position].equals(AppPreferences.settingsNavSide(MainActivity.this))) {
                    return;
                }
                AppPreferences.setSettingsNavSide(MainActivity.this, values[position]);
                // 就地重排，不必 recreate（那会整页黑屏闪一下）。
                applySettingsNavPlacementNow();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));

        TextView insetLabel = sectionLabel("分类栏起始留白");
        insetLabel.setPadding(0, dp(14), 0, dp(2));
        parent.addView(insetLabel);
        int currentInset = AppPreferences.settingsNavInsetDp(this);
        TextView insetValue = text(currentInset + " dp", 13, 0xFF6EE7F2, true);
        LinearLayout insetRow = new LinearLayout(this);
        insetRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        insetRow.addView(text("系统悬浮栏压住分类栏时，把它往右推开", 13, 0xFF93A4B9, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        insetRow.addView(insetValue);
        parent.addView(insetRow);
        android.widget.SeekBar seek = new android.widget.SeekBar(this);
        seek.setMax(SettingsNavLayout.MAX_MANUAL_INSET_DP);
        seek.setProgress(currentInset);
        if (Build.VERSION.SDK_INT >= 21) {
            seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
            seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFCA66));
        }
        seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress,
                                                    boolean fromUser) {
                insetValue.setText(progress + " dp");
                if (!fromUser) return;
                AppPreferences.setSettingsNavInsetDp(MainActivity.this, progress);
                applySettingsNavPlacementNow();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) { }
        });
        parent.addView(seek, new LinearLayout.LayoutParams(-1, dp(38)));

        // issue #164：整页左边距（横竖屏都生效）。分类栏在左时整页一起右移，
        // 分类栏在右 / 竖屏时只移动正文；只影响设置页，不影响悬浮歌词面板。
        TextView pageLabel = sectionLabel("页面左边距");
        pageLabel.setPadding(0, dp(14), 0, dp(2));
        parent.addView(pageLabel);
        int currentPageInset = AppPreferences.settingsPageInsetDp(this);
        TextView pageValue = text(currentPageInset + " dp", 13, 0xFF6EE7F2, true);
        LinearLayout pageRow = new LinearLayout(this);
        pageRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        pageRow.addView(text("整个设置页一起右移，遮挡时用它让开", 13, 0xFF93A4B9, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        pageRow.addView(pageValue);
        parent.addView(pageRow);
        android.widget.SeekBar pageSeek = new android.widget.SeekBar(this);
        pageSeek.setMax(SettingsNavLayout.MAX_PAGE_INSET_DP);
        pageSeek.setProgress(currentPageInset);
        if (Build.VERSION.SDK_INT >= 21) {
            pageSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF6EE7F2));
            pageSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFCA66));
        }
        pageSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress,
                                                    boolean fromUser) {
                pageValue.setText(progress + " dp");
                if (!fromUser) return;
                AppPreferences.setSettingsPageInsetDp(MainActivity.this, progress);
                applySettingsNavPlacementNow();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) { }
        });
        parent.addView(pageSeek, new LinearLayout.LayoutParams(-1, dp(38)));
        parent.addView(text("只影响设置页，不影响悬浮歌词面板。", 12, 0xFF91A1B7, true));
    }

    /** 拖动留白时立刻生效，不必等 recreate（分类栏可能正被系统栏挡着）。 */
    private void applySettingsNavPlacementNow() {
        View root = findViewById(android.R.id.content);
        if (root instanceof android.view.ViewGroup) {
            View child = ((android.view.ViewGroup) root).getChildAt(0);
            if (child != null) applySettingsNavPlacement(child);
        }
    }

    private LinearLayout buildDisplayDirectoryCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("按显示对象直达"));
        TextView summary = text("先选要改的对象；主屏与副屏的参数互不影响。",
                13, 0xFFD8E1EE, false);
        summary.setPadding(0, dp(8), 0, dp(10));
        card.addView(summary);

        LinearLayout screenRow = new LinearLayout(this);
        screenRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton main = button("主屏参数", true);
        onboardingTargets.put("display_settings", main);
        main.setOnClickListener(v -> startActivity(new Intent(this, DisplaySettingsActivity.class)
                .putExtra(DisplaySettingsActivity.EXTRA_SECONDARY, false)));
        screenRow.addView(main, weightedButton());
        MaterialButton secondary = button("副屏参数", false);
        secondary.setOnClickListener(v -> startActivity(new Intent(this, DisplaySettingsActivity.class)
                .putExtra(DisplaySettingsActivity.EXTRA_SECONDARY, true)));
        LinearLayout.LayoutParams secondaryParams = weightedButton();
        secondaryParams.leftMargin = dp(10);
        screenRow.addView(secondary, secondaryParams);
        card.addView(screenRow);

        extraDisplayDirectoryHost = new LinearLayout(this);
        extraDisplayDirectoryHost.setOrientation(LinearLayout.VERTICAL);
        card.addView(extraDisplayDirectoryHost);

        LinearLayout detailRow = new LinearLayout(this);
        detailRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton topLyric = button("顶部歌词条", false);
        topLyric.setOnClickListener(v -> startActivity(
                new Intent(this, StatusLyricSettingsActivity.class)));
        detailRow.addView(topLyric, weightedButton());
        MaterialButton colors = button("颜色与描边", false);
        colors.setOnClickListener(v -> startActivity(new Intent(this, ColorSettingsActivity.class)));
        LinearLayout.LayoutParams colorsParams = weightedButton();
        colorsParams.leftMargin = dp(10);
        detailRow.addView(colors, colorsParams);
        LinearLayout.LayoutParams detailRowParams = new LinearLayout.LayoutParams(-1, dp(48));
        detailRowParams.topMargin = dp(8);
        card.addView(detailRow, detailRowParams);

        TextView map = text("继续向下：副屏与位置 · 样式参数 · 颜色与字体 · 隐藏规则",
                12, 0xFF8392A8, false);
        map.setPadding(0, dp(10), 0, 0);
        card.addView(map);
        return card;
    }

    private void switchSettingsMode(boolean concise) {
        if (concise == conciseSettingsMode) return;
        AppPreferences.setConciseSettingsMode(this, concise);
        selectedSection = 0;
        recreate();
    }

    /** A deliberately small surface for users who only need to turn lyrics on and adjust them. */
    private LinearLayout buildQuickControlCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("歌词显示"));
        MaterialSwitch mainToggle = quickOverlayToggle("主屏悬浮歌词", AppPreferences.KEY_MAIN_OVERLAY,
                AppPreferences.mainEnabled(this), "");
        onboardingTargets.put("quick_main", mainToggle);
        card.addView(mainToggle);
        card.addView(text("副屏和顶部条可在完整模式中管理。", 12, 0xFF8392A8, false));
        MaterialButton allSettings = button("查看全部设置（颜色、样式、频谱等）", false);
        allSettings.setOnClickListener(v -> switchToCompleteDisplaySettings());
        LinearLayout.LayoutParams allSettingsParams = new LinearLayout.LayoutParams(-1, dp(48));
        allSettingsParams.topMargin = dp(8);
        card.addView(allSettings, allSettingsParams);
        return card;
    }

    private LinearLayout buildQuickDisplayCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("日常显示调整"));
        TextView summary = text("尺寸、字号和透明度是最常需要改动的参数；主屏与副屏互不影响。", 13,
                0xFFD8E1EE, false);
        summary.setPadding(0, dp(8), 0, dp(10));
        card.addView(summary);
        MaterialButton main = button("调整主屏显示", true);
        onboardingTargets.put("display_settings", main);
        main.setOnClickListener(v -> startActivity(new Intent(this, QuickDisplaySettingsActivity.class)));
        card.addView(main, new LinearLayout.LayoutParams(-1, dp(48)));
        MaterialButton visibility = button("悬浮窗隐藏与自动隐藏规则", false);
        visibility.setOnClickListener(v -> startActivity(
                new Intent(this, OverlayVisibilitySettingsActivity.class)));
        LinearLayout.LayoutParams visibilityParams = new LinearLayout.LayoutParams(-1, dp(48));
        visibilityParams.topMargin = dp(8);
        card.addView(visibility, visibilityParams);
        MaterialButton complete = button("需要更多显示设置", false);
        complete.setOnClickListener(v -> switchToCompleteDisplaySettings());
        LinearLayout.LayoutParams completeParams = new LinearLayout.LayoutParams(-1, dp(48));
        completeParams.topMargin = dp(8);
        card.addView(complete, completeParams);
        // A HUD next to the driving display is a display-object question, so it lives with the
        // per-display parameters rather than in the everyday card.
        return card;
    }

    private void switchToCompleteDisplaySettings() {
        AppPreferences.setConciseSettingsMode(this, false);
        selectedSection = 1;
        recreate();
    }

    private MaterialSwitch quickOverlayToggle(String title, String key, boolean enabled,
                                               String description) {
        MaterialSwitch toggle = toggle(title, description);
        toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(key, checked).apply();
            if (checked && !canDrawOverlays()) showPermissionHomeHint("悬浮窗");
            AppPreferences.setServiceStoppedByUser(this, false);
            AppPreferences.changed(this);
            AudioSpectrumSource.sync(this);
        });
        return toggle;
    }

    private LinearLayout sectionPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        return page;
    }

    private void bindSectionNavigation(View shell) {
        int[] ids = {R.id.nav_home, R.id.nav_display, R.id.nav_lyrics, R.id.nav_system};
        for (int index = 0; index < ids.length; index++) {
            final int section = index;
            MaterialButton item = shell.findViewById(ids[index]);
            item.setText(navigationLabel(index));
            item.setTextSize(12f);
            item.setMinWidth(0);
            item.setMinimumWidth(0);
            item.setMinHeight(0);
            item.setMinimumHeight(0);
            item.setCornerRadius(dp(16));
            item.setContentDescription("打开" + navigationLabel(index) + "分类");
            item.setOnClickListener(v -> selectSection(section));
            sectionButtons.add(item);
        }
    }

    private void selectSection(int section) {
        selectSection(section, true);
    }

    private void selectSection(int section, boolean resetScroll) {
        if (section < 0 || section >= sectionPages.size()) return;
        boolean sectionChanged = selectedSection != section;
        selectedSection = section;
        for (int index = 0; index < sectionPages.size(); index++) {
            sectionPages.get(index).setVisibility(index == section ? View.VISIBLE : View.GONE);
        }
        for (int index = 0; index < sectionButtons.size(); index++) {
            boolean selected = index == section;
            MaterialButton item = sectionButtons.get(index);
            item.setSelected(selected);
            item.setTextColor(selected ? 0xFF07111F : 0xFFA9B6C8);
            item.setBackgroundTintList(ColorStateList.valueOf(
                    selected ? 0xFF6EE7F2 : Color.TRANSPARENT));
        }
        if (sectionHeading != null) {
            sectionHeading.setVisibility(section == 0 ? View.GONE : View.VISIBLE);
            sectionHeading.setText(sectionTitle(section));
        }
        if (sectionDescription != null) {
            sectionDescription.setVisibility(section == 0 ? View.GONE : View.VISIBLE);
            sectionDescription.setText(sectionDescription(section));
        }
        if (sectionChanged && resetScroll && mainScroll != null) {
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
        }
    }

    private String sectionTitle(int section) {
        if (!conciseSettingsMode) return SECTION_TITLES[section];
        String[] titles = {"每天会用", "日常显示调整", "歌词与匹配", "权限与更新"};
        return titles[section];
    }

    private String navigationLabel(int section) {
        return SECTION_LABELS[section];
    }

    private String sectionDescription(int section) {
        if (!conciseSettingsMode) return SECTION_DESCRIPTIONS[section];
        String[] descriptions = {
                "开关主屏、副屏或顶部歌词，并快速进入日常调整",
                "调整主屏外观，或设置悬浮窗的隐藏规则",
                "选择歌词来源并查看当前播放状态",
                "完成权限、查看更新；诊断与更多选项在完整模式中提供"
        };
        return descriptions[section];
    }

    private void confirmStopServiceAndExit() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("关闭歌词服务")
                .setMessage("将移除所有悬浮歌词并停止音乐监听。若保留开机/亮屏自启动，会留下最小启动待命服务以接收亮屏事件；关闭该选项才会完全停止所有服务。")
                .setNegativeButton("取消", null)
                .setPositiveButton("关闭并退出", (dialog, which) -> stopServiceAndExit())
                .show();
    }

    private void stopServiceAndExit() {
        stoppingAndExiting = true;
        LyricsDisplayService.stopAndRememberOverlays(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) finishAndRemoveTask();
        else finish();
    }

    /**
     * One screen's style picker. Slot 0 is the main overlay, slot 1 the 副屏, and every further
     * slot an extra screen, which reads and writes its own store through {@link DisplaySlotContext}.
     */
    private void addStyleSelector(LinearLayout parent, String title, int slot) {
        final boolean secondary = slot > DisplaySlotRegistry.MAIN_SLOT;
        final Context styleContext = slot >= DisplaySlotRegistry.FIRST_EXTRA_SLOT
                ? new DisplaySlotContext(this, slot) : this;
        TextView label = text(title, 14, 0xFFD7E1EE, true);
        label.setPadding(0, dp(14), 0, dp(6));
        parent.addView(label);
        String[] labels = FoliaModeCatalog.append(new String[]{"Refined Now Playing", "Apple Music-like Lyrics",
                "歌词伴侣经典样式", "紧凑歌词", "PiPWindow", "纯净歌词", "灵动岛（胶囊）"}, true);
        String[] values = FoliaModeCatalog.append(new String[]{"refined", "amll", "default", "compact",
                "pip", "pure", "island"}, false);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        String saved = AppPreferences.overlayStyle(styleContext, secondary);
        int selection = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(saved)) selection = i;
        spinner.setSelection(selection, false);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView,
                                                 View view, int position, long id) {
                if (values[position].equals(
                        AppPreferences.overlayStyle(styleContext, secondary))) return;
                AppPreferences.setOverlayStyle(styleContext, secondary, values[position]);
                updateRefinedSettingsVisibility();
                if (!secondary) refreshPreview();
                AppPreferences.changed(MainActivity.this);
                if (!secondary) recreate();
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView help = text(secondary
                        ? (slot >= DisplaySlotRegistry.FIRST_EXTRA_SLOT
                        ? "本屏样式只影响这块屏幕。"
                        : "副屏可独立选择样式。")
                        : "经典为默认布局，Refined / AMLL / 极简为独立样式。",
                12, 0xFF74869D, false);
        help.setPadding(0, dp(5), 0, 0);
        parent.addView(help);
    }

    private void updateRefinedSettingsVisibility() {
        if (mainFoliaSettingsButton != null) {
            mainFoliaSettingsButton.setText("主屏 " + FoliaModeCatalog.labelForStyle(
                    AppPreferences.overlayStyle(this, false)) + " 详细设置");
            mainFoliaSettingsButton.setVisibility(FoliaModeCatalog.settingsVisible(
                    DisplaySlotRegistry.MAIN_SLOT, AppPreferences.overlayStyle(this, false))
                    ? View.VISIBLE : View.GONE);
        }
        if (secondaryFoliaSettingsButton != null) {
            secondaryFoliaSettingsButton.setText("副屏 " + FoliaModeCatalog.labelForStyle(
                    AppPreferences.overlayStyle(this, true)) + " 详细设置");
            secondaryFoliaSettingsButton.setVisibility(FoliaModeCatalog.settingsVisible(
                    DisplaySlotRegistry.SECONDARY_SLOT, AppPreferences.overlayStyle(this, true))
                    ? View.VISIBLE : View.GONE);
        }
        if (mainRefinedSettingsButton != null) {
            mainRefinedSettingsButton.setVisibility("refined".equals(AppPreferences.overlayStyle(this, false))
                    ? View.VISIBLE : View.GONE);
        }
        if (secondaryRefinedSettingsButton != null) {
            secondaryRefinedSettingsButton.setVisibility("refined".equals(AppPreferences.overlayStyle(this, true))
                    ? View.VISIBLE : View.GONE);
        }
        if (mainCompactSettingsButton != null) {
            mainCompactSettingsButton.setVisibility("compact".equals(AppPreferences.overlayStyle(this, false))
                    ? View.VISIBLE : View.GONE);
        }
        if (secondaryCompactSettingsButton != null) {
            secondaryCompactSettingsButton.setVisibility("compact".equals(AppPreferences.overlayStyle(this, true))
                    ? View.VISIBLE : View.GONE);
        }
        for (ExtraStyleRow row : extraStyleRows) {
            String style = AppPreferences.overlayStyle(new DisplaySlotContext(this, row.slot), true);
            row.refined.setVisibility("refined".equals(style) ? View.VISIBLE : View.GONE);
            row.compact.setVisibility("compact".equals(style) ? View.VISIBLE : View.GONE);
        }
    }

    /** One extra screen's style picker and the shortcuts that belong to the style it is on. */
    private static final class ExtraStyleRow {
        final int slot;
        final MaterialButton refined;
        final MaterialButton compact;

        ExtraStyleRow(int slot, MaterialButton refined, MaterialButton compact) {
            this.slot = slot;
            this.refined = refined;
            this.compact = compact;
        }
    }

    private void addLyricCatalogSelector(LinearLayout parent,
                                         MaterialSwitch playerCatalogFallback) {
        TextView label = text("默认匹配词库", 14, 0xFFD7E1EE, true);
        label.setPadding(0, dp(14), 0, dp(6));
        parent.addView(label);
        String[] labels = {"自动识别播放器", "网易云音乐", "QQ 音乐", "酷狗音乐", "酷我音乐", "汽水音乐", "咪咕音乐"};
        String[] values = {"auto", "netease", "qqmusic", "kugou", "kuwo", "soda", "migu"};
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        spinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        String saved = AppPreferences.lyricCatalog(this);
        int selection = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(saved)) selection = i;
        spinner.setSelection(selection, false);
        updatePlayerCatalogFallbackEnabled(playerCatalogFallback, selection != 0);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                 View view, int position, long id) {
                updatePlayerCatalogFallbackEnabled(playerCatalogFallback, position != 0);
                if (values[position].equals(AppPreferences.lyricCatalog(MainActivity.this))) return;
                AppPreferences.get(MainActivity.this).edit()
                        .putString(AppPreferences.KEY_LYRIC_CATALOG, values[position]).apply();
                MusicStateStore.reloadLyrics(MainActivity.this);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView help = text("未单独指定播放器时的默认词库：自动优先同源，无结果再依次查询。",
                12, 0xFF74869D, false);
        help.setPadding(0, dp(5), 0, 0);
        parent.addView(help);
        MaterialButton rules = button("按词库强制匹配应用", false);
        rules.setOnClickListener(v -> showPlayerLyricCatalogRulesDialog());
        LinearLayout.LayoutParams rulesParams = new LinearLayout.LayoutParams(-1, dp(46));
        rulesParams.topMargin = dp(8);
        parent.addView(rules, rulesParams);
    }

    private static void updatePlayerCatalogFallbackEnabled(MaterialSwitch view,
                                                            boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.55f);
    }

    private void showPlayerLyricCatalogRulesDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), 0, dp(4), 0);
        TextView note = text("被选中的应用只从该词库匹配，其余沿用默认规则。",
                13, 0xFF74869D, false);
        note.setLineSpacing(0f, 1.2f);
        content.addView(note);
        String[] labels = {"网易云音乐", "QQ 音乐", "酷狗音乐", "酷我音乐", "汽水音乐", "咪咕音乐"};
        String[] catalogs = {"netease", "qqmusic", "kugou", "kuwo", "soda", "migu"};
        for (int i = 0; i < catalogs.length; i++) {
            final String catalog = catalogs[i];
            final String catalogLabel = labels[i];
            MaterialButton chooseApps = button(catalogLabel + " · 选择应用", false);
            chooseApps.setOnClickListener(v -> showCatalogAppPicker(catalog, catalogLabel));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
            params.topMargin = dp(10);
            content.addView(chooseApps, params);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        new MaterialAlertDialogBuilder(this)
                .setTitle("按词库强制匹配应用")
                .setView(scroll)
                .setPositiveButton("完成", null)
                .show();
    }

    private void showCatalogAppPicker(String catalog, String catalogLabel) {
        LinearLayout loading = new LinearLayout(this);
        loading.setPadding(dp(24), dp(16), dp(24), dp(16));
        loading.addView(text("正在读取已安装应用…", 14, 0xFFD8E1EE, false));
        AlertDialog loadingDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(catalogLabel + "词库")
                .setView(loading)
                .setNegativeButton("取消", null)
                .show();
        UPDATE_EXECUTOR.execute(() -> {
            // “includePlayers” 让没有桌面入口的车机内置播放器（USB 音乐等）也能被选中，issue #200。
            List<InstalledAppListCache.AppChoice> apps = InstalledAppListCache.load(this,
                    AppPreferences.observedPlayerPackages(this), false, true);
            handler.post(() -> {
                if (loadingDialog.isShowing()) loadingDialog.dismiss();
                if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) return;
                showLoadedCatalogAppPicker(catalog, catalogLabel, apps);
            });
        });
    }

    private void showLoadedCatalogAppPicker(String catalog, String catalogLabel,
                                            List<InstalledAppListCache.AppChoice> apps) {
        Set<String> selected = new LinkedHashSet<>();
        for (InstalledAppListCache.AppChoice app : apps) {
            if (catalog.equals(AppPreferences.playerPackageLyricCatalogOverride(this,
                    app.packageName))) selected.add(app.packageName);
        }
        ListView list = new ListView(this);
        list.setDividerHeight(0);
        list.setBackgroundColor(0xFF101E31);
        AppChoiceListAdapter adapter = new AppChoiceListAdapter(this, apps, selected);
        list.setAdapter(adapter);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), 0, dp(4), 0);
        content.addView(appSearchField(adapter));
        MaterialButton manual = button("手动添加包名（含无桌面入口应用）", false);
        manual.setOnClickListener(v -> addCatalogPackage(adapter));
        LinearLayout.LayoutParams manualParams = new LinearLayout.LayoutParams(-1, dp(48));
        manualParams.topMargin = dp(8);
        content.addView(manual, manualParams);
        content.addView(list, new LinearLayout.LayoutParams(-1, dp(440)));
        new MaterialAlertDialogBuilder(this)
                .setTitle(catalogLabel + "词库 · 强制匹配")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    // 先处理勾选项（含手动添加的包名，它们可能不在 apps 里），再清理本词库的旧绑定。
                    for (String packageName : selected) {
                        AppPreferences.putPlayerPackageLyricCatalog(this, packageName, catalog);
                        // 记住包名，下次打开选择器时它仍以「已绑定」出现，可以取消勾选（issue #200）。
                        AppPreferences.rememberPlayerPackage(this, packageName);
                    }
                    for (InstalledAppListCache.AppChoice app : apps) {
                        if (selected.contains(app.packageName)) continue;
                        String current = AppPreferences.playerPackageLyricCatalogOverride(this,
                                app.packageName);
                        if (catalog.equals(current)) {
                            AppPreferences.putPlayerPackageLyricCatalog(this, app.packageName, "");
                        }
                    }
                    AppPreferences.changed(this);
                    MusicStateStore.reloadLyrics(this);
                    refreshPreview();
                    SafeToast.show(this, "已保存 " + catalogLabel + " 强制匹配应用", Toast.LENGTH_SHORT);
                })
                .show();
    }

    private void addCatalogPackage(AppChoiceListAdapter adapter) {
        TextInputEditText editor = new TextInputEditText(this);
        editor.setSingleLine(true);
        editor.setHint("例如 com.flyme.auto.localmusic.usb");
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(8), dp(24), dp(8));
        content.addView(text("输入已安装应用的准确包名；车机内置的 USB 音乐等没有桌面入口，"
                + "列表里也找不到时用它补上。", 13, 0xFFA9B6C8, false));
        content.addView(editor, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("添加已安装应用")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("添加", null)
                .create();
        dialog.setOnShowListener(v -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    InstalledAppListCache.AppChoice app = InstalledAppListCache.resolveInstalledPackage(
                            this, editor.getText() == null ? "" : editor.getText().toString());
                    if (app == null) {
                        editor.setError("未找到此包名，或不能选择歌词伴侣自身");
                        return;
                    }
                    adapter.addSelected(app);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private TextInputLayout appSearchField(AppChoiceListAdapter adapter) {
        TextInputLayout input = new TextInputLayout(this);
        input.setHint("搜索应用名称或包名");
        input.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        input.setBoxBackgroundColor(0xFF17263A);
        input.setBoxStrokeColor(0xFF6EE7F2);
        input.setHintTextColor(ColorStateList.valueOf(0xFFA9B6C8));
        TextInputEditText editor = new TextInputEditText(this);
        editor.setSingleLine(true);
        editor.setInputType(InputType.TYPE_CLASS_TEXT);
        editor.setTextColor(0xFFF3F7FC);
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count,
                                                    int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before,
                                                int count) {
                adapter.setQuery(text == null ? "" : text.toString());
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        input.addView(editor, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(6), dp(4), dp(6), dp(8));
        input.setLayoutParams(params);
        return input;
    }

    private static void updateLockscreenLyricsEnabled(MaterialSwitch view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.55f);
    }

    private void bindPreferences() {
        bindingUi = true;
        mainOverlaySwitch.setChecked(AppPreferences.mainEnabled(this));
        secondaryOverlaySwitch.setChecked(AppPreferences.secondaryEnabled(this));
        launchOverlaySwitch.setChecked(AppPreferences.launchOverlayOnIcon(this));
        autoStartSwitch.setChecked(AppPreferences.autoStartOverlays(this));
        autoLaunchPlayerSwitch.setChecked(AppPreferences.autoLaunchPlayer(this));
        bindingUi = false;
        updateRefinedSettingsVisibility();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                                      int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO || requestCode == REQUEST_BLUETOOTH_CONNECT
                || requestCode == 101) {
            AudioSpectrumSource.sync(this);
            LyricsDisplayService.startOrRefresh(this);
            refreshPreview();
            refreshStatus();
        } else if (requestCode == REQUEST_LOCAL_LYRIC_STORAGE) {
            SafeToast.show(this, LocalLyricClient.canReadManualDirectory(this)
                    ? "已授予存储读取权限，正在重新读取本地歌词"
                    : LocalLyricClient.manualDirectorySaveMessage(this), Toast.LENGTH_LONG);
            MusicStateStore.reloadLyrics(this);
        } else if (requestCode == REQUEST_FONT_STORAGE) {
            scanFontDirectory(pendingFontDirectory);
        }
    }

    private void refreshStatus() {
        boolean notificationAccess = hasNotificationAccess();
        boolean overlay = canDrawOverlays();
        MusicSnapshot track = MusicStateStore.snapshot(0);
        playbackSummary.setText(track.active
                ? (track.playing ? "正在播放" : "已暂停") + "  ·  " + track.title
                    + (track.artist.isEmpty() ? "" : "  /  " + track.artist)
                    + (track.lyricAvailable ? "  ·  已匹配" : "  ·  暂无歌词")
                : "示例歌词  ·  播放音乐后自动切换");
        permissionShortcut.setVisibility(notificationAccess && overlay ? View.GONE : View.VISIBLE);
        permissionShortcut.setText(!notificationAccess && !overlay ? "开启音乐读取和悬浮窗权限  ›"
                : !notificationAccess ? "开启音乐读取权限  ›" : "开启悬浮窗权限  ›");
        boolean recordAudio = Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean bluetooth = Build.VERSION.SDK_INT < 31
                || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
        boolean postNotifications = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        boolean usageAccess = ForegroundAppDetector.hasUsageAccess(this);
        boolean installUpdates = InstallPermission.canInstallUpdates(this);
        String listenerState = listenerState(notificationAccess);
        permissionStatus.setText("通知读取  " + (notificationAccess ? "已授权" : "未授权")
                + "     监听器  " + listenerState
                + "     悬浮窗  " + permissionState(overlay)
                + "\n录音频谱  " + permissionState(recordAudio)
                + "     蓝牙读取  " + permissionState(bluetooth)
                + "     通知显示  " + permissionState(postNotifications)
                + "\n使用情况  " + permissionState(usageAccess)
                + "     安装更新  " + permissionState(installUpdates));
        permissionStatus.setTextColor(notificationAccess && overlay
                ? 0xFF6EE7F2 : 0xFFFFCA66);
        long lastRead = MusicNotificationListener.getLastSuccessfulSessionReadElapsedMs();
        String error = MusicNotificationListener.getLastSessionError();
        if (error == null || error.trim().isEmpty()) error = "无";
        else error = error.replace('\n', ' ').replace('\r', ' ').trim();
        if (error.length() > 160) error = error.substring(0, 160) + "…";
        // issue #153：词库请求连不上且没开直连时，在诊断里提示可能是代理/VPN 拦了请求。
        String networkHint = NetworkDirectPolicy.diagnosticHint();
        musicStatus.setText(MusicStateStore.describe(this)
                + "\n通知读取：" + (notificationAccess ? "已授权" : "未授权")
                + "    监听器：" + listenerState
                + "    读取方式：" + backendDescription()
                + "\n最近成功读取会话：" + formatSessionReadAge(lastRead)
                + "    当前会话数量：" + MusicNotificationListener.getLastSessionCount()
                + "\n最近异常信息：" + error
                + (networkHint.isEmpty() ? "" : "\n" + networkHint)
                + "\n" + ResourceProfile.describe(this));
    }

    private LinearLayout buildResourceProfileCard() {
        LinearLayout panel = card();
        panel.addView(sectionLabel("低配车机模式"));
        MaterialSwitch low = toggle("所有屏幕启用低配档");
        low.setChecked(AppPreferences.lowResourceMode(this));
        low.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(AppPreferences.KEY_LOW_RESOURCE_MODE, checked).apply();
            if (previewPanel != null) previewPanel.reloadStyle();
            AppPreferences.changed(this);
        });
        panel.addView(low);
        panel.addView(text("临时将动画上限降至约 12 fps，重背景回退纯色，关闭频谱、封面取色、文字模糊和光晕，缩小封面与位图缓存。布局、字号和各项设置继续保留，关闭后恢复。",
                12, 0xFF8392A8, false));
        return panel;
    }

    private void refreshDisplayChoices() {
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        List<DisplayChoice> choices = new ArrayList<>();
        choices.add(new DisplayChoice(-1, "自动选择首个副屏"));
        if (manager != null) {
            for (Display display : manager.getDisplays()) {
                if (display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY) {
                    choices.add(new DisplayChoice(display.getDisplayId(),
                            display.getName() + "  ·  ID " + display.getDisplayId()));
                }
            }
        }
        final int connectedCount = choices.size() - 1;
        ThemedSpinnerAdapter<DisplayChoice> adapter = new ThemedSpinnerAdapter<>(this, choices);
        bindingUi = true;
        displaySpinner.setAdapter(adapter);
        int selectedId = AppPreferences.displayId(this);
        if (selectedId >= 0 && (manager == null || manager.getDisplay(selectedId) == null)) {
            Display fallback = SecondaryDisplayResolver.resolve(manager, selectedId);
            choices.add(new DisplayChoice(selectedId, "上次 ID " + selectedId + " 已离线 · "
                    + (fallback == null ? "等待副屏连接" : "自动回退到 " + displayLabel(fallback))));
            adapter.notifyDataSetChanged();
        }
        int selection = 0;
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).id == selectedId) selection = i;
        }
        displaySpinner.setSelection(selection);
        displaySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                if (bindingUi) return;
                DisplayChoice choice = choices.get(position);
                if (AppPreferences.displayId(MainActivity.this) == choice.id) return;
                AppPreferences.get(MainActivity.this).edit()
                        .putInt(AppPreferences.KEY_DISPLAY_ID, choice.id).apply();
                AppPreferences.changed(MainActivity.this);
                updateDisplayStatus(connectedCount, choice);
                refreshExtraDisplayChoices();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        bindingUi = false;
        updateDisplayStatus(connectedCount, choices.get(selection));
        refreshExtraDisplayChoices();
    }

    private void updateDisplayStatus(int count, DisplayChoice selected) {
        if (count == 0) {
            displayStatus.setText("当前未检测到副屏；接入 HDMI、虚拟屏或车机仪表屏后会自动出现。");
        } else {
            displayStatus.setText("检测到 " + count + " 块副屏 · 当前：" + selected.label);
        }
    }

    /**
     * Rows for every connected non-default display plus any saved extra screen that is currently
     * unplugged — the latter stay listed so they can be switched off or adjusted without having to
     * reconnect them. A screen that is switched off keeps its place in the list, so the slots of
     * the screens after it never move.
     */
    private void refreshExtraDisplayChoices() {
        if (extraDisplayHost == null && extraDisplayDirectoryHost == null) return;
        List<DisplaySlotRegistry.Entry> entries =
                new ArrayList<>(DisplaySlotRegistry.entries(this));
        List<Display> connected = new ArrayList<>();
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display selectedSecondary = AppPreferences.secondaryEnabled(this)
                ? SecondaryDisplayResolver.resolve(manager, AppPreferences.displayId(this)) : null;
        if (manager != null) {
            for (Display display : manager.getDisplays()) {
                if (display == null || display.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
                connected.add(display);
            }
        }

        if (extraDisplayHost != null) {
            extraDisplayHost.removeAllViews();
            // 每块屏解析一次；「已启用且已连接」的屏另外记一份快照，用来看两行是不是同一块
            // 物理屏（issue #23）。未连接的屏没有名字与分辨率，既不参与判断也不出提示。
            ExtraScreenOverlap overlap = new ExtraScreenOverlap();
            if (selectedSecondary != null) overlap.remember(selectedSecondary);
            Display[] resolved = new Display[entries.size()];
            int[] panelIndex = new int[entries.size()];
            for (int index = 0; index < entries.size(); index++) {
                resolved[index] = findConnectedDisplay(entries.get(index));
                panelIndex[index] = -1;
                if (resolved[index] != null && entries.get(index).enabled) {
                    panelIndex[index] = overlap.remember(resolved[index]);
                }
            }
            for (int index = 0; index < entries.size(); index++) {
                addExtraDisplayRow(extraDisplayHost, entries.get(index), index, resolved[index],
                        overlap.hint(panelIndex[index], resolved[index]));
            }
            for (Display display : connected) {
                if (selectedSecondary != null && display.getDisplayId() == selectedSecondary.getDisplayId()) continue;
                if (indexOfDisplay(entries, display) >= 0) continue;
                addNewDisplayRow(extraDisplayHost, display, overlap.hint(-1, display));
            }
            if (extraDisplayHost.getChildCount() == 0) {
                TextView empty = text("当前没有检测到其它屏幕；接入后会自动出现在这里。",
                        12, 0xFF8392A8, false);
                empty.setPadding(0, dp(6), 0, 0);
                extraDisplayHost.addView(empty);
            }
            String overlapNote = overlap.summary();
            if (!overlapNote.isEmpty()) {
                TextView note = text(overlapNote, 12, 0xFF74869D, false);
                note.setPadding(0, dp(8), 0, 0);
                extraDisplayHost.addView(note);
            }
        }

        if (extraDisplayDirectoryHost != null) {
            extraDisplayDirectoryHost.removeAllViews();
            for (int index = 0; index < entries.size(); index++) {
                DisplaySlotRegistry.Entry entry = entries.get(index);
                if (!entry.enabled) continue;
                int slot = DisplaySlotRegistry.slotFor(index);
                MaterialButton button = button(DisplaySlotRegistry.slotLabel(this, slot) + "参数",
                        false);
                button.setOnClickListener(v -> openSlotSettings(slot));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
                params.topMargin = dp(8);
                extraDisplayDirectoryHost.addView(button, params);
            }
        }

        refreshExtraStyleSelectors(entries);
        refreshJoystickTarget(entries);
        for (View host : new View[]{extraDisplayHost, extraDisplayDirectoryHost, extraStyleHost, joystickTargetHost}) {
            CustomFontStore.applyToViewTree(this, host);
        }
    }

    /**
     * One style picker per extra screen, each writing into that screen's own store, plus the
     * shortcut to its style-specific page while that style is selected.
     */
    private void refreshExtraStyleSelectors(List<DisplaySlotRegistry.Entry> entries) {
        if (extraStyleHost == null) return;
        extraStyleHost.removeAllViews();
        extraStyleRows.clear();
        for (int index = 0; index < entries.size(); index++) {
            DisplaySlotRegistry.Entry entry = entries.get(index);
            if (!entry.enabled) continue;
            final int slot = DisplaySlotRegistry.slotFor(index);
            String label = DisplaySlotRegistry.slotLabel(this, slot);
            addStyleSelector(extraStyleHost, label + "样式", slot);

            final Context styleContext = new DisplaySlotContext(this, slot);
            MaterialButton refined = button(label + " Refined Now Playing 详细设置", false);
            refined.setOnClickListener(v -> startActivity(
                    new Intent(this, RefinedSettingsActivity.class)
                            .putExtra(RefinedSettingsActivity.EXTRA_SECONDARY, true)
                            .putExtra(DisplaySlotContext.EXTRA_SLOT, slot)));
            LinearLayout.LayoutParams refinedParams = new LinearLayout.LayoutParams(-1, dp(50));
            refinedParams.topMargin = dp(10);
            extraStyleHost.addView(refined, refinedParams);

            MaterialButton compact = button(label + "紧凑歌词详细设置", false);
            compact.setOnClickListener(v -> startActivity(
                    new Intent(this, CompactSettingsActivity.class)
                            .putExtra(CompactSettingsActivity.EXTRA_SECONDARY, true)
                            .putExtra(DisplaySlotContext.EXTRA_SLOT, slot)));
            extraStyleHost.addView(compact, new LinearLayout.LayoutParams(-1, dp(50)));

            MaterialButton display = button(label + "显示参数", false);
            display.setOnClickListener(v -> openSlotSettings(slot));
            LinearLayout.LayoutParams displayParams = new LinearLayout.LayoutParams(-1, dp(50));
            displayParams.topMargin = dp(10);
            extraStyleHost.addView(display, displayParams);

            ExtraStyleRow row = new ExtraStyleRow(slot, refined, compact);
            extraStyleRows.add(row);
            String style = AppPreferences.overlayStyle(styleContext, true);
            refined.setVisibility("refined".equals(style) ? View.VISIBLE : View.GONE);
            compact.setVisibility("compact".equals(style) ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * The joystick moves one screen. With extra screens on, a picker says which one; the choice is
     * written into the extras list so it survives a restart, and the label follows it.
     */
    private void refreshJoystickTarget(List<DisplaySlotRegistry.Entry> entries) {
        if (joystickTargetHost == null) return;
        joystickTargetHost.removeAllViews();
        List<Integer> slots = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        slots.add(DisplaySlotRegistry.SECONDARY_SLOT);
        labels.add("副屏 / 仪表盘");
        for (int index = 0; index < entries.size(); index++) {
            if (!entries.get(index).enabled) continue;
            int slot = DisplaySlotRegistry.slotFor(index);
            slots.add(slot);
            labels.add(DisplaySlotRegistry.slotLabel(this, slot));
        }
        if (slots.size() == 1) {
            joystickSlot = DisplaySlotRegistry.SECONDARY_SLOT;
            return;
        }
        int saved = AppPreferences.joystickSlot(this);
        int selection = 0;
        for (int i = 0; i < slots.size(); i++) if (slots.get(i) == saved) selection = i;
        joystickSlot = slots.get(selection);
        TextView label = text("摇杆调整的屏幕", 13, 0xFF93A4B9, true);
        label.setPadding(0, dp(10), 0, dp(4));
        joystickTargetHost.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        spinner.setSelection(selection, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView, View view,
                                                 int position, long id) {
                joystickSlot = slots.get(position);
                AppPreferences.setJoystickSlot(MainActivity.this, joystickSlot);
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        joystickTargetHost.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    /**
     * issue #136：摇杆下方的数值微调。每次点按 / 长按 / 手输都以「相对像素」调用
     * {@link LyricsDisplayService#moveSecondaryBy}，位置持久化完全复用摇杆那一套，不另存一份。
     */
    private void addSecondaryPositionStepper(LinearLayout parent) {
        TextView stepLabel = text("副屏位置数值微调", 13, 0xFF93A4B9, true);
        stepLabel.setPadding(0, dp(16), 0, 0);
        parent.addView(stepLabel);
        TextView stepHelp = text("点按 ±1 / ±5 逐步移动，长按连续移动；每次移动立即生效并保存。"
                + "单位与摇杆相同（像素），单轴锁定同时作用于摇杆。", 12, 0xFF74869D, false);
        stepHelp.setPadding(0, dp(4), 0, dp(6));
        stepHelp.setLineSpacing(0f, 1.25f);
        parent.addView(stepHelp);

        LinearLayout axisRow = new LinearLayout(this);
        axisRow.setOrientation(LinearLayout.HORIZONTAL);
        axisRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView axisLabel = text("调整轴", 13, 0xFF93A4B9, false);
        axisRow.addView(axisLabel, new LinearLayout.LayoutParams(dp(64), -2));
        Spinner axisSpinner = new Spinner(this, Spinner.MODE_DIALOG);
        axisSpinner.setAdapter(new ThemedSpinnerAdapter<>(this,
                new String[]{"X 与 Y", "仅调整 X", "仅调整 Y"}));
        axisSpinner.setSelection(positionStepAxis, false);
        axisSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView, View view,
                                                 int position, long id) {
                if (position == positionStepAxis) return;
                positionStepAxis = position;
                if (joystickView != null) joystickView.setAxisMode(positionStepAxis);
                updatePositionAxisRows();
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        axisRow.addView(axisSpinner, new LinearLayout.LayoutParams(0, dp(48), 1f));
        parent.addView(axisRow);

        positionXRow = positionStepRow(parent, "X",
                SecondaryPositionJoystickView.PositionStepMath.AXIS_HORIZONTAL);
        positionYRow = positionStepRow(parent, "Y",
                SecondaryPositionJoystickView.PositionStepMath.AXIS_VERTICAL);

        LinearLayout directRow = new LinearLayout(this);
        directRow.setOrientation(LinearLayout.HORIZONTAL);
        directRow.setPadding(0, dp(8), 0, 0);
        MaterialButton directX = button("输入 X 位移…", false);
        directX.setOnClickListener(v -> showPositionOffsetDialog(
                SecondaryPositionJoystickView.PositionStepMath.AXIS_HORIZONTAL));
        directRow.addView(directX, new LinearLayout.LayoutParams(0, dp(44), 1f));
        MaterialButton directY = button("输入 Y 位移…", false);
        directY.setOnClickListener(v -> showPositionOffsetDialog(
                SecondaryPositionJoystickView.PositionStepMath.AXIS_VERTICAL));
        LinearLayout.LayoutParams directYParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        directYParams.leftMargin = dp(8);
        directRow.addView(directY, directYParams);
        parent.addView(directRow);
        updatePositionAxisRows();
    }

    /** 一行四个步进按钮：-5 / -1 / +1 / +5；长按连续移动。 */
    private LinearLayout positionStepRow(LinearLayout parent, String axisName, int axis) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);
        TextView name = text(axisName, 13, 0xFF93A4B9, true);
        row.addView(name, new LinearLayout.LayoutParams(dp(24), -2));
        int[] steps = {-5, -1, 1, 5};
        for (int index = 0; index < steps.length; index++) {
            MaterialButton stepButton = button((steps[index] > 0 ? "+" : "") + steps[index], false);
            LinearLayout.LayoutParams stepParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (index > 0) stepParams.leftMargin = dp(6);
            row.addView(stepButton, stepParams);
            configurePositionStepButton(stepButton, axis, steps[index]);
        }
        parent.addView(row);
        return row;
    }

    /**
     * 点按走一步；长按 380ms 后每 70ms 连续移动；按下后手指明显移动（例如只是想滚动设置页）不算点按。
     * 抬起 / 取消 / 控件销毁都会移除回调，不会在页面关掉后继续移动歌词层。
     */
    private void configurePositionStepButton(MaterialButton view, int axis, int delta) {
        final boolean[] longPressed = new boolean[1];
        final boolean[] canceled = new boolean[1];
        final float[] downX = new float[1];
        final float[] downY = new float[1];
        final Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            longPressed[0] = true;
            applyPositionStep(axis, delta);
            handler.postDelayed(repeat[0], 70L);
        };
        final Runnable startRepeat = () -> handler.postDelayed(repeat[0], 380L);
        final Runnable stopRepeat = () -> {
            handler.removeCallbacks(startRepeat);
            handler.removeCallbacks(repeat[0]);
        };
        view.setContentDescription((delta > 0 ? "向正方向移动" : "向负方向移动")
                + Math.abs(delta) + "像素");
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    longPressed[0] = false;
                    canceled[0] = false;
                    downX[0] = event.getX();
                    downY[0] = event.getY();
                    stopRepeat.run();
                    startRepeat.run();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(event.getX() - downX[0]) > dp(8)
                            || Math.abs(event.getY() - downY[0]) > dp(8)) {
                        canceled[0] = true;
                        stopRepeat.run();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    stopRepeat.run();
                    if (!longPressed[0] && !canceled[0]) applyPositionStep(axis, delta);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    stopRepeat.run();
                    return true;
                default:
                    return false;
            }
        });
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View attached) { }
            @Override public void onViewDetachedFromWindow(View detached) {
                stopRepeat.run();
            }
        });
    }

    private void updatePositionAxisRows() {
        boolean horizontalLocked = positionStepAxis
                == SecondaryPositionJoystickView.PositionStepMath.AXIS_VERTICAL;
        boolean verticalLocked = positionStepAxis
                == SecondaryPositionJoystickView.PositionStepMath.AXIS_HORIZONTAL;
        if (positionXRow != null) positionXRow.setAlpha(horizontalLocked ? 0.45f : 1f);
        if (positionYRow != null) positionYRow.setAlpha(verticalLocked ? 0.45f : 1f);
    }

    private void applyPositionStep(int axis, int delta) {
        int dx = SecondaryPositionJoystickView.PositionStepMath.horizontalDelta(positionStepAxis,
                axis == SecondaryPositionJoystickView.PositionStepMath.AXIS_HORIZONTAL ? delta : 0);
        int dy = SecondaryPositionJoystickView.PositionStepMath.verticalDelta(positionStepAxis,
                axis == SecondaryPositionJoystickView.PositionStepMath.AXIS_VERTICAL ? delta : 0);
        if (dx == 0 && dy == 0) {
            SafeToast.show(this, "当前是单轴锁定，先切换到“X 与 Y”或对应轴", Toast.LENGTH_SHORT);
            return;
        }
        if (!hasPositionTarget()) {
            SafeToast.show(this, "请先打开副屏或其它屏幕歌词，再微调位置", Toast.LENGTH_SHORT);
            return;
        }
        LyricsDisplayService.moveSecondaryBy(this, joystickSlot, dx, dy);
    }

    private boolean hasPositionTarget() {
        return AppPreferences.secondaryEnabled(this)
                || !DisplaySlotRegistry.entries(this).isEmpty();
    }

    private void showPositionOffsetDialog(int axis) {
        if (!hasPositionTarget()) {
            SafeToast.show(this, "请先打开副屏或其它屏幕歌词，再微调位置", Toast.LENGTH_SHORT);
            return;
        }
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("位移像素（可输入负数，如 -12）");
        layout.setPadding(dp(20), 0, dp(20), 0);
        TextInputEditText input = new TextInputEditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        layout.addView(input);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(axis == SecondaryPositionJoystickView.PositionStepMath.AXIS_HORIZONTAL
                        ? "按像素移动 X" : "按像素移动 Y")
                .setView(layout)
                .setNegativeButton("取消", null)
                .setPositiveButton("移动", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    int offset;
                    try {
                        offset = SecondaryPositionJoystickView.PositionStepMath.parseInputOffset(
                                input.getText() == null ? "" : input.getText().toString());
                    } catch (NumberFormatException error) {
                        layout.setError("请输入整数像素（例：-12）");
                        return;
                    }
                    applyPositionStep(axis, offset);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    /** issue #152：按钮文案跟着保存的播放器包名走；未安装时退回显示包名。 */
    private String autoLaunchPackageLabel() {
        String packageName = AppPreferences.autoLaunchPackage(this);
        if (packageName.isEmpty()) return "选择要自动拉起歌词的播放器（未选择）";
        InstalledAppListCache.AppChoice installed =
                InstalledAppListCache.resolveInstalledPackage(this, packageName);
        if (installed == null) return "已选播放器：" + packageName + "（未安装）";
        return "已选播放器：" + installed.label;
    }

    private void showForegroundThemeRule() {
        UPDATE_EXECUTOR.execute(() -> {
            List<InstalledAppListCache.AppChoice> apps;
            try {
                apps = InstalledAppListCache.load(this,
                        java.util.Collections.singleton(AppPreferences.get(this).getString(ThemeEnvironment.PACKAGE, "")));
            } catch (RuntimeException error) {
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) SafeToast.show(this, "读取应用列表失败，请稍后重试", Toast.LENGTH_LONG);
                });
                return;
            }
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                Set<String> selected = new LinkedHashSet<>();
                selected.add(AppPreferences.get(this).getString(ThemeEnvironment.PACKAGE, ""));
                AppChoiceListAdapter adapter = new AppChoiceListAdapter(this, apps, selected);
                ListView list = new ListView(this);
                list.setAdapter(adapter);
                LinearLayout content = new LinearLayout(this);
                content.setOrientation(LinearLayout.VERTICAL);
                content.addView(text("在所选应用前台时固定使用指定配色，多选时取列表第一个。此规则不读取导航应用自身的昼夜状态；"
                        + "其它前台或权限不可用时回落到日出日落、固定时段或系统。", 14, 0xFFD8E1EE, false));
                content.addView(appSearchField(adapter));
                content.addView(list, new LinearLayout.LayoutParams(-1, dp(320)));
                new MaterialAlertDialogBuilder(this).setTitle("前台应用昼夜规则").setView(content)
                        .setNeutralButton("使用情况访问", (dialog, which) -> openUsageAccessSettings())
                        .setNegativeButton("清除规则", (dialog, which) -> {
                            AppPreferences.get(this).edit().remove(ThemeEnvironment.PACKAGE).apply();
                            AppPreferences.changed(this);
                        }).setPositiveButton("选择配色", (dialog, which) -> {
                            String chosen = "";
                            for (InstalledAppListCache.AppChoice app : apps) {
                                if (selected.contains(app.packageName)) { chosen = app.packageName; break; }
                            }
                            if (chosen.isEmpty()) return;
                            final String target = chosen;
                            new MaterialAlertDialogBuilder(this).setTitle("该应用前台时使用")
                                    .setItems(new String[]{"白天配色", "夜晚配色"}, (ignored, index) -> {
                                        AppPreferences.get(this).edit().putString(ThemeEnvironment.PACKAGE, target)
                                                .putString(ThemeEnvironment.MODE, index == 0 ? "light" : "dark").apply();
                                        AppPreferences.changed(this);
                                    }).show();
                        }).show();
            });
        });
    }

    private void showAutoLaunchPackagePicker(MaterialButton target) {
        LinearLayout loading = new LinearLayout(this);
        loading.setPadding(dp(24), dp(16), dp(24), dp(16));
        loading.addView(text("正在读取已安装应用…", 14, 0xFFD8E1EE, false));
        AlertDialog loadingDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("自动拉起歌词")
                .setView(loading)
                .setNegativeButton("取消", null)
                .show();
        Set<String> retained = new LinkedHashSet<>();
        String current = AppPreferences.autoLaunchPackage(this);
        if (!current.isEmpty()) retained.add(current);
        UPDATE_EXECUTOR.execute(() -> {
            List<InstalledAppListCache.AppChoice> apps;
            try {
                apps = InstalledAppListCache.load(this, retained);
            } catch (Throwable error) {
                handler.post(() -> {
                    if (loadingDialog.isShowing()) loadingDialog.dismiss();
                    if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) return;
                    SafeToast.show(this, "读取已安装应用失败：" + error.getClass().getSimpleName(),
                            Toast.LENGTH_LONG);
                });
                return;
            }
            handler.post(() -> {
                if (loadingDialog.isShowing()) loadingDialog.dismiss();
                if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) return;
                showLoadedAutoLaunchPackagePicker(target, apps);
            });
        });
    }

    private void showLoadedAutoLaunchPackagePicker(MaterialButton target,
                                                   List<InstalledAppListCache.AppChoice> apps) {
        String current = AppPreferences.autoLaunchPackage(this);
        Set<String> selected = new LinkedHashSet<>();
        if (!current.isEmpty()) selected.add(current);
        ListView list = new ListView(this);
        list.setDividerHeight(0);
        list.setBackgroundColor(0xFF101E31);
        AppChoiceListAdapter adapter = new AppChoiceListAdapter(this, apps, selected);
        list.setAdapter(adapter);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), 0, dp(4), 0);
        content.addView(appSearchField(adapter));
        TextView note = text("只能记住一个播放器；勾选多个时取列表里第一个。", 12, 0xFF8392A8, false);
        note.setPadding(dp(4), dp(4), dp(4), dp(6));
        content.addView(note);
        content.addView(list, new LinearLayout.LayoutParams(-1, dp(420)));
        new MaterialAlertDialogBuilder(this)
                .setTitle("选择要自动拉起歌词的播放器")
                .setView(content)
                .setNegativeButton("取消", null)
                .setNeutralButton("清除选择", (dialog, which) -> {
                    AppPreferences.setAutoLaunchPackage(this, "");
                    AppPreferences.changed(this);
                    target.setText(autoLaunchPackageLabel());
                })
                .setPositiveButton("保存", (dialog, which) -> {
                    String chosen = "";
                    for (InstalledAppListCache.AppChoice app : apps) {
                        if (selected.contains(app.packageName)) {
                            chosen = app.packageName;
                            break;
                        }
                    }
                    AppPreferences.setAutoLaunchPackage(this, chosen);
                    AppPreferences.changed(this);
                    target.setText(autoLaunchPackageLabel());
                    SafeToast.show(this, chosen.isEmpty()
                            ? "已清除自动拉起的播放器"
                            : "已保存：" + autoLaunchPackageLabel(), Toast.LENGTH_SHORT);
                })
                .show();
    }

    private void addExtraDisplayRow(LinearLayout host, DisplaySlotRegistry.Entry entry, int index,
                                    Display display, String overlapHint) {
        String label = display != null ? displayLabel(display) + overlapHint
                : entry.describe() + "（未连接）";
        LinearLayout row = extraDisplayRow(label, entry.enabled,
                checked -> setExtraDisplayEnabled(index, null, checked));
        host.addView(row);
        if (entry.enabled) {
            int slot = DisplaySlotRegistry.slotFor(index);
            MaterialButton params = button("调整“" + DisplaySlotRegistry.slotLabel(this, slot)
                    + "”的样式与位置", false);
            params.setOnClickListener(v -> openSlotSettings(slot));
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(42));
            buttonParams.topMargin = dp(2);
            host.addView(params, buttonParams);
        }
    }

    private void addNewDisplayRow(LinearLayout host, Display display, String overlapHint) {
        String label = displayLabel(display) + "（未显示歌词）" + overlapHint;
        host.addView(extraDisplayRow(label, false,
                checked -> setExtraDisplayEnabled(-1, display, checked)));
    }

    /** 一行屏幕的标签：名字加显示 ID，和「投屏屏幕」下拉里的写法一致。 */
    private static String displayLabel(Display display) {
        return display.getName() + "  ·  ID " + display.getDisplayId();
    }

    /**
     * 一块屏的名字与分辨率快照；判断本身由不依赖 Android 类型的 DisplayIdentity 完成。
     *
     * <p>{@code getRealMetrics} 在新 SDK 上标了过时，但它是 minSdk 19 上不必为投屏通道新建 Context
     * 的取法，也不会因为某块屏不让建 Context 而失败；与仓库里其它量屏幕尺寸的地方一致。
     */
    private static DisplayIdentity.Screen panelOf(Display display) {
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        return new DisplayIdentity.Screen(display.getName(), metrics.widthPixels,
                metrics.heightPixels, metrics.densityDpi, display.getDisplayId());
    }

    /**
     * 「已启用且已连接」的屏幕清单，用来在两行之间认出同一块物理屏（issue #23）。
     *
     * <p>有的车机把同一块屏暴露成多个 Display（投屏通道，如 {@code ..._0} 与 {@code ..._1}）。
     * 两块都开启只会在同一块屏上叠两层歌词；这里只提示，不合并、不隐藏，也不写任何设置，用户想
     * 两块一起开仍然可以。每次刷新列表都重建，全是纯计算，不弹 Toast。
     */
    private static final class ExtraScreenOverlap {
        private final List<DisplayIdentity.Screen> panels = new ArrayList<>();
        private final List<String> labels = new ArrayList<>();

        /** 记下一块已启用的屏，返回它在清单里的下标（判断时用来跳过它自己）。 */
        int remember(Display display) {
            panels.add(panelOf(display));
            labels.add(displayLabel(display));
            return panels.size() - 1;
        }

        /**
         * 这一行的重叠提示。
         *
         * @param self   该行在清单里的下标，-1 表示它本身还没启用
         * @param display 该行连接的屏幕，未连接时为 null（不猜）
         */
        String hint(int self, Display display) {
            if (display == null) return "";
            DisplayIdentity.Screen panel = panelOf(display);
            for (int index = 0; index < panels.size(); index++) {
                if (index == self) continue;
                String reason = DisplayIdentity.duplicateReason(panel, panels.get(index));
                if (reason.isEmpty()) continue;
                return " · 可能是同一块屏（与「" + labels.get(index) + "」" + reason + "）";
            }
            return "";
        }

        /** 已启用的屏幕里互相疑似同一块时的列表说明；没有重叠、或只有一块屏时返回空串。 */
        String summary() {
            boolean[] involved = new boolean[panels.size()];
            String reason = "";
            int count = 0;
            for (int left = 0; left < panels.size(); left++) {
                for (int right = left + 1; right < panels.size(); right++) {
                    String found = DisplayIdentity.duplicateReason(panels.get(left),
                            panels.get(right));
                    if (found.isEmpty()) continue;
                    if (reason.isEmpty()) reason = found;
                    involved[left] = true;
                    involved[right] = true;
                }
            }
            for (boolean hit : involved) {
                if (hit) count++;
            }
            if (count == 0) return "";
            return "检测到 " + count + " 块屏幕疑似同一块（" + reason + "），建议只留一块。";
        }
    }

    /** One screen row: its name plus the switch that turns its own overlay on or off. */
    private LinearLayout extraDisplayRow(String label, boolean checked,
                                         BooleanConsumer onChanged) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView name = text(label, 13, 0xFFD8E1EE, false);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        MaterialSwitch toggle = new MaterialSwitch(this);
        toggle.setChecked(checked);
        toggle.setContentDescription(label);
        toggle.setOnCheckedChangeListener((button, value) -> {
            if (bindingUi) return;
            onChanged.accept(value);
        });
        row.addView(toggle);
        return row;
    }

    /**
     * @param index   position of an existing entry, or -1 when {@code display} is being added
     * @param display the connected screen being added, or null when switching an entry off
     */
    private void setExtraDisplayEnabled(int index, Display display, boolean enabled) {
        List<DisplaySlotRegistry.Entry> entries =
                new ArrayList<>(DisplaySlotRegistry.entries(this));
        Display candidate = display != null ? display
                : index >= 0 && index < entries.size() ? findConnectedDisplay(entries.get(index)) : null;
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display selectedSecondary = AppPreferences.secondaryEnabled(this)
                ? SecondaryDisplayResolver.resolve(manager, AppPreferences.displayId(this)) : null;
        if (enabled && candidate != null && selectedSecondary != null
                && candidate.getDisplayId() == selectedSecondary.getDisplayId()) {
            SafeToast.show(this, "此屏幕已作为副屏显示歌词，无需重复开启", Toast.LENGTH_LONG);
            refreshExtraDisplayChoices();
            return;
        }
        if (index >= 0 && index < entries.size()) {
            entries.set(index, entries.get(index).withEnabled(enabled));
        } else if (enabled && display != null) {
            int existing = indexOfDisplay(entries, display);
            if (existing >= 0) {
                entries.set(existing, entries.get(existing).withEnabled(true));
            } else {
                entries.add(DisplaySlotRegistry.of(display));
            }
        }
        DisplaySlotRegistry.putEntries(this, entries);
        AppPreferences.changed(this);
        refreshExtraDisplayChoices();
        SafeToast.show(this, enabled ? "已在该屏幕显示歌词" : "已在该屏幕关闭歌词",
                Toast.LENGTH_SHORT);
    }

    private Display findConnectedDisplay(DisplaySlotRegistry.Entry entry) {
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        return DisplaySlotRegistry.resolve(entry, manager);
    }

    private int indexOfDisplay(List<DisplaySlotRegistry.Entry> entries, Display display) {
        // 先按 id 认：两块同名屏（哈弗 H6 的「HDMI 屏幕」id 1 / id 2）时，光比名字会把第二块认成
        // 第一块，于是它永远加不进列表（issue #71）。名字只在「这一屏的名字的唯一一块」时才作数。
        int sameNameCount = 0;
        for (Display candidate : displaysSnapshot()) {
            if (candidate != null && display.getName().equals(candidate.getName())) {
                sameNameCount++;
            }
        }
        for (int index = 0; index < entries.size(); index++) {
            DisplaySlotRegistry.Entry entry = entries.get(index);
            if (display.getDisplayId() == entry.displayId) return index;
        }
        if (sameNameCount > 1) return -1;
        for (int index = 0; index < entries.size(); index++) {
            if (display.getName().equals(entries.get(index).name)) return index;
        }
        return -1;
    }

    /** 当前挂着的显示器快照（不含默认屏），用于判断某一屏的名字是否唯一。 */
    private java.util.List<Display> displaysSnapshot() {
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (manager == null) return java.util.Collections.emptyList();
        java.util.List<Display> result = new java.util.ArrayList<>();
        for (Display candidate : manager.getDisplays()) {
            if (candidate == null || candidate.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            result.add(candidate);
        }
        return result;
    }

    /** Opens the parameter page of one screen: 0 = 主屏, 1 = 副屏, 2+ = an extra screen. */
    private void openSlotSettings(int slot) {
        startActivity(new Intent(this, DisplaySettingsActivity.class)
                .putExtra(DisplaySettingsActivity.EXTRA_SECONDARY,
                        slot > DisplaySlotRegistry.MAIN_SLOT)
                .putExtra(DisplaySlotContext.EXTRA_SLOT, slot));
    }

    private void addPlaybackControlToggles(LinearLayout parent) {
        TextView label = sectionLabel("主屏播放控制按键");
        label.setPadding(0, dp(18), 0, dp(3));
        parent.addView(label);
        parent.addView(text("仅影响主屏；副屏按键在副屏显示设置中单独调整。", 12, 0xFF8392A8, false));
        addPlaybackControlToggle(parent, "显示上一首按键",
                AppPreferences.KEY_SHOW_PREVIOUS_BUTTON,
                AppPreferences.showPreviousButton(this));
        addPlaybackControlToggle(parent, "显示暂停/播放按键",
                AppPreferences.KEY_SHOW_PLAY_PAUSE_BUTTON,
                AppPreferences.showPlayPauseButton(this));
        addPlaybackControlToggle(parent, "显示下一首按键",
                AppPreferences.KEY_SHOW_NEXT_BUTTON,
                AppPreferences.showNextButton(this));
    }

    private void addThemeSelector(LinearLayout parent) {
        TextView label = sectionLabel("悬浮歌词深浅色环境");
        label.setPadding(0, dp(16), 0, dp(4));
        parent.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        String[] labels = {"\u8ddf\u968f\u7cfb\u7edf", "\u767d\u5929", "\u591c\u665a"};
        String[] values = {"auto", "light", "dark"};
        spinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        String current = AppPreferences.themeMode(this);
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                spinner.setSelection(i, false);
                break;
            }
        }
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  View view, int position, long id) {
                if (values[position].equals(AppPreferences.themeMode(MainActivity.this))) return;
                AppPreferences.setThemeMode(MainActivity.this, values[position]);
                // 时间段开关打开时按当前时间换算成白天/夜晚，再交给 Material 主题（issue #34）。
                LyricsCompanionApp.applyMaterialTheme(
                        AppPreferences.resolvedThemeMode(MainActivity.this));
                AppPreferences.changed(MainActivity.this);
                refreshStatus();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView mainThemeNote = text("只影响悬浮歌词与自动歌词色，主界面固定黑色。", 12,
                0xFF74869D, false);
        mainThemeNote.setPadding(0, dp(3), 0, dp(2));
        parent.addView(mainThemeNote);
        MaterialSwitch solar = toggle("按当地日出日落切换", "跟随系统档生效；无可用位置时使用下方固定时段");
        solar.setChecked(AppPreferences.get(this).getBoolean(ThemeEnvironment.SOLAR, false));
        solar.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(ThemeEnvironment.SOLAR, checked).apply();
            Object tag = button.getTag();
            if (tag instanceof View[]) for (View row : (View[]) tag) {
                row.setVisibility(checked || AppPreferences.themeScheduleEnabled(this) ? View.VISIBLE : View.GONE);
            }
            if (checked && Build.VERSION.SDK_INT >= 23 && !ThemeEnvironment.hasLocationAccess(this)) {
                requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 2423);
            }
            AppPreferences.changed(this);
        });
        parent.addView(solar);
        parent.addView(text("仅读取系统最近 24 小时的位置，不主动启动 GPS、不保存或上传坐标。"
                + "没有位置时可先打开地图定位。以下应用规则优先于日出日落和固定时段。", 12, 0xFF74869D, false));
        MaterialButton themeApp = button("设置前台应用昼夜规则", false);
        themeApp.setOnClickListener(v -> showForegroundThemeRule());
        parent.addView(themeApp, new LinearLayout.LayoutParams(-1, -2));

        // 可选的时间段（issue #34）：打开后按下面的深色时段自动切换；关掉就按上面的模式判断，
        // 「跟随系统」即由系统的深浅色决定。
        MaterialSwitch schedule = toggle("按时间段自动切换深浅色",
                "按下面时段用夜晚配色，其余时间用白天配色");
        View startGroup = addThemeScheduleHour(parent, "深色开始（整点）", true);
        View endGroup = addThemeScheduleHour(parent, "深色结束（整点）", false);
        View[] scheduleRows = { startGroup, endGroup };
        solar.setTag(scheduleRows);
        schedule.setChecked(AppPreferences.themeScheduleEnabled(this));
        schedule.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.setThemeScheduleEnabled(MainActivity.this, checked);
            for (View row : scheduleRows) {
                row.setVisibility(checked || solar.isChecked() ? View.VISIBLE : View.GONE);
            }
            LyricsCompanionApp.applyMaterialTheme(
                    AppPreferences.resolvedThemeMode(MainActivity.this));
            AppPreferences.changed(MainActivity.this);
        });
        parent.addView(schedule);
        for (View row : scheduleRows) {
            row.setVisibility(schedule.isChecked() || solar.isChecked() ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * 时间段配色的起止整点下拉（issue #34）；跨零点（如 19 → 7）按深色时段处理。
     *
     * @return the group holding the label and the spinner, so the switch above can hide it
     */
    private View addThemeScheduleHour(LinearLayout parent, String title, boolean start) {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        TextView label = text(title, 13, 0xFF93A4B9, true);
        label.setPadding(0, dp(8), 0, 0);
        group.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        String[] hours = new String[24];
        for (int hour = 0; hour < 24; hour++) {
            hours[hour] = String.format(java.util.Locale.ROOT, "%02d:00", hour);
        }
        spinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, hours));
        int selected = (start ? AppPreferences.themeScheduleStartMinute(this)
                : AppPreferences.themeScheduleEndMinute(this)) / 60;
        spinner.setSelection(Math.max(0, Math.min(23, selected)), false);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  View view, int position, long id) {
                int minute = position * 60;
                int stored = start ? AppPreferences.themeScheduleStartMinute(MainActivity.this)
                        : AppPreferences.themeScheduleEndMinute(MainActivity.this);
                if (stored == minute) return;
                if (start) AppPreferences.setThemeScheduleStartMinute(MainActivity.this, minute);
                else AppPreferences.setThemeScheduleEndMinute(MainActivity.this, minute);
                LyricsCompanionApp.applyMaterialTheme(
                        AppPreferences.resolvedThemeMode(MainActivity.this));
                AppPreferences.changed(MainActivity.this);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        group.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
        if (!start) {
            TextView note = text("深色开始与结束相同表示不启用该时段（始终白天）。", 12,
                    0xFF74869D, false);
            note.setPadding(0, dp(3), 0, 0);
            group.addView(note);
        }
        parent.addView(group);
        return group;
    }

    /** Enlarges controls on low-density automotive screens without affecting lyric typography. */
    private void addSettingsUiScaleSelector(LinearLayout parent) {
        TextView label = sectionLabel("设置界面缩放");
        label.setPadding(0, dp(16), 0, dp(4));
        parent.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        String[] labels = {"标准（100%）", "大号（150%）", "特大（200%）"};
        int[] values = {100, 150, 200};
        spinner.setPopupBackgroundDrawable(solid(0xFF132238, 14));
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        int current = AppPreferences.settingsUiScale(this);
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                spinner.setSelection(i, false);
                break;
            }
        }
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  View view, int position, long id) {
                if (values[position] == AppPreferences.settingsUiScale(MainActivity.this)) return;
                AppPreferences.setSettingsUiScale(MainActivity.this, values[position]);
                recreate();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView note = text("只放大设置页文字与控件，不改变歌词字号。", 12,
                0xFF74869D, false);
        note.setPadding(0, dp(3), 0, dp(2));
        parent.addView(note);
    }

    private void addDisplaySettingsLaunchers(LinearLayout parent) {
        TextView label = sectionLabel("显示参数");
        label.setPadding(0, dp(18), 0, dp(4));
        parent.addView(label);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton main = button("主屏显示参数", true);
        main.setOnClickListener(v -> startActivity(new Intent(this, DisplaySettingsActivity.class)
                .putExtra(DisplaySettingsActivity.EXTRA_SECONDARY, false)));
        row.addView(main, weightedButton());
        MaterialButton secondary = button("副屏显示参数", false);
        secondary.setOnClickListener(v -> startActivity(new Intent(this, DisplaySettingsActivity.class)
                .putExtra(DisplaySettingsActivity.EXTRA_SECONDARY, true)));
        LinearLayout.LayoutParams secondaryParams = weightedButton();
        secondaryParams.leftMargin = dp(10);
        row.addView(secondary, secondaryParams);
        parent.addView(row);
    }

    private void addPlaybackControlToggle(LinearLayout parent, String title, String key,
                                          boolean initial) {
        MaterialSwitch toggle = toggle(title, "关闭后按键和对应触控操作都会隐藏");
        toggle.setChecked(initial);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.putDisplayBoolean(this, false, key, checked);
            refreshPreview();
            AppPreferences.changed(this);
        });
        parent.addView(toggle);
    }

    /** A switch that shows only its title, without a description under it. */
    private MaterialSwitch toggle(String title) {
        return toggle(title, "");
    }

    private MaterialSwitch toggle(String title, String subtitle) {
        MaterialSwitch view = new MaterialSwitch(this);
        view.setText(subtitle == null || subtitle.isEmpty() ? title : title + "\n" + subtitle);
        view.setTextColor(0xFFF3F7FC);
        view.setTextSize(14f);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(0, dp(12), 0, dp(6));
        view.setLineSpacing(0f, 1.15f);
        return view;
    }

    private void addSupportControls(LinearLayout parent) {
        MaterialSwitch crashUpload = toggle("自动上传闪退诊断",
                "含设备与播放器信息，不含歌词正文与设备标识；默认关闭");
        crashUpload.setChecked(AppPreferences.get(this).getBoolean(
                AppPreferences.KEY_DIAGNOSTIC_UPLOAD_ENABLED, false));
        crashUpload.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.get(this).edit().putBoolean(
                    AppPreferences.KEY_DIAGNOSTIC_UPLOAD_ENABLED, checked).apply();
            if (checked) CommunityClient.uploadPendingCrashAsync(this, null);
        });
        parent.addView(crashUpload);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton snapshot = button("上传诊断快照", true);
        snapshot.setOnClickListener(v -> uploadDiagnosticSnapshot());
        actions.addView(snapshot, weightedButton());
        MaterialButton replies = button("查看反馈回复", false);
        replies.setOnClickListener(v -> showFeedbackReplies());
        LinearLayout.LayoutParams repliesParams = weightedButton();
        repliesParams.leftMargin = dp(10);
        actions.addView(replies, repliesParams);
        parent.addView(actions);
        feedbackReplyStatus = text("反馈回复：正在检查…", 12, 0xFF8392A8, false);
        feedbackReplyStatus.setPadding(0, dp(8), 0, 0);
        parent.addView(feedbackReplyStatus);
        MaterialButton faq = button("常见问题 FAQ", false);
        faq.setOnClickListener(v -> showFaqPanel());
        LinearLayout.LayoutParams faqParams = new LinearLayout.LayoutParams(-1, dp(48));
        faqParams.topMargin = dp(10);
        parent.addView(faq, faqParams);
    }

    private void showFaqPanel() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), dp(2), dp(4), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("常见问题")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .create();
        renderFaq(content, FaqClient.cached(this), "正在从服务器同步 FAQ…");
        dialog.show();
        FaqClient.fetchAsync(this, result -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || !dialog.isShowing()) return;
            renderFaq(content, result.document,
                    result.refreshed ? "已同步最新 FAQ" : result.document == null
                            ? "服务器暂时无法连接，暂无本地缓存" : "当前显示本地缓存，服务器暂时无法连接");
        }));
    }

    private void renderFaq(LinearLayout content, FaqClient.FaqDocument document, String status) {
        content.removeAllViews();
        TextView state = text(status + (document != null && !document.updatedAt.isEmpty()
                        ? "\n更新时间：" + document.updatedAt : ""),
                12, themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant,
                        0xFF8392A8), false);
        state.setLineSpacing(0f, 1.2f);
        state.setPadding(0, 0, 0, dp(12));
        content.addView(state);
        if (document == null) {
            TextView empty = text("暂时没有可显示的 FAQ，请稍后重试。", 14,
                    themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant,
                            0xFF8392A8), false);
            content.addView(empty);
            return;
        }
        for (FaqClient.Item item : document.items) {
            TextView question = text(item.question, 16,
                    themeColor(com.google.android.material.R.attr.colorOnSurface, 0xFFF2F6FB), true);
            question.setPadding(0, dp(8), 0, dp(6));
            content.addView(question);
            if (!item.answer.isEmpty()) {
                TextView answer = text(item.answer, 14,
                        themeColor(com.google.android.material.R.attr.colorOnSurface, 0xFFD8E1EE), false);
                answer.setLineSpacing(0f, 1.2f);
                content.addView(answer);
            }
            for (FaqClient.Instruction instruction : item.instructions) {
                TextView title = text(instruction.title, 13,
                        themeColor(com.google.android.material.R.attr.colorPrimary, 0xFF6EE7F2), true);
                title.setPadding(0, dp(10), 0, dp(4));
                content.addView(title);
                addFaqCommand(content, instruction.command);
            }
            if (!item.note.isEmpty()) {
                TextView note = text(item.note, 12,
                        themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant,
                                0xFF8392A8), false);
                note.setLineSpacing(0f, 1.2f);
                note.setPadding(0, dp(8), 0, dp(4));
                content.addView(note);
            }
        }
    }

    private void addFaqCommand(LinearLayout parent, String command) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView value = text(command, 12,
                themeColor(com.google.android.material.R.attr.colorOnSurface, 0xFFF2F6FB), false);
        value.setTextIsSelectable(true);
        value.setTypeface(android.graphics.Typeface.MONOSPACE);
        value.setLineSpacing(0f, 1.1f);
        value.setPadding(dp(10), dp(8), dp(10), dp(8));
        value.setBackground(solid(0xFF25364D, 8));
        row.addView(value, new LinearLayout.LayoutParams(0, -2, 1f));
        MaterialButton copy = button("复制", false);
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("FAQ 命令", command));
            SafeToast.show(this, "命令已复制", Toast.LENGTH_SHORT);
        });
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(dp(64), dp(44));
        copyParams.leftMargin = dp(8);
        row.addView(copy, copyParams);
        parent.addView(row);
    }

    private void uploadDiagnosticSnapshot() {
        if (VersionStatus.warnBeforeFeedback(this, this::uploadDiagnosticSnapshot)) return;
        String feedbackId = AppPreferences.lastFeedbackId(this);
        if (!feedbackId.isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("关联诊断快照")
                    .setMessage("最近提交的反馈编号为 " + shortId(feedbackId)
                            + "。是否把这次诊断快照关联到它？")
                    .setNegativeButton("不关联上传", (dialog, which) -> uploadDiagnosticSnapshotFor(""))
                    .setPositiveButton("关联上传", (dialog, which) -> uploadDiagnosticSnapshotFor(feedbackId))
                    .show();
            return;
        }
        uploadDiagnosticSnapshotFor("");
    }

    private void showLyricRematchDialog() {
        MusicSnapshot snapshot = MusicStateStore.snapshot(AppPreferences.lyricOffsetMs(this));
        if (!snapshot.active || snapshot.title.trim().isEmpty()) {
            SafeToast.show(this, "当前没有可重新匹配的曲目", Toast.LENGTH_SHORT);
            return;
        }
        String[] labels = {"自动识别", "网易云音乐", "QQ 音乐", "酷狗音乐", "酷我音乐", "汽水音乐", "咪咕音乐"};
        String[] catalogs = {"auto", "netease", "qqmusic", "kugou", "kuwo", "soda", "migu"};
        String selected = AppPreferences.lyricCatalog(this, MusicStateStore.activeSourceId());
        int selectedIndex = 0;
        for (int i = 0; i < catalogs.length; i++) {
            if (catalogs[i].equals(selected)) {
                selectedIndex = i;
                break;
            }
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), 0, dp(4), 0);
        TextInputLayout titleLayout = new TextInputLayout(this);
        titleLayout.setHint("用于匹配的歌名");
        TextInputEditText titleInput = new TextInputEditText(titleLayout.getContext());
        titleInput.setSingleLine(true);
        boolean usableMetadata = SessionMetadataRules.usableTitle(snapshot.title, snapshot.sourceName);
        titleInput.setText(usableMetadata ? snapshot.title : "");
        titleLayout.addView(titleInput, new LinearLayout.LayoutParams(-1, -2));
        content.addView(titleLayout, new LinearLayout.LayoutParams(-1, -2));
        TextInputLayout artistLayout = new TextInputLayout(this);
        artistLayout.setHint("用于匹配的歌手（可留空）");
        TextInputEditText artistInput = new TextInputEditText(artistLayout.getContext());
        artistInput.setSingleLine(true);
        artistInput.setText(usableMetadata && !SessionMetadataRules.isConnectionPlaceholder(snapshot.artist)
                ? snapshot.artist : "");
        artistLayout.addView(artistInput, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(-1, -2);
        artistParams.topMargin = dp(8);
        content.addView(artistLayout, artistParams);
        TextView catalogLabel = text("匹配词库", 13, 0xFFA9B6C8, false);
        LinearLayout.LayoutParams catalogLabelParams = new LinearLayout.LayoutParams(-1, -2);
        catalogLabelParams.topMargin = dp(12);
        content.addView(catalogLabel, catalogLabelParams);
        Spinner catalogSpinner = new Spinner(this);
        catalogSpinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        catalogSpinner.setSelection(selectedIndex);
        LinearLayout.LayoutParams catalogParams = new LinearLayout.LayoutParams(-1, dp(52));
        catalogParams.topMargin = dp(10);
        content.addView(catalogSpinner, catalogParams);
        CheckBox rememberCorrection = new CheckBox(this);
        rememberCorrection.setText("记住这次修正（仅对该播放器生效）");
        rememberCorrection.setTextColor(0xFFD7E1EE);
        rememberCorrection.setTextSize(13f);
        rememberCorrection.setChecked(true);
        LinearLayout.LayoutParams rememberParams = new LinearLayout.LayoutParams(-1, -2);
        rememberParams.topMargin = dp(8);
        content.addView(rememberCorrection, rememberParams);
        new MaterialAlertDialogBuilder(this)
                .setTitle("修正歌曲信息并匹配歌词")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("重新匹配", (dialog, which) -> {
                    String requestedTitle = titleInput.getText() == null ? ""
                            : titleInput.getText().toString().trim();
                    String requestedArtist = artistInput.getText() == null ? ""
                            : artistInput.getText().toString().trim();
                    if (requestedTitle.isEmpty()) requestedTitle = snapshot.title;
                    MusicStateStore.reloadLyrics(this, requestedTitle, requestedArtist,
                            catalogs[catalogSpinner.getSelectedItemPosition()],
                            rememberCorrection.isChecked());
                    refreshPreview();
                    SafeToast.show(this, rememberCorrection.isChecked()
                                    ? "已按修正后的歌曲信息开始匹配，并记住这次修正"
                                    : "已按修正后的歌曲信息开始匹配",
                            Toast.LENGTH_SHORT);
                })
                .show();
    }

    private void uploadDiagnosticSnapshotFor(String feedbackId) {
        if (diagnosticBusy) return;
        diagnosticBusy = true;
        CommunityClient.uploadSnapshotAsync(this, feedbackId, result -> runOnUiThread(() -> {
            diagnosticBusy = false;
            if (isFinishing() || isDestroyed()) return;
            SafeToast.show(this, result.success ? "诊断快照已上传" : "诊断上传失败：" + result.error,
                    Toast.LENGTH_LONG);
        }));
    }

    private static String shortId(String value) {
        if (value == null || value.length() <= 12) return value == null ? "" : value;
        return value.substring(0, 8) + "…" + value.substring(value.length() - 4);
    }

    private void refreshFeedbackReplies() {
        if (feedbackReplyStatus == null) return;
        CommunityClient.fetchFeedbackRepliesAsync(this, result -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || feedbackReplyStatus == null) return;
            if (!result.success) {
                feedbackReplyStatus.setText("反馈回复：暂时无法检查");
            } else if (result.replies.isEmpty()) {
                feedbackReplyStatus.setText("反馈回复：暂无新回复");
            } else {
                List<CommunityClient.FeedbackReply> unread =
                        CommunityClient.unreadFeedbackReplies(this, result.replies);
                if (unread.isEmpty()) {
                    feedbackReplyStatus.setText("反馈回复：已查看 " + result.replies.size() + " 条");
                } else {
                    feedbackReplyStatus.setText("反馈回复：收到 " + unread.size() + " 条新回复");
                    showFeedbackRepliesDialog(unread);
                }
            }
        }));
    }

    private void showFeedbackReplies() {
        CommunityClient.fetchFeedbackRepliesAsync(this, result -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (!result.success) {
                SafeToast.show(this, "无法读取回复：" + result.error, Toast.LENGTH_LONG);
                return;
            }
            if (result.replies.isEmpty()) {
                SafeToast.show(this, "暂时没有收到回复", Toast.LENGTH_SHORT);
                return;
            }
            showFeedbackRepliesDialog(result.replies);
        }));
    }

    private void showFeedbackRepliesDialog(List<CommunityClient.FeedbackReply> replies) {
        if (onboarding != null && onboarding.isActive()) return;
        if (feedbackReplyDialogVisible || replies == null || replies.isEmpty()) return;
        feedbackReplyDialogVisible = true;
        StringBuilder content = new StringBuilder();
        for (CommunityClient.FeedbackReply reply : replies) {
            if (content.length() > 0) content.append("\n\n");
            content.append(reply.createdAt).append("\n").append(reply.message);
        }
        CommunityClient.markFeedbackRepliesRead(this, replies);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle("反馈回复")
                .setMessage(content).setPositiveButton("知道了", null).create();
        dialog.setOnDismissListener(ignored -> {
            feedbackReplyDialogVisible = false;
            refreshFeedbackReplies();
        });
        dialog.show();
    }

    private void refreshPreview() {
        if (previewPanel == null) return;
        previewPanel.reloadStyle();
        ViewGroup.LayoutParams params = previewPanel.getLayoutParams();
        if (params != null) {
            params.height = previewHeightPx();
            previewPanel.setLayoutParams(params);
        }
    }

    private int previewHeightPx() {
        float density = getResources().getDisplayMetrics().density;
        float screenWidthDp = getResources().getDisplayMetrics().widthPixels / density;
        float availableWidthDp = screenWidthDp - (useSideNavigation() ? 104f : 0f) - 72f;
        float aspectHeightDp = availableWidthDp * AppPreferences.panelHeightDp(this)
                / (float) AppPreferences.panelWidthDp(this);
        return dp(Math.max(110f, Math.min(useSideNavigation() ? 256f : 260f, aspectHeightDp)));
    }

    private boolean useSideNavigation() {
        return getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(16));
        MaterialShapeDrawable surface = new MaterialShapeDrawable();
        surface.setFillColor(android.content.res.ColorStateList.valueOf(
                themeColor(com.google.android.material.R.attr.colorSurfaceContainer, 0xFF101E31)));
        surface.setCornerSize(dp(20));
        surface.setElevation(dp(1));
        card.setBackground(surface);
        SettingsSurface.apply(card);
        return card;
    }

    private LinearLayout.LayoutParams cardMargins() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(16);
        return params;
    }

    private TextView sectionLabel(String value) {
        return text(value, 13, themeColor(com.google.android.material.R.attr.colorPrimary,
                0xFF6EE7F2), true);
    }

    private void addGlobalFontControls(LinearLayout parent) {
        TextView label = sectionLabel("全局字体");
        label.setPadding(0, dp(16), 0, dp(3));
        parent.addView(label);
        globalFontSummary = text("当前：" + CustomFontStore.selectedFontLabel(this)
                + "（替换界面与全部歌词）",
                12, 0xFF9EAFBF, false);
        globalFontSummary.setPadding(0, 0, 0, dp(6));
        parent.addView(globalFontSummary);
        LinearLayout row = new LinearLayout(this);
        MaterialButton importButton = button("导入全局字体", false);
        importButton.setOnClickListener(v -> openFontPicker());
        row.addView(importButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        MaterialButton resetButton = button("恢复系统字体", false);
        resetButton.setOnClickListener(v -> {
            CustomFontStore.clear(this);
            AppPreferences.changed(this);
            recreate();
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(0, dp(46), 1f);
        resetParams.leftMargin = dp(10);
        row.addView(resetButton, resetParams);
        parent.addView(row);
        MaterialButton scanButton = button("扫描字体目录", false);
        scanButton.setOnClickListener(v -> chooseFontDirectory());
        parent.addView(scanButton, new LinearLayout.LayoutParams(-1, dp(46)));
    }

    private void openFontPicker() {
        for (String action : new String[]{Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT}) {
            Intent fontIntent = new Intent(action).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"font/ttf", "font/otf", "font/ttc",
                            "application/x-font-ttf", "application/x-font-otf", "application/x-font",
                            "application/ttf", "application/octet-stream"});
            if (startDocumentPicker(fontIntent)) return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        if (startDocumentPicker(intent)) return;
        Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
        fallback.addCategory(Intent.CATEGORY_OPENABLE);
        fallback.setType("*/*");
        if (startDocumentPicker(fallback)) return;
        SafeToast.show(this, "此设备没有可用的文件选择器，请安装或启用系统文件管理器后重试。",
                Toast.LENGTH_LONG);
    }

    private void chooseFontDirectory() {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("字体目录路径");
        layout.setPadding(dp(20), 0, dp(20), 0);
        TextInputEditText input = new TextInputEditText(this);
        input.setSingleLine(true);
        input.setText(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS).getAbsolutePath());
        layout.addView(input);
        new MaterialAlertDialogBuilder(this).setTitle("扫描字体目录")
                .setView(layout).setNegativeButton("取消", null)
                .setNeutralButton("已授权歌词目录", (dialog, which) -> scanFontDirectory(null))
                .setPositiveButton("扫描", (dialog, which) -> {
                    pendingFontDirectory = input.getText() == null ? "" : input.getText().toString().trim();
                    if (!LocalLyricClient.requestManualDirectoryAccess(this, REQUEST_FONT_STORAGE)) {
                        scanFontDirectory(pendingFontDirectory);
                    }
                }).show();
    }

    private void scanFontDirectory(String path) {
        if (path != null && !LocalLyricClient.canReadManualDirectory(this)) {
            SafeToast.show(this, "无法读取该路径，请授予存储读取权限，或使用已授权歌词目录 / 文件管理器打开字体",
                    Toast.LENGTH_LONG);
            return;
        }
        SafeToast.show(this, "正在扫描字体", Toast.LENGTH_SHORT);
        FONT_EXECUTOR.execute(() -> {
            try {
                List<FontDirectoryScanner.FontFile> fonts = path == null
                        ? FontDirectoryScanner.scanTree(this, AppPreferences.get(this).getString(
                                AppPreferences.KEY_LOCAL_LYRIC_DIRECTORY_URI, ""))
                        : FontDirectoryScanner.scanFiles(new java.io.File(path));
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (fonts.isEmpty()) {
                        SafeToast.show(this, "未找到可读的 .ttf / .otf / .ttc 字体，请检查目录和权限",
                                Toast.LENGTH_LONG);
                        return;
                    }
                    String[] names = new String[fonts.size()];
                    for (int index = 0; index < names.length; index++) names[index] = fonts.get(index).name;
                    new MaterialAlertDialogBuilder(this).setTitle("选择字体")
                            .setItems(names, (dialog, which) -> confirmFontImport(fonts.get(which).uri))
                            .setNegativeButton("取消", null).show();
                });
            } catch (Exception error) {
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) SafeToast.show(this,
                            "扫描失败，请检查目录授权或使用文件管理器打开字体", Toast.LENGTH_LONG);
                });
            }
        });
    }

    private void manageLocalLyricDirectories() {
        List<String> roots = new ArrayList<>(AppPreferences.localLyricDirectoryUris(this));
        if (roots.isEmpty()) {
            SafeToast.show(this, "尚未授权目录，请先选择本地音乐目录。", Toast.LENGTH_LONG);
            return;
        }
        String[] labels = new String[roots.size()];
        for (int i = 0; i < roots.size(); i++) {
            try {
                labels[i] = Build.VERSION.SDK_INT >= 21
                        ? android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(roots.get(i)))
                        : roots.get(i);
            } catch (Exception ignored) {
                labels[i] = roots.get(i);
            }
        }
        new MaterialAlertDialogBuilder(this).setTitle("选择要移除的本地音乐目录")
                .setItems(labels, (dialog, which) -> new MaterialAlertDialogBuilder(this)
                        .setTitle("移除目录授权？").setMessage(labels[which] + "\n不会删除目录中的文件。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("移除", (confirm, action) -> {
                            AppPreferences.removeLocalLyricDirectory(this, roots.get(which));
                            if (Build.VERSION.SDK_INT >= 21) {
                                try {
                                    getContentResolver().releasePersistableUriPermission(
                                            Uri.parse(roots.get(which)), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                } catch (Exception ignored) { }
                            }
                            MusicStateStore.reloadLyrics(this);
                        }).show())
                .setPositiveButton("添加目录", (dialog, which) -> openLocalLyricDirectoryPicker())
                .setNegativeButton("取消", null).show();
    }

    private void openLocalLyricDirectoryPicker() {
        if (Build.VERSION.SDK_INT < 21) {
            SafeToast.show(this, "Android 4.4 会直接尝试歌曲同目录；无需选择目录。",
                    Toast.LENGTH_LONG);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            if (intent.resolveActivity(getPackageManager()) == null) {
                SafeToast.show(this, "此设备没有目录选择器。将 .lrc 与歌曲放在同一目录即可直接匹配，无需授权。",
                        Toast.LENGTH_LONG);
                return;
            }
            startActivityForResult(intent, REQUEST_LOCAL_LYRIC_DIRECTORY);
        } catch (Throwable error) {
            SafeToast.show(this, "无法打开目录选择器。将 .lrc 与歌曲放在同一目录即可直接匹配，无需授权。",
                    Toast.LENGTH_LONG);
        }
    }

    private void editLocalLyricDirectoryPath() {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("例如 /storage/XXXX-XXXX/Music");
        layout.setPadding(dp(20), 0, dp(20), 0);
        TextInputEditText input = new TextInputEditText(this);
        input.setSingleLine(true);
        input.setText(AppPreferences.localLyricDirectoryPath(this));
        layout.addView(input);
        new MaterialAlertDialogBuilder(this)
                .setTitle("手动填写本地歌词目录")
                .setMessage("用于没有目录选择器的车机：只在该目录及子目录查找 .lrc。"
                        + LocalLyricClient.manualDirectoryRequirementNote(this))
                .setView(layout)
                .setNegativeButton("取消", null)
                .setNeutralButton("清除", (dialog, which) -> {
                    AppPreferences.get(this).edit()
                            .remove(AppPreferences.KEY_LOCAL_LYRIC_DIRECTORY_PATH).apply();
                    LocalLyricClient.clearLocationCache();
                    MusicStateStore.reloadLyrics(this);
                })
                .setPositiveButton("保存", (dialog, which) -> {
                    String path = input.getText() == null ? "" : input.getText().toString().trim();
                    AppPreferences.get(this).edit()
                            .putString(AppPreferences.KEY_LOCAL_LYRIC_DIRECTORY_PATH, path).apply();
                    LocalLyricClient.clearLocationCache();
                    MusicStateStore.reloadLyrics(this);
                    if (path.isEmpty()) {
                        SafeToast.show(this, "已清除手动歌词目录", Toast.LENGTH_SHORT);
                    } else if (!LocalLyricClient.requestManualDirectoryAccess(this,
                            REQUEST_LOCAL_LYRIC_STORAGE)) {
                        // 无需申请或系统不再支持该权限时立刻给出结论；申请时由
                        // onRequestPermissionsResult 收尾，权限被拒绝也不会看起来还能用。
                        SafeToast.show(this, LocalLyricClient.manualDirectorySaveMessage(this),
                                Toast.LENGTH_LONG);
                    }
                }).show();
    }

    private boolean startDocumentPicker(Intent intent) {
        try {
            if (intent.resolveActivity(getPackageManager()) == null) return false;
            startActivityForResult(intent, REQUEST_CUSTOM_FONT);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(adaptiveTextColor(color));
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private MaterialButton button(String value, boolean primary) {
        MaterialButton button = new MaterialButton(this);
        button.setText(value);
        button.setTextSize(13f);
        button.setTextColor(primary
                ? themeColor(com.google.android.material.R.attr.colorOnPrimary, 0xFF07111F)
                : themeColor(com.google.android.material.R.attr.colorOnSurface, 0xFFF1F5FA));
        button.setAllCaps(false);
        button.setCornerRadius(dp(15));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                primary ? themeColor(com.google.android.material.R.attr.colorPrimary, 0xFF6EE7F2)
                        // Keep secondary controls neutral on the deliberately dark home page;
                        // device DynamicColors can otherwise turn them lavender.
                        : 0xFF25364D));
        return button;
    }

    private void addPermissionRow(LinearLayout parent, String firstLabel, boolean firstPrimary,
                                  View.OnClickListener firstAction, String secondLabel,
                                  boolean secondPrimary, View.OnClickListener secondAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton first = button(firstLabel, firstPrimary);
        if ("音乐读取权限".equals(firstLabel)) onboardingTargets.put("music_permission", first);
        first.setOnClickListener(firstAction);
        row.addView(first, weightedButton());
        MaterialButton second = button(secondLabel, secondPrimary);
        if ("悬浮窗权限".equals(secondLabel)) onboardingTargets.put("overlay_permission", second);
        second.setOnClickListener(secondAction);
        LinearLayout.LayoutParams secondParams = weightedButton();
        secondParams.leftMargin = dp(10);
        row.addView(second, secondParams);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(48));
        if (parent.getChildCount() > 2) rowParams.topMargin = dp(8);
        parent.addView(row, rowParams);
    }

    private void addRealSpectrumRateSelector(LinearLayout parent) {
        TextView label = text("真实频谱采集频率", 13, 0xFFD7E1EE, true);
        label.setPadding(0, dp(14), 0, dp(4));
        parent.addView(label);
        Spinner spinner = new Spinner(this, Spinner.MODE_DIALOG);
        String[] labels = {"低频率（10 Hz / 128 点，推荐老车机）",
                "高频率（30 Hz / 512 点，更流畅）"};
        String[] values = {"low", "high"};
        spinner.setAdapter(new ThemedSpinnerAdapter<>(this, labels));
        spinner.setSelection("high".equals(AppPreferences.realSpectrumCaptureRate(this)) ? 1 : 0,
                false);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            String selected = AppPreferences.realSpectrumCaptureRate(MainActivity.this);
            @Override public void onItemSelected(android.widget.AdapterView<?> parentView,
                                                  View view, int position, long id) {
                if (values[position].equals(selected)) return;
                selected = values[position];
                AppPreferences.get(MainActivity.this).edit()
                        .putString(AppPreferences.KEY_REAL_SPECTRUM_CAPTURE_RATE,
                                values[position]).apply();
                AudioSpectrumSource.release();
                AudioSpectrumSource.sync(MainActivity.this);
                AppPreferences.changed(MainActivity.this);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parentView) { }
        });
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(52)));
    }

    private LinearLayout.LayoutParams weightedButton() {
        return new LinearLayout.LayoutParams(0, dp(48), 1f);
    }

    private GradientDrawable solid(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private int themeColor(int attribute, int fallback) {
        TypedValue value = new TypedValue();
        return getTheme().resolveAttribute(attribute, value, true) ? value.data : fallback;
    }

    private int adaptiveTextColor(int requested) {
        int night = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        if (night == android.content.res.Configuration.UI_MODE_NIGHT_YES) return requested;
        if (requested == 0xFF6EE7F2) {
            return themeColor(com.google.android.material.R.attr.colorPrimary, requested);
        }
        float luminance = (Color.red(requested) * 0.2126f + Color.green(requested) * 0.7152f
                + Color.blue(requested) * 0.0722f) / 255f;
        return luminance > 0.60f
                ? themeColor(com.google.android.material.R.attr.colorOnSurface, requested) : requested;
    }

    private void refreshOnlineStatus() {
        if (onlineBusy || onlineStatus == null) return;
        onlineBusy = true;
        CommunityClient.heartbeatAsync(this, result -> runOnUiThread(() -> {
            onlineBusy = false;
            if (isFinishing() || isDestroyed() || onlineStatus == null) return;
            onlineStatus.setText(result.available()
                    ? "当前在线：" + result.online + " 人"
                    : "当前在线：暂时无法获取");
            onlineStatus.setTextColor(result.available() ? 0xFF6EE7F2 : 0xFF8392A8);
        }));
    }

    private void showConfigurationShareDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("配置分享")
                .setItems(new String[]{"生成分享码", "输入分享码导入"}, (dialog, which) -> {
                    if (which == 0) promptShareConfiguration();
                    else promptImportConfiguration();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmResetSettings() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("恢复默认设置？")
                .setMessage("将清除当前显示布局、颜色、歌词匹配规则、启动方式、频谱、蓝牙识别、本地歌词目录和自定义字体。\n\n意见反馈、官方回复和匿名社区身份不会删除。")
                .setPositiveButton("恢复默认", (dialog, which) -> resetSettingsToDefaults())
                .setNegativeButton("取消", null)
                .show();
    }

    private void resetSettingsToDefaults() {
        for (String treeUri : AppPreferences.localLyricDirectoryUris(this)) {
            if (Build.VERSION.SDK_INT < 21) break;
            try {
                getContentResolver().releasePersistableUriPermission(Uri.parse(treeUri),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) { }
        }
        CustomFontStore.clear(this);
        int removed = AppPreferences.resetUserSettings(this);
        LocalLyricClient.clearLocationCache();
        AudioSpectrumSource.release();
        MusicStateStore.reloadLyrics(this);
        AppPreferences.changed(this);
        SafeToast.show(this, "已恢复默认设置（重置 " + removed + " 项）",
                Toast.LENGTH_SHORT);
        recreate();
    }

    private void promptShareConfiguration() {
        TextInputEditText input = new TextInputEditText(this);
        input.setHint("配置简介（可选，最多 200 字）");
        input.setSingleLine(false);
        input.setMaxLines(3);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        input.setPadding(dp(20), dp(12), dp(20), dp(12));
        new MaterialAlertDialogBuilder(this)
                .setTitle("生成配置分享码")
                .setMessage("只上传可分享的设置，不含歌曲、歌词、本地目录、字体、设备标识与诊断数据。")
                .setView(input)
                .setPositiveButton("上传", (dialog, which) -> {
                    String description = input.getText() == null ? "" : input.getText().toString();
                    ConfigurationShareClient.share(this, description, result -> runOnUiThread(() -> {
                        if (!result.success) {
                            SafeToast.show(this, "生成失败：" + result.error, Toast.LENGTH_LONG);
                            return;
                        }
                        String code = result.value.optString("code");
                        new MaterialAlertDialogBuilder(this)
                                .setTitle("分享码已生成")
                                .setMessage(code + "\n\n有效期至：" + result.value.optString("expiresAt"))
                                .setPositiveButton("复制", (ignored, copyWhich) -> copyText("配置分享码", code))
                                .setNegativeButton("完成", null)
                                .show();
                    }));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void promptImportConfiguration() {
        TextInputEditText input = new TextInputEditText(this);
        input.setHint("8 位分享码");
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        input.setPadding(dp(20), dp(12), dp(20), dp(12));
        new MaterialAlertDialogBuilder(this)
                .setTitle("导入配置")
                .setView(input)
                .setPositiveButton("查看", (dialog, which) -> {
                    String code = input.getText() == null ? "" : input.getText().toString();
                    ConfigurationShareClient.fetch(code, result -> runOnUiThread(() -> {
                        if (!result.success) {
                            SafeToast.show(this, "读取失败：" + result.error, Toast.LENGTH_LONG);
                            return;
                        }
                        String description = result.value.optString("description", "未填写简介");
                        if (description.trim().isEmpty()) description = "未填写简介";
                        String finalDescription = description;
                        new MaterialAlertDialogBuilder(this)
                                .setTitle("确认导入 " + result.value.optString("code"))
                                .setMessage("配置简介：\n" + finalDescription
                                        + "\n\n导入会覆盖分享码中包含的设置，本机私密数据不受影响。")
                                .setPositiveButton("导入", (ignored, importWhich) -> {
                                    try {
                                        int count = ConfigurationCodec.importConfiguration(this,
                                                result.value.getJSONObject("config"));
                                        AppPreferences.changed(this);
                                        AudioSpectrumSource.sync(this);
                                        LyricsDisplayService.startOrRefresh(this);
                                        SafeToast.show(this, "已导入 " + count + " 项设置",
                                                Toast.LENGTH_SHORT);
                                        recreate();
                                    } catch (Throwable error) {
                                        SafeToast.show(this, "导入失败：" + error.getMessage(),
                                                Toast.LENGTH_LONG);
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void copyText(String label, String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
        SafeToast.show(this, "已复制", Toast.LENGTH_SHORT);
    }

    private void showFeedbackDialog() {
        if (VersionStatus.warnBeforeFeedback(this, this::showFeedbackDialog)) return;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), dp(4), dp(4), 0);

        TextInputLayout messageLayout = new TextInputLayout(this);
        messageLayout.setHint("反馈内容");
        TextInputEditText message = new TextInputEditText(messageLayout.getContext());
        styleFeedbackInput(messageLayout, message);
        message.setTextSize(14f);
        message.setGravity(Gravity.TOP | Gravity.START);
        message.setMinLines(4);
        message.setMaxLines(8);
        message.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        message.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        messageLayout.addView(message, new LinearLayout.LayoutParams(-1, -2));
        content.addView(messageLayout, new LinearLayout.LayoutParams(-1, -2));

        TextInputLayout contactLayout = new TextInputLayout(this);
        contactLayout.setHint("联系方式（可选）");
        contactLayout.setHelperText("可填写邮箱、QQ 或 GitHub 用户名");
        TextInputEditText contact = new TextInputEditText(contactLayout.getContext());
        styleFeedbackInput(contactLayout, contact);
        contact.setSingleLine(true);
        contact.setInputType(InputType.TYPE_CLASS_TEXT);
        contact.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        contactLayout.addView(contact, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams contactParams = new LinearLayout.LayoutParams(-1, -2);
        contactParams.topMargin = dp(10);
        content.addView(contactLayout, contactParams);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("意见反馈")
                .setMessage("反馈会发送到 Lyrics Companion 服务器；联系方式仅用于回复。")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("提交", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (feedbackBusy) return;
                    String feedbackText = valueOf(message);
                    if (feedbackText.length() < 5) {
                        messageLayout.setError("请至少输入 5 个字符");
                        return;
                    }
                    messageLayout.setError(null);
                    feedbackBusy = true;
                    dialog.setCanceledOnTouchOutside(false);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("提交中…");
                    CommunityClient.submitFeedbackAsync(this, feedbackText, valueOf(contact),
                            result -> runOnUiThread(() -> {
                                feedbackBusy = false;
                                if (isFinishing() || isDestroyed()) return;
                                if (result.success) {
                                    if (dialog.isShowing()) dialog.dismiss();
                                    SafeToast.show(this, "反馈已收到，谢谢！", Toast.LENGTH_LONG);
                                } else if (dialog.isShowing()) {
                                    messageLayout.setError("提交失败：" + result.error);
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("提交");
                                    dialog.setCanceledOnTouchOutside(true);
                                }
                            }));
                }));
        dialog.show();
    }

    private static String valueOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static void styleFeedbackInput(TextInputLayout layout, TextInputEditText input) {
        ColorStateList secondaryText = ColorStateList.valueOf(0xFF52657D);
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_FILLED);
        layout.setBoxBackgroundColor(Color.WHITE);
        layout.setBoxStrokeColor(0xFF6EE7F2);
        layout.setHintTextColor(secondaryText);
        layout.setHelperTextColor(secondaryText);
        input.setTextColor(0xFF102033);
        input.setHintTextColor(0xFF52657D);
    }

    private void checkForUpdates(boolean manual) {
        if (!manual && onboarding != null && onboarding.isActive()) return;
        if (updateBusy || updateStatus == null) return;
        String requestedChannel = AppPreferences.updateChannel(this);
        String manifestUrl = UpdateChannelRules.manifestUrl(requestedChannel,
                UPDATE_MANIFEST_URL, UPDATE_MANIFEST_URL_BETA);
        updateBusy = true;
        if (manual) updateStatus.setText("正在检查更新…");
        UPDATE_EXECUTOR.execute(() -> {
            try {
                AppUpdater.UpdateInfo info = AppUpdater.check(this, manifestUrl);
                runOnUiThread(() -> {
                    updateBusy = false;
                    if (isFinishing() || isDestroyed()) return;
                    if (!info.available) {
                        // 占位清单（versionCode 0）：说清是"通道里没有包"，而不是"已是最新"。
                        updateStatus.setText(UpdateChannelRules.displayName(info.channel)
                                + "通道暂无可用版本\n" + localVersionText());
                        return;
                    }
                    int skipped = AppPreferences.skippedUpdateVersionCode(this, requestedChannel);
                    if (UpdateChannelRules.skipPrompt(manual, info.force,
                            info.remoteVersionCode, skipped)) {
                        String name = AppPreferences.skippedUpdateVersionName(this, requestedChannel);
                        updateStatus.setText("已不再提醒 v"
                                + (name.isEmpty() ? String.valueOf(info.remoteVersionCode) : name)
                                + " 的更新\n" + localVersionText());
                        return;
                    }
                    if (info.hasUpdate()) {
                        updateStatus.setText(localVersionText());
                        showUpdateDialog(info, requestedChannel);
                    } else if (UpdateChannelRules.localIsAhead(
                            info.localVersionCode, info.remoteVersionCode)) {
                        updateStatus.setText(UpdateChannelRules.displayName(info.channel)
                                + "通道最新版是 " + info.remoteVersionName
                                + "，本机版本更高；等正式版发布更高版本号即可更新\n"
                                + localVersionText());
                    } else if (manual) {
                        updateStatus.setText("已是最新版本\n" + localVersionText());
                    }
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    updateBusy = false;
                    if (manual && updateStatus != null) {
                        updateStatus.setText("检查更新失败：" + safeMessage(error)
                                + "\n" + localVersionText());
                    }
                });
            }
        });
    }

    /**
     * 切换更新通道（正式版 / 测试版）。
     *
     * <p>首次开启测试版先讲清风险：确认后才写入偏好，"取消"会把开关拨回去。
     */
    private void changeUpdateChannel(boolean beta, CompoundButton view) {
        if (!beta) {
            AppPreferences.setUpdateChannel(this, UpdateChannelRules.CHANNEL_STABLE);
            if (updateStatus != null) updateStatus.setText(localVersionText());
            return;
        }
        if (AppPreferences.betaChannelDisclosed(this)) {
            AppPreferences.setUpdateChannel(this, UpdateChannelRules.CHANNEL_BETA);
            if (updateStatus != null) updateStatus.setText(localVersionText());
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("加入测试版更新通道？")
                .setMessage("测试版是最新构建，可能出现崩溃、卡顿或功能异常，"
                        + "只建议愿意尝鲜的设备开启。\n\n"
                        + "开启后可随时切回正式版。测试版的版本号通常高于正式版，"
                        + "切回正式版后要等正式版发布更高的版本号才能更新。")
                .setNegativeButton("取消", (dialog, which) -> {
                    AppPreferences.setUpdateChannel(this, UpdateChannelRules.CHANNEL_STABLE);
                    if (view != null) view.setChecked(false);
                })
                .setPositiveButton("开启", (dialog, which) -> {
                    AppPreferences.setBetaChannelDisclosed(this, true);
                    AppPreferences.setUpdateChannel(this, UpdateChannelRules.CHANNEL_BETA);
                    if (updateStatus != null) updateStatus.setText(localVersionText());
                    checkForUpdates(true);
                })
                .show();
    }

    /**
     * 显示更新弹窗。
     *
     * @param info 清单内容（{@code info.channel} 是**这个包自己的**通道：测试版端点在新正式版
     *   更高时会照抄正式版清单，此时它是 stable，用来决定标题文案）。
     * @param requestedChannel 用户当前选的通道，用来记账「不再提醒」——跳过记录按用户选的通道
     *   分开存，否则在测试版通道里对某个稳定版点过"不再提醒"会连带影响切回正式版后的提示
     *   （Codex review P2）。
     */
    private void showUpdateDialog(AppUpdater.UpdateInfo info, String requestedChannel) {
        if (onboarding != null && onboarding.isActive()) return;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(4), dp(18), dp(4));

        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(dp(16), dp(14), dp(16), dp(14));
        summary.setBackground(solid(themeColor(com.google.android.material.R.attr.colorPrimaryContainer,
                0xFF132B42), 18));
        TextView newest = text("v" + info.remoteVersionName, 20,
                themeColor(com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFFF2F6FB), true);
        summary.addView(newest);
        TextView versionLine = text("从 v" + info.localVersionName + " 更新", 13,
                themeColor(com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFFAFC0D6), false);
        versionLine.setPadding(0, dp(3), 0, 0);
        summary.addView(versionLine);
        StringBuilder metadata = new StringBuilder();
        if (info.isBeta()) metadata.append("测试版");
        if (info.size > 0L) {
            if (metadata.length() > 0) metadata.append("  ·  ");
            metadata.append("安装包 ").append(formatApkSize(info.size));
        }
        if (info.force) {
            if (metadata.length() > 0) metadata.append("  ·  ");
            metadata.append("需要更新");
        }
        if (metadata.length() > 0) {
            TextView meta = text(metadata.toString(), 12,
                    themeColor(com.google.android.material.R.attr.colorPrimary, 0xFF6EE7F2), true);
            meta.setPadding(0, dp(9), 0, 0);
            summary.addView(meta);
        }
        content.addView(summary, new LinearLayout.LayoutParams(-1, -2));

        TextView section = text("本次更新", 13, 0xFF6EE7F2, true);
        section.setPadding(dp(4), dp(16), 0, dp(6));
        content.addView(section);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        TextView changelog = text("", 14, 0xFFF2F6FB, false);
        changelog.setLineSpacing(0f, 1.28f);
        changelog.setPadding(dp(8), dp(6), dp(8), dp(10));
        changelog.setMovementMethod(LinkMovementMethod.getInstance());
        changelog.setLinkTextColor(0xFF6EE7F2);
        changelog.setText(MarkdownRenderer.render(updateChangelogBody(info.changelog)));
        changelog.setTextIsSelectable(true);
        scroll.addView(changelog, new ScrollView.LayoutParams(-1, -2));
        int maxHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.58f);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, maxHeight);
        content.addView(scroll, scrollParams);
        final CheckBox skipThisVersion = new CheckBox(this);
        if (!info.force) {
            skipThisVersion.setText("不再提醒此版本（v" + info.remoteVersionName + "）");
            skipThisVersion.setTextColor(0xFFAFC0D6);
            skipThisVersion.setPadding(dp(14), dp(6), dp(14), 0);
            content.addView(skipThisVersion);
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(info.isBeta() ? "发现测试版更新" : "发现新版本")
                .setView(content)
                .setNegativeButton("稍后", null)
                .setPositiveButton("下载并安装", (ignoredDialog, which) -> installUpdate(info))
                .create();
        dialog.setOnShowListener(ignored -> setDialogTitleColor(dialog, 0xFFF2F6FB));
        dialog.setOnDismissListener(ignored -> {
            if (info.force || !skipThisVersion.isChecked()) return;
            AppPreferences.skipUpdateVersion(this, requestedChannel,
                    info.remoteVersionCode, info.remoteVersionName);
            if (updateStatus != null) {
                updateStatus.setText("已不再提醒 v" + info.remoteVersionName
                        + "；点「检查更新」仍可查看\n" + localVersionText());
            }
        });
        dialog.show();
    }

    private static String updateChangelogBody(String raw) {
        String body = raw == null ? "" : raw.trim();
        body = body.replaceFirst("(?s)^#\\s*[^\\n]*更新日志[^\\n]*\\n+", "");
        return body.isEmpty() ? "本次版本包含体验优化与问题修复。" : body;
    }

    private static String formatApkSize(long bytes) {
        if (bytes < 1024L * 1024L) return (bytes / 1024L) + " KB";
        return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1024f / 1024f);
    }

    private void installUpdate(AppUpdater.UpdateInfo info) {
        if (updateBusy) return;
        updateBusy = true;
        UPDATE_EXECUTOR.execute(() -> {
            AppUpdater.downloadAndInstall(this, info,
                    message -> runOnUiThread(() -> {
                        if (updateStatus != null) updateStatus.setText(message);
                    }));
            runOnUiThread(() -> updateBusy = false);
        });
    }

    private String thirdPartyNoticesUrl() {
        String sourceRef = "main";
        try {
            sourceRef = VersionAgeRules.sourceRef(getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName);
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        return SOURCE_REPOSITORY_URL + "/blob/" + sourceRef + "/THIRD_PARTY_NOTICES.md";
    }

    private String localVersionText() {
        try {
            android.content.pm.PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            return "当前版本 " + info.versionName + " (" + code + ") · "
                    + UpdateChannelRules.displayName(AppPreferences.updateChannel(this)) + "通道\n"
                    + VersionStatus.summary(this);
        } catch (Throwable ignored) {
            return "当前版本未知";
        }
    }

    private void openUrl(String address) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address))); }
        catch (Throwable error) {
            SafeToast.show(this, "无法打开链接：" + address, Toast.LENGTH_LONG);
        }
    }

    private static String safeMessage(Throwable error) {
        return error.getMessage() == null || error.getMessage().trim().isEmpty()
                ? error.getClass().getSimpleName() : error.getMessage();
    }

    private boolean hasNotificationAccess() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                "enabled_notification_listeners");
        if (enabled == null) return false;
        ComponentName expected = new ComponentName(this, MusicNotificationListener.class);
        String[] entries = enabled.split(":");
        for (String entry : entries) {
            if (expected.equals(ComponentName.unflattenFromString(entry))) return true;
        }
        return false;
    }

    private boolean canDrawOverlays() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    private void openNotificationAccess() {
        if (startPermissionSettingsActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
                PERMISSION_CHECK_NOTIFICATION)) {
            return;
        }
        // Notification access exists on Android 4.4, but its public settings action was only
        // added in API 22. AOSP KitKat exposes this activity; vendor ROMs may not, so keep
        // every fallback resolve-checked.
        Intent kitKatNotificationAccess = new Intent().setComponent(new ComponentName(
                "com.android.settings", "com.android.settings.Settings$NotificationAccessSettingsActivity"));
        if (startPermissionSettingsActivity(kitKatNotificationAccess, PERMISSION_CHECK_NOTIFICATION)) return;
        if (startPermissionSettingsActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS),
                PERMISSION_CHECK_NOTIFICATION)) return;
        if (startPermissionSettingsActivity(new Intent(Settings.ACTION_SETTINGS),
                PERMISSION_CHECK_NOTIFICATION)) return;
        SafeToast.show(this, "\u65e0\u6cd5\u6253\u5f00\u7cfb\u7edf\u7684\u901a\u77e5\u8bfb\u53d6\u8bbe\u7f6e\uff0c\u8bf7\u5728\u7cfb\u7edf\u8bbe\u7f6e\u4e2d\u624b\u52a8\u5f00\u542f\u3002",
                Toast.LENGTH_LONG);
    }

    private boolean startSettingsActivity(Intent intent) {
        try {
            if (intent.resolveActivity(getPackageManager()) == null) return false;
            startActivity(intent);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean startPermissionSettingsActivity(Intent intent, int permissionType) {
        if (!startSettingsActivity(intent)) return false;
        pendingPermissionFaqCheck |= permissionType;
        return true;
    }

    private void promptPermissionFaqIfStillMissing() {
        if (onboarding != null && onboarding.isActive()) return;
        if (pendingPermissionFaqCheck == 0 || permissionFaqDialogVisible || isFinishing()) return;
        int pending = pendingPermissionFaqCheck;
        pendingPermissionFaqCheck = 0;
        boolean notificationMissing = (pending & PERMISSION_CHECK_NOTIFICATION) != 0
                && !hasNotificationAccess();
        boolean overlayMissing = (pending & PERMISSION_CHECK_OVERLAY) != 0
                && !canDrawOverlays();
        if (!notificationMissing && !overlayMissing) return;

        String missing;
        if (notificationMissing && overlayMissing) {
            missing = "音乐读取权限和悬浮窗权限";
        } else if (notificationMissing) {
            missing = "音乐读取权限";
        } else {
            missing = "悬浮窗权限";
        }
        permissionFaqDialogVisible = true;
        new MaterialAlertDialogBuilder(this)
                .setTitle("权限仍未生效")
                .setMessage("检测到“" + missing + "”仍未授权。不同系统可能将开关放在额外的安全、通知或应用管理页面，可在常见问题中查看对应解决方法。")
                .setNegativeButton("稍后", null)
                .setPositiveButton("查看常见问题", (dialog, which) -> showFaqPanel())
                .setOnDismissListener(dialog -> permissionFaqDialogVisible = false)
                .show();
    }

    private void ensureNotificationListenerConnected() {
        handler.removeCallbacks(listenerReconnect);
        listenerReconnectScheduled = false;
        if (!hasNotificationAccess()
                || MusicNotificationListener.isHealthy(LISTENER_HEALTH_MAX_AGE_MS)) return;
        listenerReconnectDeadlineElapsedMs = SystemClock.elapsedRealtime()
                + LISTENER_RECONNECT_WINDOW_MS;
        listenerReconnectScheduled = true;
        // Let NotificationManager restore its listener first. Requesting a rebind immediately
        // after returning from Settings can race the platform's natural bind on Android 7+.
        handler.postDelayed(listenerReconnect, LISTENER_INITIAL_RECONNECT_DELAY_MS);
    }

    private String listenerState(boolean notificationAccess) {
        if (notificationAccess
                && MusicNotificationListener.isHealthy(LISTENER_HEALTH_MAX_AGE_MS)) {
            return "已连接";
        }
        if (notificationAccess && listenerReconnectScheduled) return "重连中";
        return "超时";
    }

    private static String backendDescription() {
        String active = MusicNotificationListener.getBackendName();
        if (active != null && !active.trim().isEmpty()) return active;
        return Build.VERSION.SDK_INT >= 21 ? "MediaSession" : "RemoteController";
    }

    private static String formatSessionReadAge(long lastReadElapsedMs) {
        if (lastReadElapsedMs <= 0L) return "从未";
        long ageMs = Math.max(0L, SystemClock.elapsedRealtime() - lastReadElapsedMs);
        if (ageMs < 1_000L) return "不到 1 秒前";
        return ageMs / 1_000L + " 秒前";
    }

    private void openOverlayPermission() {
        if (Build.VERSION.SDK_INT < 23) {
            if (!startPermissionSettingsActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())), PERMISSION_CHECK_OVERLAY)) {
                SafeToast.show(this, "无法打开系统应用设置，请在系统设置中手动开启悬浮窗权限。",
                        Toast.LENGTH_LONG);
            }
            return;
        }
        Intent intent = new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION",
                Uri.parse("package:" + getPackageName()));
        if (startPermissionSettingsActivity(intent, PERMISSION_CHECK_OVERLAY)) return;
        if (startPermissionSettingsActivity(
                new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION"), PERMISSION_CHECK_OVERLAY)) {
            return;
        }
        if (startPermissionSettingsActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())), PERMISSION_CHECK_OVERLAY)) {
            return;
        }
        SafeToast.show(this, "无法打开系统悬浮窗权限设置，请在系统设置中手动开启。", Toast.LENGTH_LONG);
    }

    private static String permissionState(boolean granted) {
        return granted ? "已授权" : "未授权";
    }

    private void showPermissionHomeHint(String permission) {
        SafeToast.show(this, "请在设置页“使用权限”中授予" + permission + "权限",
                Toast.LENGTH_LONG);
    }

    private void requestRecordAudioPermission() {
        if (Build.VERSION.SDK_INT < 23) {
            SafeToast.show(this, "当前系统无需单独授予录音权限", Toast.LENGTH_SHORT);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            SafeToast.show(this, "录音频谱权限已授权", Toast.LENGTH_SHORT);
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
    }

    private void requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT < 31) {
            SafeToast.show(this, "当前系统无需单独授予蓝牙读取权限", Toast.LENGTH_SHORT);
            return;
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED) {
            SafeToast.show(this, "蓝牙读取权限已授权", Toast.LENGTH_SHORT);
            return;
        }
        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                REQUEST_BLUETOOTH_CONNECT);
    }

    private void requestPostNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            SafeToast.show(this, "当前系统无需单独授予通知显示权限", Toast.LENGTH_SHORT);
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            SafeToast.show(this, "通知显示权限已授权", Toast.LENGTH_SHORT);
            return;
        }
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
    }

    private void openUsageAccessSettings() {
        if (Build.VERSION.SDK_INT < 21) {
            SafeToast.show(this, "当前系统无需使用情况访问权限", Toast.LENGTH_SHORT);
            return;
        }
        Intent direct = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        if (startSettingsActivity(direct)) return;
        if (startSettingsActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))) return;
        openApplicationDetails();
    }

    private void openUnknownAppSources() {
        if (Build.VERSION.SDK_INT < 26) {
            openApplicationDetails();
            return;
        }
        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getPackageName()));
        if (!startSettingsActivity(intent)) openApplicationDetails();
    }

    private void openDefaultAppsSettings() {
        if (startSettingsActivity(new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"))) {
            return;
        }
        if (!startSettingsActivity(new Intent(Settings.ACTION_SETTINGS))) {
            SafeToast.show(this, "无法打开默认应用设置，请在系统设置中手动进入。",
                    Toast.LENGTH_LONG);
        }
    }

    private void openApplicationDetails() {
        Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        if (!startSettingsActivity(details)) {
            startSettingsActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class DisplayChoice {
        final int id;
        final String label;
        DisplayChoice(int id, String label) { this.id = id; this.label = label; }
        @Override public String toString() { return label; }
    }

    /** API 19 has no {@code java.util.function}, and this project does not desugar it. */
    private interface BooleanConsumer { void accept(boolean value); }

}
