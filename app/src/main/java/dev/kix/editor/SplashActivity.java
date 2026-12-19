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
import android.widget.ImageView;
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
        getWindow().setStatusBarColor(Color.rgb(7, 13, 25));
        getWindow().setNavigationBarColor(Color.rgb(7, 13, 25));
        getWindow().getDecorView().setSystemUiVisibility(0);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(7, 13, 25));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(28), 0, dp(28), 0);
        root.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        FrameLayout logoFrame = new FrameLayout(this);
        GradientDrawable logoBorder = new GradientDrawable();
        logoBorder.setColor(Color.rgb(13, 28, 49));
        logoBorder.setCornerRadius(dp(28));
        logoBorder.setStroke(dp(2), Color.rgb(60, 139, 238));
        logoFrame.setBackground(logoBorder);
        logoFrame.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(160), dp(160));
        logoParams.bottomMargin = dp(25);
        content.addView(logoFrame, logoParams);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.kix_app_icon);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("KIX language logo");
        logoFrame.addView(logo, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        TextView title = new TextView(this);
        title.setText("KIX EDITOR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setLetterSpacing(.15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("KIX Compiler 0.50.3  •  Native Android IDE");
        subtitle.setTextColor(Color.rgb(151, 174, 204));
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(-2, -2);
        subtitleParams.topMargin = dp(9);
        subtitleParams.bottomMargin = dp(32);
        content.addView(subtitle, subtitleParams);

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(64, 145, 245)));
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.rgb(64, 145, 245)));
        content.addView(progress, new LinearLayout.LayoutParams(dp(170), dp(3)));

        TextView loading = new TextView(this);
        loading.setText("Preparing workspace");
        loading.setTextColor(Color.rgb(116, 139, 169));
        loading.setTextSize(11);
        loading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams loadingParams = new LinearLayout.LayoutParams(-2, -2);
        loadingParams.topMargin = dp(14);
        content.addView(loading, loadingParams);

        setContentView(root);
        handler.postDelayed(launchEditor, 1050);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(launchEditor);
        super.onDestroy();
    }
}
