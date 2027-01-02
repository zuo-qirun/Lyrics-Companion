package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.zuoqirun.lyricscompanion.SettingsStyleHelper.*;

/** Compact widths drill into one topic. On wide screens the index stays alongside it. */
@android.annotation.SuppressLint("ViewConstructor") // Constructed with the owning scroll view and navigation callback.
final class SettingsDirectory extends LinearLayout {
    private final LinearLayout index;
    private final LinearLayout details;
    private final ScrollView menuScroll;
    private final ScrollView detailScroll;
    private final ScrollView host;
    private final TextView back;
    private final Runnable onChange;
    private final Map<String, View> pages = new LinkedHashMap<>();
    private final Map<String, SettingsRow> entries = new LinkedHashMap<>();
    private final Map<String, View> sections = new LinkedHashMap<>();
    private final int uiScale;
    private LinearLayout section;
    private LinearLayout group;
    private String selected = "";
    private int indexY;
    private boolean split;

    SettingsDirectory(Context context, ScrollView host, String title, Runnable onChange) {
        super(context);
        this.host = host;
        uiScale = AppPreferences.settingsUiScale(context);
        this.onChange = onChange;
        setBaselineAligned(false);
        setOrientation(HORIZONTAL);
        index = column();
        details = column();
        menuScroll = pane(index);
        detailScroll = pane(details);
        back = createText(context, title, 16, COLOR_VALUE, false);
        back.setCompoundDrawablesWithIntrinsicBounds(
                new SettingsIcon(SettingsIcon.Symbol.BACK, COLOR_VALUE, dp(context, 21)), null, null, null);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setMinHeight(dp(context, 48));
        touch(back, 12);
        back.setOnClickListener(v -> back());
        details.addView(back);
        host.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot && split) post(this::requestLayout);
        });
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private ScrollView pane(LinearLayout column) {
        ScrollView pane = new ScrollView(getContext());
        pane.setVerticalScrollBarEnabled(false);
        pane.addView(column, new ScrollView.LayoutParams(-1, -2));
        addView(pane);
        return pane;
    }

    void addFooter(View view) {
        LayoutParams params = new LayoutParams(-1, -2);
        params.topMargin = dp(getContext(), 16);
        index.addView(view, params);
    }

    void showTarget(View target) {
        if (!split) return;
        android.graphics.Rect bounds = new android.graphics.Rect();
        target.getDrawingRect(bounds);
        target.requestRectangleOnScreen(bounds, true);
    }

    LinearLayout group(String title) {
        section = column();
        index.addView(section, new LayoutParams(-1, -2));
        TextView label = createGroupLabel(getContext(), title);
        label.setPadding(dp(getContext(), 12), dp(getContext(), 16), 0, dp(getContext(), 7));
        section.addView(label);
        group = new Group(getContext(), 59);
        section.addView(group);
        return section;
    }

    void showGroup(LinearLayout container, boolean visible) {
        container.setVisibility(visible ? VISIBLE : GONE);
        if (!visible && sections.get(selected) == container) open("");
    }

    SettingsRow add(String key, SettingsIcon.Symbol icon, int tint, String title, String summary,
                    View... cards) {
        SettingsRow row = new SettingsRow(getContext(), icon, tint, title, summary, () -> open(key));
        group.addView(row, new LayoutParams(-1, -2));
        entries.put(key, row);
        sections.put(key, section);
        LinearLayout page = column();
        for (View card : cards) {
            LayoutParams params = new LayoutParams(-1, -2);
            params.topMargin = dp(getContext(), 12);
            page.addView(card, params);
        }
        pages.put(key, page);
        details.addView(page);
        return row;
    }

    String selection() { return selected; }
    boolean inDetail() { return !split && pages.containsKey(selected); }

    void open(String key) {
        if (!pages.containsKey(key) || sections.get(key).getVisibility() == GONE) key = "";
        if (selected.isEmpty() && !key.isEmpty() && !split) indexY = host.getScrollY();
        selected = key;
        render();
        detailScroll.scrollTo(0, 0);
        onChange.run();
        host.scrollTo(0, 0);
    }

    boolean back() {
        if (!inDetail()) return false;
        open("");
        host.post(() -> host.scrollTo(0, indexY));
        return true;
    }

    private void render() {
        String visible = split && selected.isEmpty() ? pages.keySet().iterator().next() : selected;
        menuScroll.setVisibility(inDetail() ? GONE : VISIBLE);
        detailScroll.setVisibility(visible.isEmpty() ? GONE : VISIBLE);
        back.setVisibility(split ? GONE : VISIBLE);
        for (Map.Entry<String, View> page : pages.entrySet()) {
            boolean active = page.getKey().equals(visible);
            page.getValue().setVisibility(active ? VISIBLE : GONE);
            entries.get(page.getKey()).setSelected(active && split);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        float scale = getResources().getConfiguration().fontScale;
        boolean wide = SettingsNavLayout.useSplitTopics(Math.round(width /
                getResources().getDisplayMetrics().density), scale, uiScale);
        if (wide != split) {
            split = wide;
            render();
            post(onChange);
        }
        int paneHeight = -2;
        if (split && host.getHeight() > 0) {
            // Leave room for the page heading and outer insets. Each pane scrolls independently.
            paneHeight = Math.max(dp(getContext(), 180), host.getHeight() - dp(getContext(), 90));
        }
        LayoutParams menu = (LayoutParams) menuScroll.getLayoutParams();
        LayoutParams detail = (LayoutParams) detailScroll.getLayoutParams();
        menu.width = split ? Math.min(dp(getContext(), 340), Math.round(width * .41f)) : -1;
        detail.leftMargin = split ? dp(getContext(), 18) : 0;
        detail.width = split ? width - menu.width - detail.leftMargin : -1;
        menu.height = detail.height = paneHeight;
        super.onMeasure(widthSpec, heightSpec);
    }
}
