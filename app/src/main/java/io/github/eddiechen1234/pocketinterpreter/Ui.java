package io.github.eddiechen1234.pocketinterpreter;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colors (light / dark) and small view factories. The app uses framework views only, no AndroidX. */
final class Ui {
    final Activity a;
    final boolean dark;

    final int bg, surface, surfaceAlt, primary, primaryDark, onPrimary, accent, text, sub, line,
            danger, chip, chipText, panelA, panelB, headerStart, headerEnd, snackBg, snackText;

    Ui(Activity a) {
        this.a = a;
        dark = (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            bg = 0xFF0B1220; surface = 0xFF151E2E; surfaceAlt = 0xFF1B2638;
            primary = 0xFF60A5FA; primaryDark = 0xFF3B82F6; onPrimary = 0xFF0B1220; accent = 0xFF2DD4BF;
            text = 0xFFE5E7EB; sub = 0xFF94A3B8; line = 0xFF243247; danger = 0xFFF87171;
            chip = 0xFF1E2A44; chipText = 0xFF93C5FD; panelA = 0xFF0F2A2A; panelB = 0xFF152340;
            headerStart = 0xFF1E3A8A; headerEnd = 0xFF134E4A; snackBg = 0xFFE5E7EB; snackText = 0xFF0F172A;
        } else {
            bg = 0xFFF3F5FA; surface = 0xFFFFFFFF; surfaceAlt = 0xFFF7F9FC;
            primary = 0xFF2563EB; primaryDark = 0xFF1D4ED8; onPrimary = 0xFFFFFFFF; accent = 0xFF0D9488;
            text = 0xFF0F172A; sub = 0xFF64748B; line = 0xFFE2E8F0; danger = 0xFFDC2626;
            chip = 0xFFEAF1FF; chipText = 0xFF1D4ED8; panelA = 0xFFE7F8F5; panelB = 0xFFEDF3FF;
            headerStart = 0xFF2563EB; headerEnd = 0xFF0D9488; snackBg = 0xFF1F2937; snackText = 0xFFF9FAFB;
        }
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics());
    }

    GradientDrawable round(int color, float radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Touch ripple over a background. */
    Drawable touch(Drawable content, Drawable mask) {
        int rippleColor = dark ? 0x33FFFFFF : 0x220F172A;
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    Drawable touchRound(int color, float radiusDp, int stroke) {
        return touch(round(color, radiusDp, stroke), round(Color.WHITE, radiusDp, 0));
    }

    ImageView icon(int res, int tint, int sizeDp) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Round icon button. bgColor 0 = transparent (ripple only). */
    ImageView iconButton(int res, String description, int tint, int bgColor, int sizeDp, int padDp) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        v.setBackground(touch(bgColor == 0 ? null : oval(bgColor), oval(Color.WHITE)));
        v.setContentDescription(description);
        v.setClickable(true);
        v.setFocusable(true);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Pill button with optional leading icon. */
    TextView button(String s, int iconRes, boolean primaryStyle) {
        TextView b = text(s, 15, primaryStyle ? onPrimary : chipText, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(18), dp(11), dp(18), dp(11));
        b.setBackground(touchRound(primaryStyle ? primary : chip, 24, 0));
        b.setClickable(true);
        b.setFocusable(true);
        if (iconRes != 0) {
            Drawable d = a.getDrawable(iconRes).mutate();
            d.setBounds(0, 0, dp(18), dp(18));
            d.setTint(primaryStyle ? onPrimary : chipText);
            b.setCompoundDrawablesRelative(d, null, null, null);
            b.setCompoundDrawablePadding(dp(6));
        }
        return b;
    }

    /** Small chip, e.g. a category filter. */
    TextView chip(String s, boolean selected) {
        TextView c = text(s, 14, selected ? onPrimary : text, selected);
        c.setPadding(dp(14), dp(7), dp(14), dp(7));
        c.setBackground(touchRound(selected ? primary : surface, 18, selected ? 0 : line));
        c.setClickable(true);
        return c;
    }

    LinearLayout card() {
        LinearLayout c = col();
        c.setBackground(round(surface, 20, line));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout.LayoutParams lp(int w, int h, float weight, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** Full width, wrap height, top margin. */
    LinearLayout.LayoutParams full(int topDp) {
        return lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, topDp, 0, 0);
    }

    /** Horizontal weight cell. */
    LinearLayout.LayoutParams weight(float w, int leftDp) {
        return lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, w, leftDp, 0, 0, 0);
    }

    /** Fixed-size view with a left margin. */
    LinearLayout.LayoutParams size(int wDp, int hDp, int leftDp) {
        return lp(dp(wDp), dp(hDp), 0, leftDp, 0, 0, 0);
    }

    LinearLayout.LayoutParams wrap(int leftDp) {
        return lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, leftDp, 0, 0, 0);
    }
}
