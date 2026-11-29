package dev.kix.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public class SplashActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable launchEditor = () -> {
        startActivity(new Intent(SplashActivity.this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    };

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + .5f);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8, 10, 15));
        getWindow().setNavigationBarColor(Color.rgb(8, 10, 15));
        getWindow().getDecorView().setSystemUiVisibility(0);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(8, 10, 15));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(28), 0, dp(28), 0);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        root.addView(content, cp);

        FrameLayout mark = new FrameLayout(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(210), dp(210));
        mp.bottomMargin = dp(28);
        content.addView(mark, mp);
        TextView diamond = new TextView(this);
        GradientDrawable tile = new GradientDrawable();
        tile.setColor(Color.rgb(255, 190, 0));
        tile.setCornerRadius(dp(27));
        diamond.setBackground(tile);
        diamond.setRotation(45f);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(dp(145), dp(145), Gravity.CENTER);
        mark.addView(diamond, dp);

        TextView logo = new TextView(this);
        logo.setText("Kix");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(58);
        logo.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        logo.setShadowLayer(dp(8), dp(2), dp(5), 0x99000000);
        logo.setGravity(Gravity.CENTER);
        mark.addView(logo, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this);
        title.setText("KIX EDITOR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setLetterSpacing(.16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Native development. Built for KIX.");
        subtitle.setTextColor(Color.rgb(145, 157, 176));
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = dp(9);
        sp.bottomMargin = dp(34);
        content.addView(subtitle, sp);

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 190, 0)));
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 190, 0)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(170), dp(3));
        content.addView(progress, pp);

        TextView loading = new TextView(this);
        loading.setText("Preparing workspace");
        loading.setTextColor(Color.rgb(116, 129, 148));
        loading.setTextSize(11);
        loading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(14);
        content.addView(loading, lp);

        setContentView(root);
        handler.postDelayed(launchEditor, 1050);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(launchEditor);
        super.onDestroy();
    }
}
