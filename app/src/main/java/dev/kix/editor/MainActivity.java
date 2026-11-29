package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import java.io.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    private EditText editor, stdin;
    private TextView output, fileLabel, status;
    private final String sample =
        "extern fn puts(str text) -> i32;\n\n" +
        "fn main() -> i32 {\n" +
        "    puts(\"Hello from KIX Editor!\");\n" +
        "    return 0;\n" +
        "}\n";

    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size);
        t.setTextColor(color); return t;
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l;
    }
    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL); return l;
    }
    private Button button(String label, LinearLayout parent, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false);
        parent.addView(b, new LinearLayout.LayoutParams(-2, dp(46)));
        b.setOnClickListener(v -> action.run()); return b;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(12,16,25));
        getWindow().setNavigationBarColor(Color.rgb(12,16,25));
        getWindow().getDecorView().setSystemUiVisibility(0);

        LinearLayout root = column(); root.setBackgroundColor(Color.rgb(12,16,25));
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        setContentView(root);

        LinearLayout top = row();
        TextView brand = text("KIX", 24, Color.rgb(105,190,255));
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(brand);
        TextView sub = text("  EDITOR", 17, Color.WHITE); sub.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(sub);
        root.addView(top);

        fileLabel = text("main.kx  •  Local project", 12, Color.LTGRAY);
        root.addView(fileLabel);
        LinearLayout actions = row();
        button("Run ▶", actions, this::runPreview);
        button("Save", actions, this::saveFile);
        button("Open", actions, this::openFile);
        button("Keyboard", actions, this::showKeyboard);
        root.addView(actions);

        editor = new EditText(this);
        editor.setText(sample);
        editor.setTextColor(Color.rgb(225,232,242));
        editor.setHintTextColor(Color.GRAY);
        editor.setHint("Write KIX code here...");
        editor.setTextSize(14);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setPadding(dp(12), dp(12), dp(12), dp(12));
        editor.setBackgroundColor(Color.rgb(22,29,42));
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS |
                android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        editor.setSingleLine(false);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, 0, 1f);
        ep.topMargin = dp(8); ep.bottomMargin = dp(8);
        root.addView(editor, ep);

        TextView inputTitle = text("STDIN  •  Input for your program", 12, Color.rgb(150,190,220));
        root.addView(inputTitle);
        stdin = new EditText(this);
        stdin.setSingleLine(true);
        stdin.setTextSize(14);
        stdin.setHint("Type input here…");
        stdin.setTextColor(Color.WHITE);
        stdin.setHintTextColor(Color.GRAY);
        stdin.setTypeface(Typeface.MONOSPACE);
        stdin.setPadding(dp(10), 0, dp(10), 0);
        stdin.setBackgroundColor(Color.rgb(22,29,42));
        root.addView(stdin, new LinearLayout.LayoutParams(-1, dp(44)));

        status = text("Ready • KIX source editor", 11, Color.rgb(110,190,140));
        status.setPadding(0, dp(7), 0, dp(3)); root.addView(status);
        TextView outTitle = text("OUTPUT", 12, Color.rgb(150,190,220));
        root.addView(outTitle);
        output = text("Run your file to see output.", 13, Color.rgb(215,225,235));
        output.setTypeface(Typeface.MONOSPACE);
        output.setPadding(dp(10), dp(8), dp(10), dp(8));
        output.setBackgroundColor(Color.rgb(18,24,35));
        root.addView(output, new LinearLayout.LayoutParams(-1, dp(104)));

        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { status.setText("Modified • unsaved changes"); }
            public void afterTextChanged(Editable e) {}
        });
        editor.requestFocus();
    }

    private void showKeyboard() {
        editor.requestFocus();
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
            .showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT);
    }

    private void saveFile() {
        try {
            File f = new File(getFilesDir(), "main.kx");
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(editor.getText().toString().getBytes("UTF-8"));
            }
            fileLabel.setText("main.kx  •  Saved in app storage");
            status.setText("Saved successfully");
        } catch (Exception e) { status.setText("Save error: " + e.getMessage()); }
    }

    private void openFile() {
        File f = new File(getFilesDir(), "main.kx");
        if (!f.exists()) { status.setText("No saved main.kx yet"); return; }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            StringBuilder b = new StringBuilder(); String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            editor.setText(b.toString()); fileLabel.setText("main.kx  •  Opened from app storage");
            status.setText("File opened");
        } catch (Exception e) { status.setText("Open error: " + e.getMessage()); }
    }

    // Initial offline preview runner. It deliberately reports unsupported syntax instead of
    // pretending to compile native KIX. The full KIX compiler/LLVM runtime is a separate integration.
    private void runPreview() {
        String source = editor.getText().toString();
        StringBuilder result = new StringBuilder();
        Matcher m = Pattern.compile("(?:puts|printf)\\s*\\(\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(source);
        while (m.find()) {
            String value = m.group(1).replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"");
            result.append(value);
            if (!value.endsWith("\n")) result.append('\n');
        }
        if (result.length() == 0) {
            output.setText("Preview runner: no supported puts(\"...\") / printf(\"...\") string literal found.\n\nNative KIX compilation is not connected in this build yet.");
            status.setText("Preview finished • native compiler pending");
        } else {
            output.setText(result.toString() + (stdin.getText().length() > 0 ? "\n[STDIN buffered: " + stdin.getText() + "]" : ""));
            status.setText("Preview finished • this is not native LLVM execution");
        }
    }
}
