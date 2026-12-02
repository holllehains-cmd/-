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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.WeakHashMap;

final class StretchMenu implements Application.ActivityLifecycleCallbacks {
    private static final int LIMIT = 1000;
    private static final String OVERLAY_TAG = "stretchmod_overlay";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Activity, Boolean> attached = new WeakHashMap<>();
    private final SharedPreferences prefs;
    private Activity current;
    private boolean looping;
    private TextView infoView;
    private String lastInfo = "";
    private int v;
    
    private float currentScaleX = 1f;
    private float currentScaleY = 1f;
    private View godotView = null;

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

    // Ищем именно GodotView (он наследуется от GLSurfaceView)
    private static View findGodotView(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View ch = g.getChildAt(i);
            if (OVERLAY_TAG.equals(ch.getTag())) continue;
            String name = ch.getClass().getName();
            if (name.contains("GodotView") || name.contains("GLSurfaceView")) {
                return ch;
            }
            if (ch instanceof ViewGroup) {
                View r = findGodotView((ViewGroup) ch);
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

    private void apply(Activity a) {
        if (godotView == null) {
            View root = a.findViewById(android.R.id.content);
            if (root instanceof ViewGroup) {
                godotView = findGodotView((ViewGroup) root);
                if (godotView != null) {
                    // Оборачиваем для перехвата тача
                    wrapGodotView();
                }
            }
        }
        
        if (godotView == null) { report("GodotView не найден"); return; }

        float f = 1f + Math.abs(v) / 100f;
        
        // В Godot мы применяем визуальный масштаб (зум/растяг), 
        // чтобы не сломать EGL-контекст
        float targetSX = v > 0 ? f : 1f;
        float targetSY = v < 0 ? f : 1f;

        if (currentScaleX != targetSX || currentScaleY != targetSY) {
            currentScaleX = targetSX;
            currentScaleY = targetSY;
            godotView.setScaleX(currentScaleX);
            godotView.setScaleY(currentScaleY);
        }

        report("Godot: " + godotView.getWidth() + "x" + godotView.getHeight() + " | масштаб " + currentScaleX + "/" + currentScaleY);
    }

    // Перехватываем тач, чтобы координаты не съезжали при масштабировании
    private void wrapGodotView() {
        if (godotView.getParent() instanceof FrameLayout) return; // Уже обернут или это FrameLayout

        ViewGroup parent = (ViewGroup) godotView.getParent();
        int index = parent.indexOfChild(godotView);
        ViewGroup.LayoutParams lp = godotView.getLayoutParams();
        
        parent.removeView(godotView);

        FrameLayout wrapper = new FrameLayout(godotView.getContext()) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                // Корректируем координаты тача под масштаб
                event.setLocation(event.getX() / currentScaleX, event.getY() / currentScaleY);
                return super.dispatchTouchEvent(event);
            }
        };
        wrapper.setLayoutParams(lp);
        wrapper.addView(godotView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        
        parent.addView(wrapper, index, lp);
    }

    private final Runnable applyTask = new Runnable() {
        @Override public void run() {
            if (current != null) apply(current);
        }
    };

    private void scheduleApply(long delay) {
        handler.removeCallbacks(applyTask);
        handler.postDelayed(applyTask, delay);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (current != null) apply(current);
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
        title.setText("Растяг (Godot Safe)");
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
        minus.setTag(-10); minus.setOnClickListener(stepper);
        Button plus = smallButton(a, "+10");
        plus.setTag(10); plus.setOnClickListener(stepper);
        Button reset = smallButton(a, "Сброс");
        reset.setTag(0); reset.setOnClickListener(stepper);
        Button close = smallButton(a, "Скрыть");
        close.setOnClickListener(v -> panel.setVisibility(View.GONE));
        Button[] all = new Button[] { minus, plus, reset, close };
        for (Button b : all) row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(row);

        TextView info = new TextView(a);
        info.setTextSize(10);
        info.setTextColor(0xFF999999);
        info.setText(lastInfo);
        panel.addView(info);
        infoView = info;

        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(d, 300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        pl.setMargins(dp(d, 8), dp(d, 60), 0, 0);
        root.addView(panel, pl);

        Button fab = new Button(a);
        fab.setText("≡");
        fab.setTextColor(0xFFFFFFFF);
        fab.setPadding(0, 0, 0, 0);
        fab.setBackground(round(0x99000000, 22 * d));
        fab.setOnClickListener(v -> panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(dp(d, 44), dp(d, 44), Gravity.TOP | Gravity.START);
        fl.setMargins(dp(d, 8), dp(d, 8), 0, 0);
        root.addView(fab, fl);

        a.addContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override public void onActivityResumed(Activity a) {
        current = a;
        godotView = null; // Сбрасываем кеш при возврате в игру
        if (!attached.containsKey(a)) {
            attached.put(a, Boolean.TRUE);
            try { attach(a); } catch (Throwable t) { Log.e("StretchMod", "attach failed", t); }
        }
        if (!looping) {
            looping = true;
            handler.postDelayed(tick, 500);
        }
        for (long d : new long[]{0, 300, 1000}) handler.postDelayed(applyTask, d);
    }
    @Override public void onActivityDestroyed(Activity a) { if (current == a) current = null; }
    @Override public void onActivityPaused(Activity a) { }
    @Override public void onActivityCreated(Activity a, Bundle b) { }
    @Override public void onActivityStarted(Activity a) { }
    @Override public void onActivityStopped(Activity a) { }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
}
