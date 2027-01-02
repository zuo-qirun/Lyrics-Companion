package com.zuoqirun.lyricscompanion;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

/** Shared, flat settings surfaces. All dimensions are in dp except text sizes (sp). */
final class SettingsStyleHelper {
    static final int COLOR_BACKGROUND = 0xFF101114;
    static final int COLOR_CARD_BG = 0xFF1D1E22;
    static final int COLOR_TEXT_PRIMARY = 0xFFF6F6FA;
    static final int COLOR_TEXT_SECONDARY = 0xFFB2B4BF;
    static final int COLOR_VALUE = 0xFF74B9FF;
    static final int COLOR_DIVIDER = 0xFF36373E;
    static final int COLOR_SELECTED = 0xFF233C58;
    static final int COLOR_PRESSED = 0xFF393B43;
    static final int COLOR_CONTROL = 0xFF2D2E35;
    static final int COLOR_ON = 0xFF36C875;

    private SettingsStyleHelper() {}

    static int dp(Context context, float dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable fill(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(context, radius));
        shape.setColor(color);
        return shape;
    }

    static void touch(View view, int radius) {
        StateListDrawable states = new StateListDrawable();
        int[] triggers = {android.R.attr.state_pressed, android.R.attr.state_focused,
                android.R.attr.state_selected};
        for (int trigger : triggers) {
            states.addState(new int[]{trigger}, fill(view.getContext(),
                    trigger == android.R.attr.state_selected ? COLOR_SELECTED : COLOR_PRESSED, radius));
        }
        states.addState(new int[0], fill(view.getContext(), 0, radius));
        view.setBackground(states);
        view.setFocusable(true);
    }

    static LinearLayout createCard(Context context, String title) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 12));
        card.setBackground(fill(context, COLOR_CARD_BG, 18));
        if (title != null && !title.isEmpty()) {
            card.addView(heading(context, title));
        }
        return card;
    }

    static TextView heading(Context context, String title) {
        TextView heading = createText(context, title, 18, COLOR_TEXT_PRIMARY, true);
        heading.setPadding(0, 0, 0, dp(context, 6));
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading, true);
        return heading;
    }

    static TextView createText(Context context, String text, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    static TextView createLabel(Context context, String text) {
        return createText(context, text, 15, COLOR_TEXT_PRIMARY, false);
    }

    static TextView createHelpText(Context context, String text) {
        TextView note = createText(context, text, 13, COLOR_TEXT_SECONDARY, false);
        note.setPadding(0, dp(context, 5), 0, dp(context, 6));
        note.setLineSpacing(0f, 1.16f);
        return note;
    }

    static TextView createGroupLabel(Context context, String text) {
        TextView label = createText(context, text, 13, COLOR_TEXT_SECONDARY, true);
        label.setPadding(0, dp(context, 12), 0, dp(context, 6));
        return label;
    }

    static View createDivider(Context context) {
        View line = new View(context);
        line.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Math.max(1, dp(context, .5f)));
        params.topMargin = dp(context, 8);
        params.bottomMargin = dp(context, 4);
        line.setLayoutParams(params);
        return line;
    }

    static MaterialSwitch toggle(Context context, String title, String detail) {
        MaterialSwitch view = new MaterialSwitch(context);
        styleToggle(view);
        if (detail == null || detail.isEmpty()) {
            view.setText(title);
        } else {
            SpannableString text = new SpannableString(title + "\n" + detail);
            text.setSpan(new RelativeSizeSpan(.82f), title.length() + 1, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(COLOR_TEXT_SECONDARY), title.length() + 1,
                    text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            view.setText(text);
        }
        return view;
    }

    static void styleToggle(MaterialSwitch view) {
        Context context = view.getContext();
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTextColor(COLOR_TEXT_PRIMARY);
        view.setTextSize(16f);
        view.setLineSpacing(0, 1.1f);
        view.setMinHeight(dp(context, 52));
        view.setSwitchPadding(dp(context, 12));
        view.setPadding(0, dp(context, 10), 0, dp(context, 10));
        view.setTrackTintList(new ColorStateList(new int[][]{
                {android.R.attr.state_checked}, {}}, new int[]{COLOR_ON, 0xFF52535B}));
        view.setTrackDecorationTintList(ColorStateList.valueOf(0));
        view.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        touch(view, 10);
    }

    static Spinner choice(Context context) {
        Spinner spinner = new Spinner(context, Spinner.MODE_DIALOG);
        spinner.setTag(R.id.settings_choice, true);
        spinner.setMinimumHeight(dp(context, 48));
        spinner.setPadding(0, 0, 0, 0);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, fill(context, COLOR_PRESSED, 12));
        states.addState(new int[]{android.R.attr.state_focused}, fill(context, COLOR_SELECTED, 12));
        states.addState(new int[0], fill(context, COLOR_CONTROL, 12));
        spinner.setBackground(states);
        return spinner;
    }

    static MaterialButton button(Context context, String label, boolean primary) {
        MaterialButton button = new MaterialButton(context);
        button.setText(label);
        button.setTextSize(15f);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setInsetTop(dp(context, 3));
        button.setInsetBottom(dp(context, 3));
        button.setMinHeight(dp(context, 50));
        button.setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9));
        button.setCornerRadius(dp(context, 13));
        button.setTextColor(primary ? 0xFFFFFFFF : COLOR_VALUE);
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? 0xFF1766CE : COLOR_CONTROL));
        button.setRippleColor(ColorStateList.valueOf(0x40FFFFFF));
        return button;
    }

    /** Draw separators only between visible rows, including after a dependency changes. */
    @android.annotation.SuppressLint("ViewConstructor") // The divider inset is supplied by the section builder.
    static final class Group extends LinearLayout {
        private final Paint line = new Paint();
        private final int inset;

        Group(Context context, int startDp) {
            super(context);
            setOrientation(VERTICAL);
            inset = dp(context, startDp);
            line.setColor(COLOR_DIVIDER);
            line.setStrokeWidth(Math.max(1, dp(context, .5f)));
            setBackground(fill(context, COLOR_CARD_BG, 18));
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            View previous = null;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                if (previous != null && !child.isSelected() && !previous.isSelected()) {
                    int y = (previous.getBottom() + child.getTop()) / 2;
                    canvas.drawLine(inset, y, getWidth() - getPaddingRight(), y, line);
                }
                previous = child;
            }
        }
    }
}
