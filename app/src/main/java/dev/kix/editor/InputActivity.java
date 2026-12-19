package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class InputActivity extends Activity {
    public static final String EXTRA_SOURCE = "dev.kix.editor.input.SOURCE";
    public static final String EXTRA_INPUT = "dev.kix.editor.input.DATA";
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    private void styleButton(Button button, boolean primary) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? Color.rgb(22, 103, 215) : Color.rgb(18, 43, 76));
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), primary ? Color.rgb(133, 190, 255) : Color.rgb(61, 133, 224));
        button.setBackground(background);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(7, 13, 25));
        getWindow().setNavigationBarColor(Color.rgb(7, 13, 25));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundColor(Color.rgb(7, 13, 25));
        setContentView(root);

        TextView title = new TextView(this);
        title.setText("KIX  /  PROGRAM INPUT");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView help = new TextView(this);
        help.setText("Your program uses standard input. Enter the values below, in the same order your code reads them. Put each value on a new line.");
        help.setTextColor(Color.rgb(165, 184, 208));
        help.setTextSize(13);
        help.setPadding(0, dp(12), 0, dp(12));
        root.addView(help);

        EditText input = new EditText(this);
        input.setHint("Example:\nKIX\n15\n42");
        input.setHintTextColor(Color.GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(16);
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(8);
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable inputBackground = new GradientDrawable();
        inputBackground.setColor(Color.rgb(13, 25, 42));
        inputBackground.setCornerRadius(dp(12));
        inputBackground.setStroke(dp(1), Color.rgb(48, 104, 173));
        input.setBackground(inputBackground);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        root.addView(input, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button run = new Button(this);
        run.setText("Run program  ▶");
        styleButton(run, true);
        LinearLayout.LayoutParams runParams = new LinearLayout.LayoutParams(-1, dp(48));
        runParams.topMargin = dp(12);
        root.addView(run, runParams);
        run.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_SOURCE, getIntent().getStringExtra(EXTRA_SOURCE));
            result.putExtra(EXTRA_INPUT, input.getText().toString());
            setResult(RESULT_OK, result);
            finish();
        });

        Button cancel = new Button(this);
        cancel.setText("Cancel");
        styleButton(cancel, false);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(-1, dp(44));
        cancelParams.topMargin = dp(8);
        root.addView(cancel, cancelParams);
        cancel.setOnClickListener(v -> finish());
        input.requestFocus();
    }
}
