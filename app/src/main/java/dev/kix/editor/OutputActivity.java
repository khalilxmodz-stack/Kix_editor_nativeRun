package dev.kix.editor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class OutputActivity extends Activity {
    public static final String EXTRA_OUTPUT = "dev.kix.editor.extra.OUTPUT";
    public static final String EXTRA_STATUS = "dev.kix.editor.extra.STATUS";

    private static volatile OutputActivity active;
    private static volatile String pendingOutput, pendingStatus;
    private volatile boolean uiReady;
    private TextView console, state;
    private EditText input;
    private Button send;
    private static volatile Runnable stopAction;
    public interface InputAction { void send(String line); }
    private static volatile InputAction inputAction;
    private String latestOutput = "";

    private int dp(float n) {
        return (int)(n * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void styleButton(Button button, boolean primary) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? Color.rgb(22, 103, 215) : Color.rgb(18, 43, 76));
        background.setCornerRadius(dp(11));
        background.setStroke(dp(1), primary ? Color.rgb(133, 190, 255) : Color.rgb(61, 133, 224));
        button.setBackground(background);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        active = this;
        getWindow().setStatusBarColor(Color.rgb(7, 13, 25));
        getWindow().setNavigationBarColor(Color.rgb(7, 13, 25));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(7, 13, 25));
        root.setPadding(dp(8), dp(8), dp(8), dp(8));
        setContentView(root);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        Button copy = new Button(this);
        copy.setText("Copy");
        styleButton(copy, false);
        Button stop = new Button(this);
        stop.setText("Stop");
        styleButton(stop, true);
        Button back = new Button(this);
        back.setText("Editor");
        styleButton(back, false);
        for (Button action : new Button[]{copy, stop, back}) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(40), 1f);
            params.setMargins(dp(3), dp(2), dp(3), dp(2));
            toolbar.addView(action, params);
        }
        root.addView(toolbar);

        state = new TextView(this);
        state.setTextColor(Color.rgb(135, 166, 203));
        state.setTextSize(10);
        state.setPadding(dp(4), dp(5), dp(4), dp(5));
        root.addView(state);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        GradientDrawable consoleBackground = new GradientDrawable();
        consoleBackground.setColor(Color.rgb(4, 9, 17));
        consoleBackground.setCornerRadius(dp(12));
        consoleBackground.setStroke(dp(1), Color.rgb(39, 83, 137));
        console = new TextView(this);
        console.setTextColor(Color.rgb(225, 235, 249));
        console.setTextSize(15);
        console.setTypeface(Typeface.MONOSPACE);
        console.setTextIsSelectable(true);
        console.setGravity(Gravity.TOP | Gravity.START);
        console.setPadding(dp(10), dp(10), dp(10), dp(10));
        console.setBackground(consoleBackground);
        scroll.addView(console, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollParams.bottomMargin = dp(8);
        root.addView(scroll, scrollParams);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setHint("Program input…");
        input.setTextSize(15);
        input.setTypeface(Typeface.MONOSPACE);
        input.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable inputBackground = new GradientDrawable();
        inputBackground.setColor(Color.rgb(13, 25, 42));
        inputBackground.setCornerRadius(dp(10));
        inputBackground.setStroke(dp(1), Color.rgb(48, 104, 173));
        input.setBackground(inputBackground);
        input.setCursorVisible(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        inputRow.addView(input, new LinearLayout.LayoutParams(0, dp(44), 1f));

        send = new Button(this);
        send.setText("Send ↵");
        styleButton(send, true);
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(-2, dp(44));
        sendParams.leftMargin = dp(6);
        inputRow.addView(send, sendParams);
        root.addView(inputRow);

        copy.setOnClickListener(v -> copyOutput());
        back.setOnClickListener(v -> finish());
        stop.setOnClickListener(v -> {
            Runnable action = stopAction;
            if (action != null) action.run();
            else Toast.makeText(this, "No running program", Toast.LENGTH_SHORT).show();
        });
        send.setOnClickListener(v -> sendInput());
        input.setOnEditorActionListener((v, id, event) -> {
            if (id == EditorInfo.IME_ACTION_SEND || id == EditorInfo.IME_ACTION_DONE
                    || id == EditorInfo.IME_ACTION_UNSPECIFIED) {
                sendInput();
                return true;
            }
            return false;
        });

        uiReady = true;
        String initial = pendingOutput != null ? pendingOutput : getIntent().getStringExtra(EXTRA_OUTPUT);
        String initialStatus = pendingStatus != null ? pendingStatus : getIntent().getStringExtra(EXTRA_STATUS);
        pendingOutput = null;
        pendingStatus = null;
        update(initial, initialStatus);
        updateInputState();
    }

    private void sendInput() {
        String line = input.getText().toString();
        InputAction action = inputAction;
        if (action == null) return;
        append(line + "\n");
        action.send(line);
        input.setText("");
    }

    public static void setInputAction(InputAction action) {
        inputAction = action;
        OutputActivity screen = active;
        if (screen != null) screen.runOnUiThread(() -> {
            screen.updateInputState();
            if (action != null) screen.showKeyboardForInput();
        });
    }

    private void showKeyboardForInput() {
        if (input == null || !input.isEnabled()) return;
        input.requestFocus();
        input.post(() -> {
            InputMethodManager manager = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
            if (manager != null) manager.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void updateInputState() {
        if (input == null || send == null) return;
        boolean enabled = inputAction != null;
        input.setEnabled(enabled);
        send.setEnabled(enabled);
        input.setAlpha(enabled ? 1f : 0.55f);
        send.setAlpha(enabled ? 1f : 0.55f);
    }

    public static void setStopAction(Runnable action) { stopAction = action; }

    public static void append(String message) {
        OutputActivity screen = active;
        if (screen == null || !screen.uiReady) {
            pendingOutput = (pendingOutput == null ? "" : pendingOutput) + (message == null ? "" : message);
            return;
        }
        screen.runOnUiThread(() -> {
            String value = message == null ? "" : message;
            screen.latestOutput += value;
            screen.console.append(value);
            screen.console.post(() -> {
                if (screen.console.getParent() instanceof ScrollView)
                    ((ScrollView)screen.console.getParent()).fullScroll(ScrollView.FOCUS_DOWN);
            });
        });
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
            screen.updateInputState();
        });
    }

    private void copyOutput() {
        ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, "Clipboard unavailable", Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("KIX output", latestOutput));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        if (active == this) active = null;
        super.onDestroy();
    }
}
