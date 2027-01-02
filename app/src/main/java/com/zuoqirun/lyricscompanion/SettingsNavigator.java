package com.zuoqirun.lyricscompanion;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Fixed scope header, common controls, category detail pages and indexed search. */
@android.annotation.SuppressLint("SetTextI18n")
final class SettingsNavigator {
    static final String EXTRA_CATEGORY = "settings_category";
    static final String EXTRA_QUERY = "settings_query";
    private static final String STATE_CATEGORY = "settings_category";
    private static final String STATE_QUERY = "settings_query";
    private static final String STATE_SCROLL = "settings_scroll";
    final LinearLayout content;
    final LinearLayout layout;
    final MaterialToolbar toolbar;
    private final AppCompatActivity activity;
    private final String title;
    private final String style;
    private final SettingsCatalog.Values values;
    private final ScrollView scroll;
    private final EditText search;
    private final LinearLayout links;
    private final android.widget.HorizontalScrollView tabStrip;
    private final LinearLayout tabItems;
    private final TextView clear;
    private final LinearLayout tabBar;
    private final LinearLayout results;
    private final List<Section> sections = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<SearchLink> searchLinks = new ArrayList<>();
    private SettingsCatalog.Category selected = SettingsCatalog.Category.COMMON;
    private View highlighted;
    private View preview;
    private TextView previewToggle;
    private boolean wideEditor;
    private boolean collapsed;
    private static final String STATE_COLLAPSED = "preview_collapsed";
    private final EnumMap<SettingsCatalog.Category, MaterialButton> tabs =
            new EnumMap<>(SettingsCatalog.Category.class);

    SettingsNavigator(AppCompatActivity activity, String title, String scope, String style,
                      SettingsCatalog.Values values) {
        this.activity = activity;
        this.title = title;
        this.style = style;
        this.values = values;
        layout = vertical();
        layout.setBackgroundColor(0xFF101114);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            activity.getWindow().setStatusBarColor(0xFF101114);
            activity.getWindow().setNavigationBarColor(0xFF101114);
        }
        toolbar = new MaterialToolbar(activity);
        toolbar.setTitle(title);
        toolbar.setSubtitle(scope);
        toolbar.setTitleTextColor(0xFFF1F5FA);
        toolbar.setSubtitleTextColor(0xFFA9B6C8);
        toolbar.setNavigationIcon(new SettingsIcon(SettingsIcon.Symbol.BACK, SettingsStyleHelper.COLOR_VALUE, dp(24)));
        toolbar.setNavigationContentDescription("返回");
        toolbar.setNavigationOnClickListener(v -> { if (!back()) activity.finish(); });
        activity.getOnBackPressedDispatcher().addCallback(activity, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (back()) return;
                setEnabled(false);
                activity.getOnBackPressedDispatcher().onBackPressed();
            }
        });
        layout.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));
        search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(0xFFF1F5FA);
        search.setHintTextColor(0xFFB2B4BF);
        search.setHint("搜索设置");
        search.setBackgroundColor(0);
        search.setCompoundDrawablesWithIntrinsicBounds(
                new SettingsIcon(SettingsIcon.Symbol.SEARCH, 0xFFB2B4BF, dp(20)), null, null, null);
        search.setCompoundDrawablePadding(dp(9));
        search.setContentDescription("搜索设置");
        search.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout searchBox = new LinearLayout(activity);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(SettingsStyleHelper.fill(activity, SettingsStyleHelper.COLOR_CARD_BG, 14));
        searchBox.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));
        clear = label("", 14, SettingsStyleHelper.COLOR_VALUE);
        clear.setContentDescription("清空搜索");
        clear.setCompoundDrawablesWithIntrinsicBounds(
                new SettingsIcon(SettingsIcon.Symbol.CLOSE, 0xFFB2B4BF, dp(20)), null, null, null);
        clear.setPadding(dp(14), 0, 0, 0);
        SettingsStyleHelper.touch(clear, 14);
        clear.setOnClickListener(v -> { search.setText(""); hideKeyboard(); revealSelectedTab(); });
        searchBox.addView(clear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, -2);
        searchBox.setMinimumHeight(dp(48));
        searchParams.setMargins(dp(16), dp(4), dp(16), dp(4));
        layout.addView(searchBox, searchParams);
        tabBar = new LinearLayout(activity);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        tabStrip = new android.widget.HorizontalScrollView(activity);
        tabStrip.setHorizontalScrollBarEnabled(false);
        tabStrip.setHorizontalFadingEdgeEnabled(true);
        tabStrip.setFadingEdgeLength(dp(14));
        tabItems = new LinearLayout(activity);
        tabItems.setId(R.id.settings_tabs);
        tabItems.setPadding(dp(12), 0, dp(8), 0);
        tabStrip.addView(tabItems);
        tabBar.addView(tabStrip, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView all = label("分类", 14, SettingsStyleHelper.COLOR_VALUE);
        all.setContentDescription("所有分类");
        all.setGravity(Gravity.CENTER);
        SettingsStyleHelper.touch(all, 12);
        all.setOnClickListener(v -> chooseCategory());
        tabBar.addView(all, new LinearLayout.LayoutParams(dp(60), dp(48)));
        layout.addView(tabBar, new LinearLayout.LayoutParams(-1, -2));
        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        content = vertical();
        content.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        results = vertical();
        results.setVisibility(View.GONE);
        content.addView(results);
        links = new SettingsStyleHelper.Group(activity, 16);
        links.setPadding(dp(16), 0, dp(16), 0);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                refresh();
                scroll.scrollTo(0, 0);
            }
            @Override public void afterTextChanged(Editable editable) { }
        });
        // Do not pop the keyboard when opening a settings page.
        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
    }

    void attachPreview(View panel) {
        preview = panel;
        android.content.res.Configuration config = activity.getResources().getConfiguration();
        wideEditor = config.screenWidthDp >= 760 && config.screenWidthDp > config.screenHeightDp;
        collapsed = !wideEditor && config.screenHeightDp < 480;
        if (toolbar.getOverflowIcon() != null) {
            toolbar.getOverflowIcon().mutate().setColorFilter(0xFFE1ECFC, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        layout.removeView(scroll);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(wideEditor ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setBaselineAligned(false);
        layout.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams frame = wideEditor
                ? new LinearLayout.LayoutParams(0, -1, .85f)
                : new LinearLayout.LayoutParams(-1, dp(Math.min(176, config.screenHeightDp / 4)));
        frame.setMargins(dp(16), dp(6), wideEditor ? 0 : dp(16), dp(6));
        body.addView(panel, frame);
        LinearLayout controls = vertical();
        body.addView(controls, wideEditor ? new LinearLayout.LayoutParams(0, -1, 1f)
                : new LinearLayout.LayoutParams(-1, 0, 1f));
        layout.removeView(tabBar);
        controls.addView(tabBar, new LinearLayout.LayoutParams(-1, -2));
        controls.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        android.view.MenuItem toggle = toolbar.getMenu().add("预览");
        toggle.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        previewToggle = label("预览", 14, 0xFF74B9FF);
        previewToggle.setPadding(dp(12), 0, dp(12), 0);
        previewToggle.setGravity(Gravity.CENTER);
        previewToggle.setMinHeight(dp(48));
        toggle.setActionView(previewToggle);
        toggle.setOnMenuItemClickListener(item -> previewToggle.performClick());
        previewToggle.setOnClickListener(v -> {
            collapsed = !collapsed;
            refresh();
        });
    }

    void addSection(LinearLayout card, SettingsCatalog.Category category, String label) {
        sections.add(new Section(card, category, label));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(14);
        content.addView(card, params);
    }

    LinearLayout row(LinearLayout parent, String key, String label) {
        LinearLayout row = vertical();
        row.setPadding(0, dp(5), 0, dp(5));
        row.setContentDescription(label + "，" + SettingsCatalog.scope(key));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        rows.add(new Row(key, label, row));
        return row;
    }

    void scopeNote(LinearLayout row, String key) {
        String scope = SettingsCatalog.scope(key);
        if (scope.equals("本屏 · 当前样式")) return;
        TextView note = label(scope, 12, 0xFFB2B4BF);
        note.setPadding(0, 0, 0, dp(3));
        row.addView(note);
    }

    void addLink(String label, String summary, Runnable action) {
        searchLinks.add(new SearchLink(label, summary, action));
        links.addView(new SettingsRow(activity, label, summary, action));
    }

    private void chooseCategory() {
        List<SettingsCatalog.Category> list = new ArrayList<>(tabs.keySet());
        String[] labels = new String[list.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = list.get(i).title;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle("选择分类")
                .setSingleChoiceItems(labels, list.indexOf(selected), (dialog, index) -> {
                    dialog.dismiss();
                    show(list.get(index));
                }).show();
    }

    void finish(Bundle state) {
        if (state != null) collapsed = state.getBoolean(STATE_COLLAPSED, collapsed);
        for (SettingsCatalog.Category category : SettingsCatalog.Category.values()) {
            if (!hasCategory(category)) continue;
            MaterialButton tab = SettingsStyleHelper.button(activity, category.title, false);
            tab.setTextSize(14);
            tab.setSingleLine(true);
            tab.setOnClickListener(v -> show(category));
            tabs.put(category, tab);
            tabItems.addView(tab, new LinearLayout.LayoutParams(-2, -2));
        }
        content.addView(links, linkParams());
        if (state != null) {
            try { selected = SettingsCatalog.Category.valueOf(state.getString(STATE_CATEGORY, "COMMON")); }
            catch (IllegalArgumentException ignored) { selected = SettingsCatalog.Category.COMMON; }
            search.setText(state.getString(STATE_QUERY, ""));
            int y = state.getInt(STATE_SCROLL, 0);
            scroll.post(() -> scroll.scrollTo(0, y));
        } else if (activity.getIntent().hasExtra(EXTRA_CATEGORY)) {
            String initial = activity.getIntent().getStringExtra(EXTRA_CATEGORY);
            for (SettingsCatalog.Category category : SettingsCatalog.Category.values()) {
                if (category.name().equals(initial) && hasCategory(category)) selected = category;
            }
        } else if (activity.getIntent().hasExtra(EXTRA_QUERY)) {
            search.setText(activity.getIntent().getStringExtra(EXTRA_QUERY));
        }
        if (!hasCategory(selected)) selected = SettingsCatalog.Category.COMMON;
        refresh();
        activity.setContentView(layout);
        revealSelectedTab();
        CustomFontStore.applyToViewTree(activity, layout);
    }

    private void revealSelectedTab() {
        tabStrip.post(() -> {
            View tab = tabs.get(selected);
            if (tab == null) return;
            int center = tab.getLeft() + (tab.getWidth() - tabStrip.getWidth()) / 2;
            tabStrip.scrollTo(Math.max(0, center), 0);
        });
    }

    void save(Bundle state) {
        state.putBoolean(STATE_COLLAPSED, collapsed);
        state.putString(STATE_CATEGORY, selected.name());
        state.putString(STATE_QUERY, search.getText().toString());
        state.putInt(STATE_SCROLL, scroll.getScrollY());
    }

    boolean back() {
        if (search.length() > 0) { search.setText(""); hideKeyboard(); revealSelectedTab(); return true; }
        if (activity.getIntent().getStringExtra(EXTRA_CATEGORY) != null
                && selected.name().equals(activity.getIntent().getStringExtra(EXTRA_CATEGORY))) return false;
        if (selected != SettingsCatalog.Category.COMMON) { show(SettingsCatalog.Category.COMMON); return true; }
        return false;
    }

    void refresh() {
        for (Row row : rows) row.view.setVisibility(reason(row).isEmpty() ? View.VISIBLE : View.GONE);
        String query = search.getText().toString().trim();
        boolean searching = !query.isEmpty();
        if (preview != null) {
            preview.setVisibility(collapsed || (searching && !wideEditor) ? View.GONE : View.VISIBLE);
            previewToggle.setVisibility(searching && !wideEditor ? View.GONE : View.VISIBLE);
            previewToggle.setText(collapsed ? "展开预览" : "收起预览");
        }
        clear.setVisibility(search.length() == 0 ? View.GONE : View.VISIBLE);
        tabBar.setVisibility(!searching && tabs.size() > 1 ? View.VISIBLE : View.GONE);
        for (SettingsCatalog.Category category : tabs.keySet()) {
            MaterialButton tab = tabs.get(category);
            boolean active = category == selected;
            tab.setSelected(active);
            tab.setTextColor(active ? SettingsStyleHelper.COLOR_VALUE : 0xFFB2B4BF);
            tab.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    active ? SettingsStyleHelper.COLOR_SELECTED : 0));
        }
        toolbar.setTitle(searching ? "搜索设置" : selected == SettingsCatalog.Category.COMMON
                ? title : selected.title);
        for (Section section : sections) {
            section.view.setVisibility(!searching && section.category == selected ? View.VISIBLE : View.GONE);
        }
        links.setVisibility(!searching && selected == SettingsCatalog.Category.COMMON
                && links.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        results.setVisibility(searching ? View.VISIBLE : View.GONE);
        if (searching) showResults(query);
    }

    private void showResults(String query) {
        results.removeAllViews();
        int count = 0;
        for (Row row : rows) {
            Section section = section(row.view);
            if (section == null || !SettingsCatalog.matches(row.title + " " + choiceLabels(row.view),
                    section.category.title + " " + section.title, query)) continue;
            count++;
            String reason = reason(row);
            MaterialButton result = button(row.title + "\n" + section.category.title + " · "
                    + SettingsCatalog.scope(row.key) + (reason.isEmpty() ? "" : "\n" + reason));
            result.setOnClickListener(v -> {
                search.setText("");
                hideKeyboard();
                show(section.category);
                if (!reason.isEmpty()) {
                    SafeToast.show(activity, reason, android.widget.Toast.LENGTH_LONG);
                    return;
                }
                if (highlighted != null) highlighted.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                highlighted = row.view;
                highlighted.setBackgroundColor(0xFF253F55);
                scroll.post(() -> {
                    Rect bounds = new Rect();
                    row.view.getDrawingRect(bounds);
                    content.offsetDescendantRectToMyCoords(row.view, bounds);
                    scroll.scrollTo(0, Math.max(0, bounds.top - dp(12)));
                    row.view.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
                });
            });
            results.addView(result, linkParams());
        }
        for (SearchLink link : searchLinks) {
            if (!SettingsCatalog.matches(link.title, link.summary, query)) continue;
            count++;
            MaterialButton result = button(link.title + "  ›\n" + link.summary);
            result.setOnClickListener(v -> { hideKeyboard(); link.action.run(); });
            results.addView(result, linkParams());
        }
        if (count == 0) results.addView(label("没有找到相关设置，试试“字号”“封面”或“换行”。", 14, 0xFFA9B6C8));
        CustomFontStore.applyToViewTree(activity, results);
    }

    private String reason(Row row) {
        return SettingsCatalog.unavailableReason(row.key, style, values);
    }

    private String choiceLabels(View view) {
        StringBuilder labels = new StringBuilder();
        if (view instanceof Spinner) {
            android.widget.SpinnerAdapter adapter = ((Spinner) view).getAdapter();
            if (adapter != null) for (int i = 0; i < adapter.getCount(); i++) labels.append(' ').append(adapter.getItem(i));
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) labels.append(' ').append(choiceLabels(group.getChildAt(i)));
        }
        return labels.toString();
    }

    private boolean hasCategory(SettingsCatalog.Category category) {
        for (Section section : sections) if (section.category == category) return true;
        return false;
    }

    private Section section(View view) {
        for (View current = view; current != null; ) {
            for (Section section : sections) if (section.view == current) return section;
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }
        return null;
    }

    private void show(SettingsCatalog.Category category) {
        hideKeyboard();
        selected = category;
        revealSelectedTab();
        if (highlighted != null) { highlighted.setBackgroundColor(android.graphics.Color.TRANSPARENT); highlighted = null; }
        refresh();
        scroll.scrollTo(0, 0);
    }

    private void hideKeyboard() {
        search.clearFocus();
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    private MaterialButton button(String text) {
        MaterialButton button = new MaterialButton(activity);
        button.setText(text);
        button.setTextSize(15);
        button.setTextColor(0xFFF1F5FA);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setMinHeight(dp(64));
        button.setPadding(dp(16), dp(10), dp(16), dp(10));
        button.setCornerRadius(dp(16));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF1D1E22));
        return button;
    }

    private LinearLayout.LayoutParams linkParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        return params;
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(activity);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private LinearLayout vertical() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    private static final class Section {
        final LinearLayout view;
        final SettingsCatalog.Category category;
        final String title;
        Section(LinearLayout view, SettingsCatalog.Category category, String title) {
            this.view = view; this.category = category; this.title = title;
        }
    }

    private static final class Row {
        final String key;
        final String title;
        final LinearLayout view;
        Row(String key, String title, LinearLayout view) { this.key = key; this.title = title; this.view = view; }
    }

    private static final class SearchLink {
        final String title;
        final String summary;
        final Runnable action;
        SearchLink(String title, String summary, Runnable action) {
            this.title = title; this.summary = summary; this.action = action;
        }
    }
}
