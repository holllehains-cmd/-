package com.stretchmod;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.WeakHashMap;

/**
 * Растяг: игре отдаётся окно другой пропорции, потом оно растягивается на весь экран.
 *  v > 0 : растяг по ширине (в 1 + v/100 раз)
 *  v < 0 : растяг по высоте (в 1 + |v|/100 раз)
 *  v = 0 : выкл
 * Значение можно менять в любой момент, оно применяется постоянно (каждые полсекунды).
 */
final class StretchMenu implements Application.ActivityLifecycleCallbacks {
    private static final int LIMIT = 1000;
    private static final String OVERLAY_TAG = "stretchmod_overlay";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Activity, Boolean> attached = new WeakHashMap<Activity, Boolean>();
    private final SharedPreferences prefs;
    private Activity current;
    private boolean looping;
    private TextView infoView;
    private String lastInfo = "";
    private int v;

    private StretchMenu(Application app) {
        prefs = app.getSharedPreferences("stretchmod", Context.MODE_PRIVATE);
        v = clamp(prefs.getInt("v2", 0));
    }

    static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new StretchMenu(app));
    }

    private static int clamp(int x) {
        return Math.max(-LIMIT, Math.min(LIMIT, x));
    }

    private static String label(int x) {
        if (x == 0) return "Выкл (0%)";
        if (x > 0) return "+" + x + "% - шире";
        return x + "% - выше";
    }

    /** Вид игры: сначала по имени класса UnityPlayer/Godot, иначе самый большой не-наш вид экрана. */
    private static View findPlayer(Activity a) {
        View c = a.findViewById(android.R.id.content);
        if (!(c instanceof ViewGroup)) return null;
        View found = findByName((ViewGroup) c);
        if (found != null) return found;
        ViewGroup g = (ViewGroup) c;
        View best = null;
        long bestArea = -1;
        for (int i = 0; i < g.getChildCount(); i++) {
            View ch = g.getChildAt(i);
            if (OVERLAY_TAG.equals(ch.getTag())) continue;
            long area = (long) ch.getWidth() * ch.getHeight();
            if (area > bestArea) { bestArea = area; best = ch; }
        }
        return best;
    }

    private static View findByName(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View ch = g.getChildAt(i);
            if (OVERLAY_TAG.equals(ch.getTag())) continue;
            String name = ch.getClass().getName();
            // ТУТ ДОБАВЛЕН ПОИСК GODOT И GL
            if (name.contains("UnityPlayer") || name.contains("Godot") || name.contains("GL") || name.contains("Surface")) return ch;
            if (ch instanceof ViewGroup) {
                View r = findByName((ViewGroup) ch);
                if (r != null) return r;
            }
        }
        return null;
    }

    private void report(String info) {
        if (info.equals(lastInfo)) return;
        lastInfo = info;
        Log.d("StretchMod", info);
        if (infoView != null) infoView.setText(info);
    }

    /** Ставим растяг заново каждый раз, чтобы игра не могла его сбросить. */
    private void apply(Activity a) {
        View p = findPlayer(a);
        if (p == null) { report("вид игры не найден"); return; }
        if (!(p.getParent() instanceof ViewGroup)) { report("нет родителя у вида игры"); return; }
        ViewGroup parent = (ViewGroup) p.getParent();
        int cw = parent.getWidth(), ch = parent.getHeight();
        if (cw <= 0 || ch <= 0) return;

        float f = 1f + Math.abs(v) / 100f;
        boolean horiz = v > 0, vert = v < 0;

        int tw = ViewGroup.LayoutParams.MATCH_PARENT;
        int th = ViewGroup.LayoutParams.MATCH_PARENT;
        if (horiz) tw = Math.max(2, Math.round(cw / f));
        if (vert) th = Math.max(2, Math.round(ch / f));

        ViewGroup.LayoutParams lp = p.getLayoutParams();
        boolean changed = false;
        if (lp.width != tw || lp.height != th) {
            lp.width = tw;
            lp.height = th;
            changed = true;
        }
        if (lp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) lp;
            if (fl.gravity != Gravity.CENTER) {
                fl.gravity = Gravity.CENTER;
                changed = true;
            }
        }
        if (changed) {
            p.setLayoutParams(lp);
            p.requestLayout();
        }

        float sx = horiz ? f : 1f;
        float sy = vert ? f : 1f;
        if (p.getScaleX() != sx) p.setScaleX(sx);
        if (p.getScaleY() != sy) p.setScaleY(sy);

        report(p.getClass().getSimpleName() + " " + p.getWidth() + "x" + p.getHeight()
                + " | родитель " + cw + "x" + ch + " | масштаб " + sx + "/" + sy + " | детей " + ((ViewGroup) p.getParent()).getChildCount());
    }

    private final Runnable applyTask = new Runnable() {
        @Override public void run() {
            Activity a = current;
            if (a != null) apply(a);
        }
    };

    private void scheduleApply(long delay) {
        handler.removeCallbacks(applyTask);
        handler.postDelayed(applyTask, delay);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Activity a = current;
            if (a != null) apply(a);
            handler.postDelayed(this, 500);
        }
    };

    private void save() {
        prefs.edit().putInt("v2", v).apply();
    }

    private static int dp(float d, int x) { return (int) (x * d + 0.5f); }

    private static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private Button smallButton(Activity a, String text) {
        Button b = new Button(a);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private void attach(final Activity a) {
        final float d = a.getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(a);
        root.setTag(OVERLAY_TAG);

        final LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(d, 12), dp(d, 12), dp(d, 12), dp(d, 12));
        panel.setBackground(round(0xE6202020, 12 * d));
        panel.setVisibility(View.GONE);

        TextView title = new TextView(a);
        title.setText("Растяг");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(16);
        panel.addView(title);

        final TextView text = new TextView(a);
        text.setText(label(v));
        text.setTextColor(0xFFCCCCCC);
        panel.addView(text);

        final SeekBar sb = new SeekBar(a);
        sb.setMax(2 * LIMIT);
        sb.setProgress(v + LIMIT);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                v = p - LIMIT;
                text.setText(label(v));
                scheduleApply(0);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                save();
                scheduleApply(0);
            }
        });
        panel.addView(sb);

        final View.OnClickListener stepper = new View.OnClickListener() {
            @Override public void onClick(View view) {
                Object tag = view.getTag();
                int delta = tag instanceof Integer ? (Integer) tag : 0;
                v = delta == 0 ? 0 : clamp(v + delta);
                text.setText(label(v));
                sb.setProgress(v + LIMIT);
                save();
                scheduleApply(0);
            }
        };

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button minus = smallButton(a, "−10");
        minus.setTag(Integer.valueOf(-10));
        minus.setOnClickListener(stepper);
        Button plus = smallButton(a, "+10");
        plus.setTag(Integer.valueOf(10));
        plus.setOnClickListener(stepper);
        Button reset = smallButton(a, "Сброс");
        reset.setTag(Integer.valueOf(0));
        reset.setOnClickListener(stepper);
        Button close = smallButton(a, "Скрыть");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { panel.setVisibility(View.GONE); }
        });
        Button[] all = new Button[] { minus, plus, reset, close };
        for (int i = 0; i < all.length; i++) {
            row.addView(all[i], new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        panel.addView(row);

        TextView info = new TextView(a);
        info.setTextSize(10);
        info.setTextColor(0xFF999999);
        info.setText(lastInfo);
        panel.addView(info);
        infoView = info;

        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(
                dp(d, 300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        pl.setMargins(dp(d, 8), dp(d, 60), 0, 0);
        root.addView(panel, pl);

        Button fab = new Button(a);
        fab.setText("≡");
        fab.setTextColor(0xFFFFFFFF);
        fab.setPadding(0, 0, 0, 0);
        fab.setBackground(round(0x99000000, 22 * d));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(
                dp(d, 44), dp(d, 44), Gravity.TOP | Gravity.START);
        fl.setMargins(dp(d, 8), dp(d, 8), 0, 0);
        root.addView(fab, fl);

        a.addContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View content = a.findViewById(android.R.id.content);
        if (content != null) {
            content.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() { scheduleApply(0); }
                    });
        }
    }

    @Override public void onActivityResumed(Activity a) {
        current = a;
        if (!attached.containsKey(a)) {
            attached.put(a, Boolean.TRUE);
            try { attach(a); } catch (Throwable t) { Log.e("StretchMod", "attach failed", t); }
        }
        if (!looping) {
            looping = true;
            handler.postDelayed(tick, 500);
        }
        long[] delays = new long[] { 0, 300, 1000, 2500 };
        for (int i = 0; i < delays.length; i++) handler.postDelayed(applyTask, delays[i]);
    }
    @Override public void onActivityDestroyed(Activity a) { if (current == a) current = null; }
    @Override public void onActivityPaused(Activity a) { }
    @Override public void onActivityCreated(Activity a, Bundle b) { }
    @Override public void onActivityStarted(Activity a) { }
    @Override public void onActivityStopped(Activity a) { }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
}
