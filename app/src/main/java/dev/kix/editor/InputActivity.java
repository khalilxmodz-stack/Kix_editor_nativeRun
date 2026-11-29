package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class InputActivity extends Activity {
    public static final String EXTRA_SOURCE = "dev.kix.editor.input.SOURCE";
    public static final String EXTRA_INPUT = "dev.kix.editor.input.DATA";
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,13,19));
        getWindow().setNavigationBarColor(Color.rgb(10,13,19));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackgroundColor(Color.rgb(10,13,19));
        setContentView(root);

        TextView title = new TextView(this);
        title.setText("KIX  /  PROGRAM INPUT");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView help = new TextView(this);
        help.setText("Your program uses standard input. Enter the values below, in the same order your code reads them. Put each value on a new line.");
        help.setTextColor(Color.rgb(165,180,198));
        help.setTextSize(13);
        help.setPadding(0,dp(12),0,dp(12));
        root.addView(help);

        EditText input = new EditText(this);
        input.setHint("Example:\nKhalil\n15\n42");
        input.setHintTextColor(Color.GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(16);
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(8);
        input.setPadding(dp(12),dp(12),dp(12),dp(12));
        input.setBackgroundColor(Color.rgb(25,33,47));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        root.addView(input,new LinearLayout.LayoutParams(-1,0,1f));

        Button run = new Button(this);
        run.setText("Run program ▶");
        run.setAllCaps(false);
        root.addView(run,new LinearLayout.LayoutParams(-1,dp(48)));
        run.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_SOURCE,getIntent().getStringExtra(EXTRA_SOURCE));
            result.putExtra(EXTRA_INPUT,input.getText().toString());
            setResult(RESULT_OK,result);
            finish();
        });

        Button cancel = new Button(this);
        cancel.setText("Cancel");
        cancel.setAllCaps(false);
        root.addView(cancel,new LinearLayout.LayoutParams(-1,dp(42)));
        cancel.setOnClickListener(v -> finish());
        input.requestFocus();
    }
}
