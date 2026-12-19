package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.IBinder;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.RemoteException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Rect;
import android.view.WindowManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.Spannable;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.content.SharedPreferences;
import android.app.AlertDialog;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;
import android.content.res.AssetManager;
import android.widget.*;
import java.io.*;
import java.util.regex.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    static {
        System.loadLibrary("kix_jni");
    }

    private static native String nativeBuild(
            String sourcePath,
            String outputPath,
            String llvmPath,
            String clangPath,
            String toolchainRoot,
            String nativeLibraryDir,
            String resourceVersion);

    private static final int RUNNER_TIMEOUT_MS = 300000;
    private final Handler runnerHandler = new Handler(Looper.getMainLooper());
    private Messenger runnerMessenger;
    private ServiceConnection runnerConnection;
    private boolean runnerBound;
    private boolean runnerFinished = true;
    private Runnable runnerTimeout;

    private String clangResourceVersion;
    private EditText editor;
    private Button runButton;
    private TextView fileLabel, status;
    private PopupWindow completionPopup;
    private ListView completionList;
    private boolean applyingCompletion;
    private boolean applyingAutoIndent;
    private SharedPreferences preferences;
    private int editorFontSize = 17;
    private String editorTheme = "Midnight";
    private final String[] completions = {
        "fn","extern","return","if","else","while","for","break","continue","let",
        "switch","case","default","struct","enum","typedef","const","static",
        "sizeof","import","module","as","true","false","null","and","or","not",
        "void","bool","char","str","string","i8","i16","i32","i64","u8","u16","u32","u64",
        "f32","f64","int","float","double",
        "puts","printf","scanf","strlen","strcmp","malloc","free","fgets","fopen","ptr",
        "fread","fwrite","fseeko","ftello","fclose","memcpy","main",
        "print","println","input","getchar","read_int","read_line","atoi","atof",
        "abs","sqrt","pow","sin","cos","tan","floor","ceil","round",
        "memset","memcmp","strcpy","strcat","strchr","strstr","exit"
    };
    private final String sample =
        "extern fn puts(str text) -> i32;\n\n" +
        "fn main() -> i32 {\n" +
        "    puts(\"Hello from KIX Compiler 0.50.3 on Android ARMv7!\");\n" +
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
    private void styleActionButton(Button button, boolean primary) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(primary ? Color.rgb(22, 103, 215) : Color.rgb(18, 43, 76));
        surface.setCornerRadius(dp(11));
        surface.setStroke(dp(1), primary ? Color.rgb(133, 190, 255) : Color.rgb(61, 133, 224));
        button.setBackground(surface);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        if (android.os.Build.VERSION.SDK_INT >= 21) button.setElevation(dp(2));
    }

    private Button button(String label, LinearLayout parent, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        styleActionButton(b, true);
        parent.addView(b, new LinearLayout.LayoutParams(-2, dp(46)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(12,16,25));
        getWindow().setNavigationBarColor(Color.rgb(12,16,25));
        preferences = getSharedPreferences("kix_editor_preferences", MODE_PRIVATE);
        editorFontSize = preferences.getInt("font_size", 17);
        editorTheme = preferences.getString("theme", "Midnight");
        LinearLayout root = column(); root.setBackgroundColor(Color.rgb(12,16,25));
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        setContentView(root);

        LinearLayout top = row();
        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.kix_app_icon);
        brandIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brandIcon.setContentDescription("KIX language logo");
        LinearLayout.LayoutParams brandIconParams = new LinearLayout.LayoutParams(dp(36), dp(36));
        brandIconParams.rightMargin = dp(9);
        top.addView(brandIcon, brandIconParams);
        TextView brand = text("KIX", 24, Color.rgb(105,190,255));
        brand.setTypeface(Typeface.DEFAULT_BOLD); top.addView(brand);
        TextView sub = text("  EDITOR", 17, Color.WHITE);
        sub.setTypeface(Typeface.DEFAULT_BOLD); top.addView(sub);
        root.addView(top);

        fileLabel = text("main.kx  •  Local project", 12, Color.LTGRAY);
        root.addView(fileLabel);
        LinearLayout actions = row();
        runButton = compactButton("Run ▶", actions, this::runKix);
        compactButton("Save", actions, this::saveFile);
        compactButton("Open", actions, this::openFile);
        compactButton("Aa ⚙", actions, this::showEditorSettings);
        root.addView(actions);
        LinearLayout moreActions = row();
        compactButton("basicKIX", moreActions, () -> startActivity(new Intent(this, BasicKixActivity.class)));
        compactButton("About", moreActions, this::showAbout);
        root.addView(moreActions);

        editor = new EditText(this);
        editor.setText(sample);
        editor.setTextColor(Color.rgb(225,232,242));
        editor.setHintTextColor(Color.GRAY);
        editor.setHint("Write KIX code here...");
        editor.setTextSize(editorFontSize);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setPadding(dp(12), dp(12), dp(12), dp(12));
        applyEditorTheme();
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS |
                android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        editor.setSingleLine(false);
        editor.setHorizontallyScrolling(true);
        editor.setMaxLines(Integer.MAX_VALUE);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, 0, 1f);
        ep.topMargin = dp(8); ep.bottomMargin = dp(8);
        root.addView(editor, ep);

        status = text("Ready • KIX Compiler v0.50.3 • ARMv7", 11, Color.rgb(110,190,140));
        status.setPadding(0, dp(7), 0, dp(3)); root.addView(status);

        setupCompletionPopup();
        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) {
                status.setText("Modified • unsaved changes");
                if (!applyingAutoIndent) applyAutomaticIndent(s, st, before, count);
                if (!applyingCompletion && !applyingAutoIndent) updateCompletions();
            }
            public void afterTextChanged(Editable e) { applySyntaxHighlighting(e); }
        });
        applySyntaxHighlighting(editor.getText());
        editor.requestFocus();
    }

    private void applyAutomaticIndent(CharSequence text, int start, int before, int count) {
        if (before != 0 || count != 1 || start < 0 || start >= text.length() || text.charAt(start) != '\n') return;
        int lineStart = start - 1;
        while (lineStart >= 0 && text.charAt(lineStart) != '\n') lineStart--;
        lineStart++;
        int indentEnd = lineStart;
        while (indentEnd < start && (text.charAt(indentEnd) == ' ' || text.charAt(indentEnd) == '\t')) indentEnd++;
        if (indentEnd == lineStart) return;
        String indent = text.subSequence(lineStart, indentEnd).toString();
        Editable editable = editor.getText();
        int cursor = editor.getSelectionStart();
        applyingAutoIndent = true;
        editable.insert(start + 1, indent);
        if (cursor >= start + 1) editor.setSelection(cursor + indent.length());
        applyingAutoIndent = false;
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle("About KIX Editor")
                .setMessage("KIX Editor — Native Android development environment for the KIX language.\nCompiler: KIX v0.50.3 (ARMv7 + JNI + LLVM).\n\nMade by khalilxmodz™ / ai assistant")
                .setPositiveButton("Open GitHub repository", (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/khalilxmodz-stack/Kix_editor_nativeRun")));
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Unable to open GitHub.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }
    private void colorMatches(Editable e, String regex, int color, int flags) {
        Matcher m = Pattern.compile(regex, flags).matcher(e);
        while (m.find()) e.setSpan(new ForegroundColorSpan(color), m.start(), m.end(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void applySyntaxHighlighting(Editable e) {
        ForegroundColorSpan[] spans = e.getSpans(0, e.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan span : spans) e.removeSpan(span);
        colorMatches(e, "\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'",
                Color.rgb(206,145,120), 0);
        colorMatches(e, "//[^\\n]*|/\\*[\\s\\S]*?\\*/", Color.rgb(106,153,85), 0);
        colorMatches(e, "\\b(fn|extern|return|if|else|while|for|break|continue|let|switch|case|default|struct|enum|typedef|const|static|sizeof|import|module|as|true|false|null|and|or|not)\\b",
                Color.rgb(198,120,221), 0);
        colorMatches(e, "\\b(void|bool|char|str|string|ptr|i8|i16|i32|i64|u8|u16|u32|u64|f32|f64|int|float|double)\\b",
                Color.rgb(86,182,194), 0);
        colorMatches(e, "\\b[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?\\b",
                Color.rgb(209,154,102), 0);
        colorMatches(e, "\\b[A-Za-z_][A-Za-z0-9_]*(?=\\s*\\()", Color.rgb(97,175,239), 0);
        colorMatches(e, "->|==|!=|<=|>=|\\+=|-=|\\*=|/=|&&|\\|\\||[+*/%=<>!&|^~?:-]",
                Color.rgb(224,192,112), 0);
        colorMatches(e, "#[A-Za-z_]+", Color.rgb(198,120,221), 0);
    }

    private Button compactButton(String label, LinearLayout parent, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(9), 0, dp(9), 0);
        styleActionButton(b, label.startsWith("Run"));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(38));
        params.setMargins(dp(3), dp(2), dp(3), dp(2));
        parent.addView(b, params);
        b.setOnClickListener(v -> action.run());
        return b;
    }
    private void applyEditorTheme() {
        if(editor==null)return; int bg,fg,hint;
        if("Light".equals(editorTheme)){bg=Color.rgb(248,249,252);fg=Color.rgb(35,40,50);hint=Color.GRAY;}
        else if("Monokai".equals(editorTheme)){bg=Color.rgb(39,40,34);fg=Color.rgb(248,248,242);hint=Color.GRAY;}
        else {bg=Color.rgb(22,29,42);fg=Color.rgb(225,232,242);hint=Color.GRAY;}
        GradientDrawable editorSurface = new GradientDrawable();
        editorSurface.setColor(bg);
        editorSurface.setCornerRadius(dp(12));
        editorSurface.setStroke(dp(1), "Light".equals(editorTheme)
                ? Color.rgb(215,220,230) : Color.rgb(48,61,82));
        editor.setBackground(editorSurface);
        editor.setTextColor(fg);
        editor.setHintTextColor(hint);
        if(status!=null)status.setTextColor("Light".equals(editorTheme)?Color.DKGRAY:Color.rgb(110,190,140));
        if(fileLabel!=null)fileLabel.setTextColor("Light".equals(editorTheme)?Color.DKGRAY:Color.LTGRAY);
    }
    private void showEditorSettings() {
        new AlertDialog.Builder(this).setTitle("Editor settings")
            .setItems(new String[]{"Font size ("+editorFontSize+" sp)","Theme ("+editorTheme+")"},(d,w)->{if(w==0)chooseFontSize();else chooseTheme();}).show();
    }
    private void chooseFontSize() {
        String[] labels={"12 sp","14 sp","16 sp","17 sp","18 sp","20 sp","22 sp","24 sp"};
        int[] sizes={12,14,16,17,18,20,22,24};
        new AlertDialog.Builder(this).setTitle("Font size").setItems(labels,(d,w)->{
            editorFontSize=sizes[w];editor.setTextSize(editorFontSize);preferences.edit().putInt("font_size",editorFontSize).apply();
        }).show();
    }
    private void chooseTheme() {
        String[] themes={"Midnight","Monokai","Light"};
        new AlertDialog.Builder(this).setTitle("Editor theme")
            .setSingleChoiceItems(themes,java.util.Arrays.asList(themes).indexOf(editorTheme),(d,w)->{
                editorTheme=themes[w];preferences.edit().putString("theme",editorTheme).apply();
                applyEditorTheme();applySyntaxHighlighting(editor.getText());d.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void setupCompletionPopup() {
        completionList = new ListView(this);
        completionList.setDivider(new android.graphics.drawable.ColorDrawable(Color.rgb(48,60,78)));
        completionList.setDividerHeight(dp(1));
        completionList.setPadding(dp(5), dp(5), dp(5), dp(5));
        completionList.setBackgroundColor(Color.rgb(25, 33, 47));
        completionPopup = new PopupWindow(completionList, dp(220), dp(220), false);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(Color.rgb(25, 33, 47));
        surface.setCornerRadius(dp(12));
        surface.setStroke(dp(1), Color.rgb(65, 88, 116));
        completionPopup.setBackgroundDrawable(surface);
        completionPopup.setFocusable(false);
        completionPopup.setTouchable(true);
        completionPopup.setOutsideTouchable(false);
        completionPopup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        completionPopup.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        completionPopup.setElevation(dp(10));
        completionList.setOnItemClickListener((a,v,pos,id) ->
                insertCompletion((String) completionList.getItemAtPosition(pos)));
    }

    private void updateCompletions() {
        if (completionPopup == null || !editor.hasFocus()) return;
        int cursor = editor.getSelectionStart();
        if (cursor < 0 || cursor > editor.length()) return;
        String all = editor.getText().toString();
        int start = cursor;
        while (start > 0 && (Character.isLetterOrDigit(all.charAt(start - 1))
                || all.charAt(start - 1) == '_')) start--;
        if (start == cursor) {
            if (completionPopup.isShowing()) completionPopup.dismiss();
            return;
        }
        String prefix = all.substring(start, cursor).toLowerCase(java.util.Locale.ROOT);
        if (prefix.length() < 2) {
            if (completionPopup.isShowing()) completionPopup.dismiss();
            return;
        }
        java.util.LinkedHashMap<String, String> candidates = new java.util.LinkedHashMap<>();
        for (String word : completions) candidates.put(word, "Keyword / built-in");
        collectEditorSymbols(all, candidates);
        java.util.ArrayList<String> found = new java.util.ArrayList<>();
        for (String word : candidates.keySet()) {
            if (word.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)
                    && !word.equalsIgnoreCase(prefix)) found.add(word);
        }
        found.sort((a, b) -> {
            int length = Integer.compare(a.length(), b.length());
            return length != 0 ? length : a.compareToIgnoreCase(b);
        });
        if (found.isEmpty()) {
            if (completionPopup.isShowing()) completionPopup.dismiss();
            return;
        }
        editor.requestFocus();
        completionList.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, found) {
            @Override public android.view.View getView(int position, android.view.View convertView,
                                                       android.view.ViewGroup parent) {
                LinearLayout item = (LinearLayout) (convertView instanceof LinearLayout
                        ? convertView : new LinearLayout(MainActivity.this));
                item.setOrientation(LinearLayout.HORIZONTAL);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(12), dp(7), dp(12), dp(7));
                item.setMinimumHeight(dp(46));
                item.setBackgroundColor(Color.TRANSPARENT);
                item.removeAllViews();
                TextView name = new TextView(MainActivity.this);
                name.setText(getItem(position));
                name.setTextColor(Color.rgb(235, 239, 247));
                name.setTextSize(14);
                name.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                item.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView kind = new TextView(MainActivity.this);
                String symbolKind = candidates.get(getItem(position));
                kind.setText(symbolKind != null && symbolKind.equals("Your symbol") ? "LOCAL" :
                        symbolKind != null && symbolKind.equals("Parameter") ? "PARAM" : "KIX");
                kind.setTextColor(Color.rgb(255, 190, 0));
                kind.setTextSize(9);
                kind.setTypeface(Typeface.DEFAULT_BOLD);
                item.addView(kind);
                return item;
            }
        });
        completionPopup.setHeight(dp(Math.min(found.size(), 7) * 44 + 10));
        if (!completionPopup.isShowing()) {
            try {
                android.text.Layout layout = editor.getLayout();
                int line = layout == null ? 0 : layout.getLineForOffset(cursor);
                float horizontal = layout == null ? 0 : layout.getPrimaryHorizontal(cursor);
                int x = editor.getPaddingLeft() + (int) horizontal - editor.getScrollX();
                int y = editor.getPaddingTop()
                        + (layout == null ? 0 : layout.getLineBottom(line))
                        - editor.getHeight() - editor.getScrollY() + dp(4);
                completionPopup.showAsDropDown(editor, Math.max(0, x), y);
            } catch (Exception ignored) {
                try { completionPopup.showAsDropDown(editor, dp(8), -dp(180)); }
                catch (Exception ignoredAgain) {}
            }
        }
    }
    private void collectEditorSymbols(String source, java.util.Map<String, String> candidates) {
        String identifier = "[A-Za-z_][A-Za-z0-9_]*";
        Pattern[] declarations = new Pattern[] {
            Pattern.compile("\\bfn\\s+(" + identifier + ")\\s*\\("),
            Pattern.compile("\\bstruct\\s+(" + identifier + ")"),
            Pattern.compile("\\benum\\s+(" + identifier + ")"),
            Pattern.compile("\\b(?:let|var|const|static)\\s*(?:\\([^)]*\\)\\s*)?(" + identifier + ")\\b"),
            Pattern.compile("\\b(?:void|bool|char|str|string|i8|i16|i32|i64|u8|u16|u32|u64|f32|f64|int|float|double)\\s+(" + identifier + ")\\s*(?=[=;,):])")
        };
        for (Pattern declaration : declarations) {
            Matcher matcher = declaration.matcher(source);
            while (matcher.find()) {
                String name = matcher.group(1);
                if (name != null && !name.isEmpty()) candidates.put(name, "Your symbol");
            }
        }
        Matcher parameters = Pattern.compile("\\b(?:void|bool|char|str|string|i8|i16|i32|i64|u8|u16|u32|u64|f32|f64|int|float|double)\\s+(" + identifier + ")\\s*(?=[,)])").matcher(source);
        while (parameters.find()) candidates.put(parameters.group(1), "Parameter");
    }

    private void insertCompletion(String word) {
        int cursor=editor.getSelectionStart();String all=editor.getText().toString();int start=cursor;
        while(start>0&&(Character.isLetterOrDigit(all.charAt(start-1))||all.charAt(start-1)=='_'))start--;
        applyingCompletion=true;editor.getText().replace(start,cursor,word);editor.setSelection(start+word.length());applyingCompletion=false;
        if(completionPopup.isShowing())completionPopup.dismiss();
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
            editor.setText(b.toString());
            fileLabel.setText("main.kx  •  Opened from app storage");
            status.setText("File opened");
        } catch (Exception e) { status.setText("Open error: " + e.getMessage()); }
    }

    private File prepareToolchain() throws IOException {
        File installRoot = new File(getFilesDir(), "kix-toolchain");
        File usr = new File(installRoot, "usr");
        File resourceRoot = new File(usr, "lib/clang");
        File sysrootInclude = new File(usr, "ndk-sysroot/usr/include");
        File marker = new File(installRoot, ".installed");
        File unwindArchive = new File(usr, "lib/libunwind.a");
        File atomicArchive = new File(usr, "lib/libatomic.a");

        // Re-extract after an app update if an older installed toolchain does
        // not yet contain the ARMv7 static runtime archives required by LLD.
        if (marker.isFile() && resourceRoot.isDirectory() && sysrootInclude.isDirectory()
                && unwindArchive.isFile() && unwindArchive.length() > 0
                && atomicArchive.isFile() && atomicArchive.length() > 0) {
            installNativeLibraryAliases(usr);
            return usr;
        }

        deleteRecursive(installRoot);
        if (!installRoot.mkdirs() && !installRoot.isDirectory()) {
            throw new IOException("Cannot create private LLVM toolchain directory");
        }

        File rootCanonical = installRoot.getCanonicalFile();
        try (InputStream asset = getAssets().open("kix-toolchain-armv7.zip");
             ZipInputStream zip = new ZipInputStream(new BufferedInputStream(asset))) {
            ZipEntry entry;
            byte[] buffer = new byte[16384];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!name.startsWith("usr/") || name.contains("../")) {
                    zip.closeEntry();
                    continue;
                }
                File destination = new File(installRoot, name);
                String canonical = destination.getCanonicalPath();
                if (!canonical.startsWith(rootCanonical.getPath() + File.separator)) {
                    throw new IOException("Unsafe LLVM toolchain archive entry");
                }
                if (entry.isDirectory()) {
                    if (!destination.mkdirs() && !destination.isDirectory()) {
                        throw new IOException("Cannot create " + destination.getName());
                    }
                } else {
                    File parent = destination.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("Cannot create toolchain directory");
                    }
                    try (FileOutputStream out = new FileOutputStream(destination)) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) out.write(buffer, 0, count);
                    }
                    destination.setReadable(true, false);
                }
                zip.closeEntry();
            }
        }

        if (!resourceRoot.isDirectory() || !sysrootInclude.isDirectory()) {
            deleteRecursive(installRoot);
            throw new IOException("ARMv7 Clang resources or NDK sysroot are missing from the packaged toolchain");
        }

        installNativeLibraryAliases(usr);

        try (FileOutputStream markerOut = new FileOutputStream(marker)) {
            markerOut.write("KIX LLVM ARMv7 toolchain installed".getBytes("UTF-8"));
        }
        return usr;
    }

    private void installNativeLibraryAliases(File toolchainRoot) throws IOException {
        File mapFile = new File(toolchainRoot, "lib/kix-native-libraries.map");
        if (!mapFile.isFile()) throw new IOException("LLVM shared-library map is missing");
        File nativeDir = new File(getApplicationInfo().nativeLibraryDir);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(mapFile), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                String[] parts = line.split("=", 2);
                if (parts.length != 2) throw new IOException("Invalid LLVM shared-library map entry");
                File target = new File(nativeDir, parts[1]);
                File link = new File(toolchainRoot, "lib/" + parts[0]);
                if (!target.isFile()) {
                    throw new IOException("APK-native LLVM dependency is missing: " + parts[1]);
                }
                try {
                    Os.remove(link.getAbsolutePath());
                } catch (ErrnoException ignored) {
                    // The alias does not exist yet, or was already removed.
                }
                try {
                    Os.symlink(target.getAbsolutePath(), link.getAbsolutePath());
                } catch (ErrnoException error) {
                    throw new IOException("Cannot link LLVM dependency " + parts[0] + ": " + error.getMessage());
                }
            }
        }
    }

    private void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursive(child);
        file.delete();
    }

    private File createClangWrapper(File toolchainRoot) throws IOException {
        File resourceRoot = new File(toolchainRoot, "lib/clang");
        File[] versions = resourceRoot.listFiles(File::isDirectory);
        if (versions == null || versions.length == 0) {
            throw new IOException("Clang resource headers are missing");
        }
        File resourceDir = null;
        for (File version : versions) {
            if (new File(version, "include/stddef.h").isFile()) resourceDir = version;
        }
        if (resourceDir == null) throw new IOException("Clang builtin headers are missing");

        File nativeDir = new File(getApplicationInfo().nativeLibraryDir);
        File launcher = new File(nativeDir, "libkix_clang.so");
        File clangBinary = new File(nativeDir, "libkix_clang_bin.so");
        File lldBinary = new File(nativeDir, "libkix_lld_bin.so");
        File lldElf = new File(nativeDir, "libkix_lld_elf.so");
        if (!launcher.isFile() || !clangBinary.isFile() || !lldBinary.isFile() || !lldElf.isFile()) {
            throw new IOException("APK-native ARMv7 Clang/LLD launchers were not installed");
        }
        if (!launcher.canExecute() || !clangBinary.canExecute() || !lldBinary.canExecute() || !lldElf.canExecute()) {
            throw new IOException("Android did not mark the packaged ARMv7 toolchain as executable");
        }

        clangResourceVersion = resourceDir.getName();
        return launcher;
    }

    private void runKix() {
        if (runButton != null && !runButton.isEnabled()) return;
        executeKix(editor.getText().toString(), "");
    }

    private void executeKix(String sourceCode,String inputValue) {
        if(runButton!=null)runButton.setEnabled(false);
        final String source=sourceCode==null?"":sourceCode;
        final String inputText=inputValue==null?"":inputValue;
        new Thread(() -> {
            try {
                File work = new File(getFilesDir(), "project");
                if (!work.exists() && !work.mkdirs()) throw new IOException("Cannot create project directory");
                File sourceFile = new File(work, "main.kx");
                try (FileOutputStream out = new FileOutputStream(sourceFile)) {
                    out.write(source.getBytes("UTF-8"));
                }
                runOnUiThread(() -> {
                    status.setText("Preparing Android ARMv7 LLVM toolchain…");
                    OutputActivity.update("Installing the bundled compiler on first run…", "Preparing toolchain");
                });
                File toolchain = prepareToolchain();
                File clangWrapper = createClangWrapper(toolchain);
                File executable = new File(work, "main.so");
                File llvmFile = new File(work, "main.ll");
                if (executable.exists() && !executable.delete()) throw new IOException("Cannot remove previous build output");
                if (llvmFile.exists() && !llvmFile.delete()) throw new IOException("Cannot remove previous LLVM IR");
                if (source.trim().isEmpty()) {
                    showRunResult("The source file is empty. Write KIX code before pressing Run.", "Compilation stopped");
                    return;
                }

                runOnUiThread(() -> {
                    status.setText("KIX frontend + LLVM ARMv7 backend compiling…");
                    OutputActivity.update("Generating and verifying LLVM IR, then linking an Android ARMv7 shared program library…", "Compiling");
                });
                String buildResult = nativeBuild(
                        sourceFile.getAbsolutePath(),
                        executable.getAbsolutePath(),
                        llvmFile.getAbsolutePath(),
                        clangWrapper.getAbsolutePath(),
                        toolchain.getAbsolutePath(),
                        getApplicationInfo().nativeLibraryDir,
                        clangResourceVersion);

                if (buildResult == null || !buildResult.startsWith("OK\n")) {
                    StringBuilder diagnostic = new StringBuilder("Compilation failed\n\n");
                    diagnostic.append(buildResult == null ? "Native compiler returned no result." : buildResult);
                    diagnostic.append("\n\n--- Build context ---\nSource: ").append(sourceFile.getAbsolutePath());
                    diagnostic.append("\nClang: ").append(clangWrapper.getAbsolutePath());
                    diagnostic.append("\nTarget: armv7a-linux-androideabi23");
                    if (llvmFile.isFile()) {
                        String ir = readText(llvmFile);
                        diagnostic.append("\n\n--- LLVM IR (first 12000 chars) ---\n");
                        diagnostic.append(ir.substring(0, Math.min(ir.length(), 12000)));
                    } else {
                        diagnostic.append("\nLLVM IR was not generated.");
                    }
                    showRunResult(diagnostic.toString(), "Compilation failed");
                    return;
                }
                if (!executable.isFile()) {
                    showRunResult("LLVM backend reported success but did not create the executable.\n\n" + buildResult,
                            "Executable not found");
                    return;
                }

                executable.setExecutable(true, true);
                executable.setReadable(true, false);
                executable.setWritable(false, false);
                executable.setWritable(true, true);
                File stdinPipe = new File(work, "kix-stdin.pipe");
                File stdoutPipe = new File(work, "kix-stdout.pipe");
                stdinPipe.delete();
                stdoutPipe.delete();
                Os.mkfifo(stdinPipe.getAbsolutePath(), 0600);
                Os.mkfifo(stdoutPipe.getAbsolutePath(), 0600);
                runInIsolatedProcess(executable, stdinPipe, stdoutPipe);
            } catch (Exception ex) {
                showRunResult("Run error: " + ex.getMessage(), "Run failed");
            }
        }).start();
        status.setText("Starting native KIX compiler…");
        Intent intent = new Intent(this, OutputActivity.class);
        intent.putExtra(OutputActivity.EXTRA_OUTPUT, "KIX compiler and LLVM backend are preparing…");
        intent.putExtra(OutputActivity.EXTRA_STATUS, "Starting");
        startActivity(intent);
    }

    private void runInIsolatedProcess(File executable, File stdinPipe, File stdoutPipe) {
        runOnUiThread(() -> {
            if (runnerBound) {
                showRunResult("Another KIX program is already running.", "Runner busy");
                return;
            }
            runnerFinished = false;
            OutputActivity.setStopAction(() -> cancelIsolatedRunner("Execution cancelled by user."));
            OutputActivity.setInputAction(this::sendProgramInput);
            Intent intent = new Intent(MainActivity.this, RunnerService.class);
            ServiceConnection connection = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                    if (runnerFinished) return;
                    runnerMessenger = new Messenger(binder);
                    runnerHandler.removeCallbacks(runnerTimeout);
                    Message request = Message.obtain(null, RunnerService.MSG_RUN);
                    Bundle data = new Bundle();
                    data.putString(RunnerService.EXTRA_LIBRARY, executable.getAbsolutePath());
                    data.putString(RunnerService.EXTRA_STDIN, stdinPipe.getAbsolutePath());
                    data.putString(RunnerService.EXTRA_OUTPUT, stdoutPipe.getAbsolutePath());
                    request.setData(data);
                    request.replyTo = new Messenger(new Handler(Looper.getMainLooper()) {
                        @Override public void handleMessage(Message response) {
                            if (response.what == RunnerService.MSG_OUTPUT) {
                                OutputActivity.append(response.getData().getString(RunnerService.EXTRA_CHUNK, ""));
                                return;
                            }
                            if (response.what != RunnerService.MSG_RESULT || runnerFinished) return;
                            Bundle result = response.getData();
                            String runStatus = result.getString(RunnerService.EXTRA_RESULT, "ERROR\nRunner returned no status.");
                            if (runStatus.startsWith("OK\n")) {
                                completeIsolatedRunner("\n" + runStatus.substring(3),
                                        "Compiled and executed in isolated ARMv7 process");
                            } else {
                                completeIsolatedRunner("Native execution failed\n\n" + runStatus,
                                        "Program execution failed");
                            }
                        }
                    });
                    try {
                        runnerMessenger.send(request);
                        runnerTimeout = () -> cancelIsolatedRunner(
                                "Execution timed out after " + (RUNNER_TIMEOUT_MS / 1000) + " seconds.");
                        runnerHandler.postDelayed(runnerTimeout, RUNNER_TIMEOUT_MS);
                    } catch (RemoteException error) {
                        completeIsolatedRunner("Cannot start isolated runner: " + error.getMessage(),
                                "Runner connection failed");
                    }
                }

                @Override public void onServiceDisconnected(ComponentName name) {
                    runnerMessenger = null;
                    if (!runnerFinished) {
                        completeIsolatedRunner(
                                "The KIX runner process terminated unexpectedly. The editor remains safe. "
                                        + "This can happen after llvm.trap, segfault, or exit().",
                                "Runner process crashed");
                    }
                }
            };
            runnerConnection = connection;
            runnerBound = bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!runnerBound) {
                completeIsolatedRunner("Android could not start the isolated KIX runner service.",
                        "Runner unavailable");
                return;
            }
            runnerTimeout = () -> cancelIsolatedRunner("The isolated runner did not start in time.");
            runnerHandler.postDelayed(runnerTimeout, 15000);
            OutputActivity.update("Program started. Type input below whenever the program asks for it.\n",
                    "Running • waiting for program input (5 minute safety timeout)");
        });
    }

    private void sendProgramInput(String line) {
        Messenger messenger = runnerMessenger;
        if (runnerFinished || messenger == null) {
            OutputActivity.append("\n[No program is currently waiting for input]\n");
            return;
        }
        Message message = Message.obtain(null, RunnerService.MSG_INPUT);
        Bundle data = new Bundle();
        data.putString(RunnerService.EXTRA_INPUT_LINE, line + "\n");
        message.setData(data);
        try {
            messenger.send(message);
        } catch (RemoteException error) {
            OutputActivity.append("\n[Could not send input: " + error.getMessage() + "]\n");
        }
    }

    private void cancelIsolatedRunner(String reason) {
        if (runnerFinished) return;
        if (runnerMessenger != null) {
            try {
                runnerMessenger.send(Message.obtain(null, RunnerService.MSG_CANCEL));
            } catch (RemoteException ignored) {}
        }
        completeIsolatedRunner(reason, reason.startsWith("Execution timed out")
                ? "Execution timed out" : "Execution cancelled");
    }

    private void completeIsolatedRunner(String message, String state) {
        if (runnerFinished) return;
        runnerFinished = true;
        if (runnerTimeout != null) runnerHandler.removeCallbacks(runnerTimeout);
        OutputActivity.setStopAction(null);
        OutputActivity.setInputAction(null);
        if (runnerBound && runnerConnection != null) {
            try { unbindService(runnerConnection); } catch (IllegalArgumentException ignored) {}
        }
        runnerBound = false;
        runnerMessenger = null;
        runnerConnection = null;
        runOnUiThread(() -> {
            status.setText(state);
            if (runButton != null) runButton.setEnabled(true);
            OutputActivity.append(message);
            OutputActivity.setInputAction(null);
        });
    }

    private String readText(File file) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] data = new byte[4096]; int n;
            while ((n = in.read(data)) != -1) buffer.write(data, 0, n);
        }
        return buffer.toString("UTF-8");
    }

    private void showRunResult(String message, String state) {
        runOnUiThread(() -> {
            status.setText(state);
            if (runButton != null) runButton.setEnabled(true);
            OutputActivity.update(message, state);
        });
    }
}
