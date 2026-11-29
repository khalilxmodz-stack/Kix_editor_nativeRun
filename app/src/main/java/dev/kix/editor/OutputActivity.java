package dev.kix.editor;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class OutputActivity extends Activity {
    public static final String EXTRA_OUTPUT = "dev.kix.editor.extra.OUTPUT";
    public static final String EXTRA_STATUS = "dev.kix.editor.extra.STATUS";
    private static volatile OutputActivity active;
    private static volatile String pendingOutput;
    private static volatile String pendingStatus;
    private volatile boolean uiReady;
    private TextView console, state;
    private Button stop;
    private static volatile Runnable stopAction;
    private String latestOutput = "";
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onCreate(Bundle stateBundle) {
        super.onCreate(stateBundle);
        active = this;
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(12), dp(8), dp(12), dp(10));
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("KIX  /  OUTPUT");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1f));
        Button copy = new Button(this);
        copy.setText("Copy all");
        copy.setAllCaps(false);
        header.addView(copy, new LinearLayout.LayoutParams(-2, dp(44)));
        stop = new Button(this);
        stop.setText("Stop");
        stop.setAllCaps(false);
        header.addView(stop, new LinearLayout.LayoutParams(-2, dp(44)));
        root.addView(header);

        state = new TextView(this);
        state.setTextColor(Color.rgb(115,190,145));
        state.setTextSize(12);
        state.setPadding(0, 0, 0, dp(8));
        root.addView(state);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        console = new TextView(this);
        console.setTextColor(Color.rgb(220,230,220));
        console.setTextSize(14);
        console.setTypeface(Typeface.MONOSPACE);
        console.setTextIsSelectable(true);
        console.setGravity(Gravity.TOP | Gravity.START);
        console.setPadding(dp(12), dp(12), dp(12), dp(18));
        console.setBackgroundColor(Color.rgb(5,8,7));
        scroll.addView(console, new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1f));

        Button back = new Button(this);
        back.setText("Back to editor");
        back.setAllCaps(false);
        root.addView(back, new LinearLayout.LayoutParams(-1,dp(48)));
        back.setOnClickListener(v -> finish());
        copy.setOnClickListener(v -> copyOutput());
        stop.setOnClickListener(v -> {
            Runnable action = stopAction;
            if (action != null) action.run();
            else Toast.makeText(this, "No running program", Toast.LENGTH_SHORT).show();
        });
        uiReady = true;
        String firstOutput = pendingOutput != null ? pendingOutput : getIntent().getStringExtra(EXTRA_OUTPUT);
        String firstStatus = pendingStatus != null ? pendingStatus : getIntent().getStringExtra(EXTRA_STATUS);
        pendingOutput = null;
        pendingStatus = null;
        update(firstOutput, firstStatus);
    }

    public static void setStopAction(Runnable action) {
        stopAction = action;
    }

    public static void update(String message, String statusText) {
        OutputActivity screen = active;
        if (screen == null || !screen.uiReady) {
            pendingOutput = message;
            pendingStatus = statusText;
            return;
        }
        screen.runOnUiThread(() -> {
            screen.latestOutput = message == null ? "" : message;
            screen.console.setText(screen.latestOutput);
            screen.state.setText(statusText == null ? "" : statusText);
            screen.console.post(() -> {
                if (screen.console.getParent() instanceof ScrollView)
                    ((ScrollView)screen.console.getParent()).fullScroll(ScrollView.FOCUS_DOWN);
            });
        });
    }

    private void copyOutput() {
        ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this,"Clipboard unavailable",Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("KIX output",latestOutput));
        Toast.makeText(this,"Output copied",Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        if (active == this) active = null;
        super.onDestroy();
    }
}