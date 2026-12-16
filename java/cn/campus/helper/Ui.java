package cn.campus.helper;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;

final class Ui {
    static boolean isDark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static int bg(Context c) { return isDark(c) ? 0xFF000000 : 0xFFF2F1F6; }
    static int cardBg(Context c) { return isDark(c) ? 0xFF1C1C1E : 0xFFFFFFFF; }
    static int primary(Context c) { return isDark(c) ? 0xFF0A84FF : 0xFF007AFF; }
    static int secondaryBg(Context c) { return isDark(c) ? 0xFF1F3A5F : 0xFFE3EEFF; }
    static int secondaryText(Context c) { return isDark(c) ? 0xFFD6E6FF : 0xFF00326E; }
    static int surfaceVariant(Context c) { return isDark(c) ? 0xFF2C2C2E : 0xFFE5E5EA; }
    static int textPrimary(Context c) { return isDark(c) ? 0xFFFFFFFF : 0xFF000000; }
    static int textMuted(Context c) { return isDark(c) ? 0xFF8D8D93 : 0xFF8A8A8E; }
    static int dangerBg(Context c) { return isDark(c) ? 0xFF3A1C1E : 0xFFFFE5E5; }
    static int dangerText(Context c) { return isDark(c) ? 0xFFFF453A : 0xFFD70015; }
    static int successText(Context c) { return isDark(c) ? 0xFF30D158 : 0xFF248A3D; }
    static int warningText(Context c) { return isDark(c) ? 0xFFFF9F0A : 0xFFC93400; }

    static int dp(Context c, int n) {
        return (int)(n * c.getResources().getDisplayMetrics().density + .5f);
    }

    static GradientDrawable shape(Context c, int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static void applyLightSystemBars(Activity a) {
        Window w = a.getWindow();
        w.getDecorView();
        int barColor = bg(a);
        w.setStatusBarColor(barColor);
        w.setNavigationBarColor(barColor);
        boolean dark = isDark(a);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(true);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        } else {
            int flags = 0;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    static ScrollView page(Activity a, LinearLayout[] outOuter) {
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg(a));
        LinearLayout outer = new LinearLayout(a);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(a, 16), dp(a, 10), dp(a, 16), dp(a, 20));
        scroll.addView(outer);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        outOuter[0] = outer;
        return scroll;
    }

    static TextView text(Context c, String value, int size, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static TextView sectionTitle(Context c, LinearLayout parent, String title) {
        TextView t = text(c, title, 17, textPrimary(c));
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, 0, 0, dp(c, 8));
        parent.addView(t);
        return t;
    }

    static LinearLayout card(Context c, LinearLayout outer) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        box.setBackground(shape(c, cardBg(c), 16));
        if (!isDark(c)) box.setElevation(dp(c, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(c, 12);
        outer.addView(box, lp);
        return box;
    }

    static void styleButton(Context c, Button b, int bgColor, int textColor, int radiusDp) {
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setStateListAnimator(null);
        b.setElevation(0f);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setBackground(shape(c, bgColor, radiusDp));
    }

    static Button button(Context c, String label, LinearLayout parent, int bgColor, int textColor) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(15);
        styleButton(c, b, bgColor, textColor, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(c, 44));
        lp.topMargin = dp(c, 8);
        parent.addView(b, lp);
        return b;
    }

    static Button button(Context c, String label, LinearLayout parent, boolean isPrimary) {
        return button(c, label, parent, isPrimary ? primary(c) : secondaryBg(c), isPrimary ? Color.WHITE : secondaryText(c));
    }

    static EditText input(Context c, LinearLayout parent, String label, boolean secret) {
        parent.addView(text(c, label, 13, textMuted(c)));
        EditText edit = new EditText(c);
        edit.setSingleLine(true);
        edit.setTextSize(15);
        edit.setTextColor(textPrimary(c));
        edit.setHintTextColor(textMuted(c));
        edit.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        edit.setBackground(shape(c, surfaceVariant(c), 10));
        edit.setInputType(secret ? 129 : 1);
        edit.setSaveEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(c, 44));
        lp.topMargin = dp(c, 5);
        lp.bottomMargin = dp(c, 10);
        parent.addView(edit, lp);
        return edit;
    }

    static Spinner spinner(Context c, LinearLayout parent, String label, String[] items, int selected) {
        parent.addView(text(c, label, 13, textMuted(c)));
        Spinner s = new Spinner(c);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(c, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);
        s.setSelection(Math.max(0, Math.min(items.length - 1, selected)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(c, 44));
        lp.bottomMargin = dp(c, 8);
        parent.addView(s, lp);
        return s;
    }

    static boolean setRecentTaskHidden(Activity a, boolean hidden) {
        try {
            ActivityManager manager = (ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE);
            for (ActivityManager.AppTask task : manager.getAppTasks()) {
                if (task.getTaskInfo().id == a.getTaskId()) {
                    task.setExcludeFromRecents(hidden);
                    Intent current = new Intent(a.getIntent());
                    if (hidden) current.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                    else current.setFlags(current.getFlags() & ~Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                    a.setIntent(current);
                    return true;
                }
            }
        } catch (RuntimeException ignored) {}
        return false;
    }
}
