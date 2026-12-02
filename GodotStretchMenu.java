package com.stretchmod;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.WeakHashMap;

public class GodotStretchMenu implements Application.ActivityLifecycleCallbacks {
    private static final String TAG = "GodotStretch";
    
    private Activity mActivity;
    private View mGameView;
    private float currentScale = 1.0f;
    private LinearLayout mPanel;
    private boolean mVisible = false;
    private boolean isAttached = false;

    public static class Installer implements Application.ActivityLifecycleCallbacks {
        private final WeakHashMap<Activity, GodotStretchMenu> mInstalled = new WeakHashMap<>();

        // ПЕРЕДЕЛАЛИ НА RESUMED, чтобы не крашить Godot
        @Override public void onActivityResumed(Activity a) {
            if (mInstalled.containsKey(a)) return;
            GodotStretchMenu menu = new GodotStretchMenu();
            menu.attach(a);
            mInstalled.put(a, menu);
        }
        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityStarted(Activity a) {}
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        @Override public void onActivityDestroyed(Activity a) { mInstalled.remove(a); }
    }

    void attach(Activity a) {
        mActivity = a;
        if (isAttached) return;

        a.getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            boolean done = false;
            @Override public void onGlobalLayout() {
                if (done) return;
                ViewGroup root = (ViewGroup) a.getWindow().getDecorView();
                mGameView = findGameView(root);
                if (mGameView == null) return;
                done = true;
                isAttached = true;
                buildOverlay(a, root);
            }
        });
    }

    View findGameView(ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            String name = v.getClass().getName();
            if (name.contains("Godot") || name.contains("GLSurface")) {
                return v;
            }
            if (v instanceof ViewGroup) {
                View res = findGameView((ViewGroup) v);
                if (res != null) return res;
            }
        }
        return null;
    }

    void buildOverlay(Activity a, ViewGroup root) {
        DisplayMetrics dm = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getMetrics(dm);
        float dp = dm.density;
        int screenW = dm.widthPixels;

        Button toggle = new Button(a);
        toggle.setText("↔");
        toggle.setTextSize(20);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(0xCC1A1A2E);
        btnBg.setCornerRadius(8 * dp);
        toggle.setBackground(btnBg);
        toggle.setTextColor(0xFFFFFFFF);

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams((int)(50*dp), (int)(50*dp));
        tlp.gravity = Gravity.TOP | Gravity.START;
        tlp.topMargin = (int)(50*dp);
        tlp.leftMargin = screenW - (int)(60*dp);
        toggle.setLayoutParams(tlp);

        mPanel = new LinearLayout(a);
        mPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pBg = new GradientDrawable();
        pBg.setColor(0xEE0D0D1A);
        pBg.setCornerRadius(12 * dp);
        mPanel.setBackground(pBg);
        mPanel.setPadding((int)(16*dp), (int)(16*dp), (int)(16*dp), (int)(16*dp));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams((int)(240*dp), ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.gravity = Gravity.TOP | Gravity.START;
        plp.topMargin = (int)(110*dp);
        plp.leftMargin = screenW - (int)(250*dp);
        mPanel.setLayoutParams(plp);

        TextView title = new TextView(a);
        title.setText("Godot Растяг");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(16);
        mPanel.addView(title);

        final TextView valTv = new TextView(a);
        valTv.setText("100%");
        valTv.setTextColor(0xFFE94560);
        mPanel.addView(valTv);

        SeekBar sb = new SeekBar(a);
        sb.setMax(100);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentScale = 1.0f + (progress / 100.0f);
                valTv.setText(Math.round(currentScale * 100) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        mPanel.addView(sb);

        Button apply = new Button(a);
        apply.setText("Применить");
        apply.setAllCaps(false);
        apply.setOnClickListener(v -> {
            if (mGameView != null) {
                mGameView.setScaleX(currentScale);
                mGameView.setScaleY(currentScale);
                Log.d(TAG, "Applied scale: " + currentScale);
            }
        });
        mPanel.addView(apply);

        mPanel.setVisibility(View.GONE);

        FrameLayout overlay = new FrameLayout(a);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        overlay.setLayoutParams(olp);
        overlay.addView(toggle);
        overlay.addView(mPanel);

        toggle.setOnClickListener(v -> {
            mVisible = !mVisible;
            mPanel.setVisibility(mVisible ? View.VISIBLE : View.GONE);
        });

        root.addView(overlay);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
