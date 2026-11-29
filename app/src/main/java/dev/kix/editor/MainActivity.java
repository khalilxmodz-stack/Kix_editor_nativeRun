package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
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

    private static native String nativeRun(
            String libraryPath,
            String stdinPath,
            String outputPath);

    private String clangResourceVersion;
    private EditText editor;
    private Button runButton;
    private TextView fileLabel, status;
    private static final int REQUEST_PROGRAM_INPUT = 7104;
    private PopupWindow completionPopup;
    private ListView completionList;
    private boolean applyingCompletion;
    private SharedPreferences preferences;
    private int editorFontSize = 17;
    private String editorTheme = "Midnight";
    private final String[] completions = {"while","when","where","with","if","else","for","foreach","loop","do","break","continue","return","fn","extern","pub","private","let","var","const","static","mut","global","struct","enum","union","typedef","type","switch","case","default","match","true","false","null","nil","void","bool","char","str","string","i8","i16","i32","i64","u8","u16","u32","u64","f32","f64","int","float","double","short","long","unsigned","sizeof","alignof","typeof","import","include","module","as","and","or","not","in","is","new","delete","this","self","puts","printf","scanf","fgets","strlen","strcmp","malloc","free","main","println","print","read_int","read_line"};
    private final String sample =
        "extern fn puts(str text) -> i32;\n\n" +
        "fn main() -> i32 {\n" +
        "    puts(\"Hello from KIX Editor on Android ARMv7!\");\n" +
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
        preferences = getSharedPreferences("kix_editor_preferences", MODE_PRIVATE);
        editorFontSize = preferences.getInt("font_size", 17);
        editorTheme = preferences.getString("theme", "Midnight");
        LinearLayout root = column(); root.setBackgroundColor(Color.rgb(12,16,25));
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        setContentView(root);

        LinearLayout top = row();
        TextView brand = text("KIX", 24, Color.rgb(105,190,255));
        brand.setTypeface(Typeface.DEFAULT_BOLD); top.addView(brand);
        TextView sub = text("  EDITOR", 17, Color.WHITE);
        sub.setTypeface(Typeface.DEFAULT_BOLD); top.addView(sub);
        root.addView(top);

        fileLabel = text("main.kx  •  Local project", 12, Color.LTGRAY);
        root.addView(fileLabel);
        LinearLayout actions = row();
        runButton = compactButton("▶", actions, this::runKix);
        compactButton("Save", actions, this::saveFile);
        compactButton("Open", actions, this::openFile);
        compactButton("Aa ⚙", actions, this::showEditorSettings);
        root.addView(actions);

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
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, 0, 1f);
        ep.topMargin = dp(8); ep.bottomMargin = dp(8);
        root.addView(editor, ep);

        status = text("Ready • KIX v0.48.2 ARMv7 compiler", 11, Color.rgb(110,190,140));
        status.setPadding(0, dp(7), 0, dp(3)); root.addView(status);

        setupCompletionPopup();
        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) {
                status.setText("Modified • unsaved changes");
                if (!applyingCompletion) updateCompletions();
            }
            public void afterTextChanged(Editable e) { applySyntaxHighlighting(e); }
        });
        applySyntaxHighlighting(editor.getText());
        editor.requestFocus();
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
        colorMatches(e, "\\b(fn|extern|return|if|else|while|for|break|continue|switch|case|default|struct|enum|typedef|const|static|sizeof|import|module|as|true|false|null|and|or|not)\\b",
                Color.rgb(198,120,221), 0);
        colorMatches(e, "\\b(void|bool|char|str|string|i8|i16|i32|i64|u8|u16|u32|u64|f32|f64|int|float|double)\\b",
                Color.rgb(86,182,194), 0);
        colorMatches(e, "\\b[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?\\b",
                Color.rgb(209,154,102), 0);
        colorMatches(e, "\\b[A-Za-z_][A-Za-z0-9_]*(?=\\s*\\()", Color.rgb(97,175,239), 0);
        colorMatches(e, "->|==|!=|<=|>=|\\+=|-=|\\*=|/=|&&|\\|\\||[+*/%=<>!&|^~?:-]",
                Color.rgb(224,192,112), 0);
        colorMatches(e, "#[A-Za-z_]+", Color.rgb(198,120,221), 0);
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
        if (runButton != null) runButton.setEnabled(false);
        final String source = editor.getText().toString();
        final String inputText = stdin.getText().toString();
        new Thread(() -> {
            try {
                File work = new File(getFilesDir(), "project");
                if (!work.exists() && !work.mkdirs()) throw new IOException("Cannot create project directory");
                File sourceFile = new File(work, "main.kx");
                try (FileOutputStream out = new FileOutputStream(sourceFile)) {
                    out.write(source.getBytes("UTF-8"));
                }
                File stdinFile = new File(work, "stdin.txt");
                try (FileOutputStream out = new FileOutputStream(stdinFile)) {
                    out.write(inputText.getBytes("UTF-8"));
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
                File logFile = new File(work, "kix-output.txt");
                String runResult = nativeRun(
                        executable.getAbsolutePath(),
                        stdinFile.getAbsolutePath(),
                        logFile.getAbsolutePath());
                executable.setWritable(true, true);
                if (runResult == null || !runResult.startsWith("OK\n")) {
                    showRunResult("Native execution failed\n\n" +
                            (runResult == null ? "JNI runner returned no result." : runResult),
                            "Program execution failed");
                    return;
                }
                String runLog = readText(logFile);
                String message = (runLog.isEmpty() ? "(no output)" : runLog) +
                        "\n\n" + runResult.substring(3);
                showRunResult(message, "Compiled and executed on Android ARMv7");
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
