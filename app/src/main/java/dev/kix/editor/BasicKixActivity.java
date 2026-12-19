package dev.kix.editor;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Searchable quick reference for the built-in KIX editor vocabulary. */
public class BasicKixActivity extends Activity {
    private static final String[][] WORDS = {
        {"fn","Keyword","Declares a function. Example: fn main() -> i32 { ... }"},
        {"extern","Keyword","Declares a function implemented outside the current KIX source."},
        {"return","Keyword","Returns a value from the current function."},
        {"if","Control flow","Runs a block when a condition is true."},
        {"else","Control flow","Provides the alternative branch of an if statement."},
        {"while","Control flow","Repeats a block while its condition remains true."},
        {"for","Control flow","Runs a loop with initialization, condition and iteration."},
        {"break","Control flow","Immediately exits the nearest loop or switch."},
        {"continue","Control flow","Skips to the next iteration of the nearest loop."},
        {"switch","Control flow","Selects a branch based on an expression's value."},
        {"case","Control flow","Labels a value branch inside switch."},
        {"default","Control flow","Fallback branch inside switch."},
        {"struct","Types","Declares a structure containing named fields."},
        {"enum","Types","Declares a set of named constant variants."},
        {"typedef","Types","Creates a type alias."},
        {"const","Declarations","Declares a constant value."},
        {"static","Declarations","Declares static storage duration data."},
        {"let","Declarations","Declares a local variable using KIX let syntax, e.g. let(i32) count = 0;"},
        {"sizeof","Operator","Returns the size in bytes of a type or expression."},
        {"import","Modules","Imports declarations from another module or source unit."},
        {"module","Modules","Declares or identifies a module."},
        {"as","Types","Used in supported type-alias or conversion syntax."},
        {"true","Literal","Boolean true value."},
        {"false","Literal","Boolean false value."},
        {"null","Literal","Null pointer value."},
        {"and","Operator","Logical AND operator."},
        {"or","Operator","Logical OR operator."},
        {"not","Operator","Logical NOT operator."},
        {"void","Type","No-value type, commonly used for functions without a return value."},
        {"bool","Type","Boolean type."},
        {"char","Type","Character type."},
        {"str","Type","String-view/string type used by KIX interfaces."},
        {"string","Type","String type alias supported by the editor's language vocabulary."},
        {"i8","Type","Signed 8-bit integer."},
        {"i16","Type","Signed 16-bit integer."},
        {"i32","Type","Signed 32-bit integer."},
        {"i64","Type","Signed 64-bit integer."},
        {"u8","Type","Unsigned 8-bit integer."},
        {"u16","Type","Unsigned 16-bit integer."},
        {"u32","Type","Unsigned 32-bit integer."},
        {"u64","Type","Unsigned 64-bit integer."},
        {"f32","Type","32-bit floating-point number."},
        {"f64","Type","64-bit floating-point number."},
        {"int","Type","Integer type alias."},
        {"float","Type","Floating-point type alias."},
        {"double","Type","Double-precision floating-point type alias."},
        {"ptr","Type","Generic pointer type used for pointer values."},
        {"main","Entry point","Conventional program entry function."},
        {"puts","I/O","Writes a string followed by a newline."},
        {"printf","I/O","Formats and writes output."},
        {"scanf","I/O","Reads formatted input."},
        {"print","I/O","Writes a value using the KIX print helper."},
        {"println","I/O","Writes a value followed by a newline."},
        {"input","I/O","Reads input using the KIX input helper."},
        {"getchar","I/O","Reads one character from standard input."},
        {"read_int","I/O","Reads an integer value from standard input."},
        {"read_line","I/O","Reads a line of text from standard input."},
        {"fgets","I/O","Reads a line or bounded string from a stream."},
        {"strlen","Strings","Returns the length of a string."},
        {"strcmp","Strings","Compares two strings."},
        {"strcpy","Strings","Copies a string to a destination buffer."},
        {"strcat","Strings","Appends one string to another."},
        {"strchr","Strings","Finds a character in a string."},
        {"strstr","Strings","Finds a substring inside a string."},
        {"malloc","Memory","Allocates a block of dynamic memory."},
        {"free","Memory","Releases memory previously allocated dynamically."},
        {"memcpy","Memory","Copies a block of memory."},
        {"memset","Memory","Fills a block of memory with a byte value."},
        {"memcmp","Memory","Compares two blocks of memory."},
        {"fopen","Files","Opens a file stream."},
        {"fread","Files","Reads bytes from a file stream."},
        {"fwrite","Files","Writes bytes to a file stream."},
        {"fseeko","Files","Moves a file stream position using a wide offset."},
        {"ftello","Files","Returns the current file stream position."},
        {"fclose","Files","Closes an open file stream."},
        {"atoi","Conversion","Converts a string to an integer."},
        {"atof","Conversion","Converts a string to a floating-point value."},
        {"abs","Math","Returns the absolute value of an integer."},
        {"sqrt","Math","Calculates the square root."},
        {"pow","Math","Raises a value to a power."},
        {"sin","Math","Calculates the sine of an angle."},
        {"cos","Math","Calculates the cosine of an angle."},
        {"tan","Math","Calculates the tangent of an angle."},
        {"floor","Math","Rounds a floating-point value down."},
        {"ceil","Math","Rounds a floating-point value up."},
        {"round","Math","Rounds a floating-point value to the nearest integer."},
        {"exit","Process","Terminates the current program with an exit status."}
    };
    private final List<TextView> rows = new ArrayList<>();
    private LinearLayout list;
    private EditText search;
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); return t;
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,13,19));
        getWindow().setNavigationBarColor(Color.rgb(10,13,19));
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(12)); root.setBackgroundColor(Color.rgb(10,13,19));
        setContentView(root);
        TextView title = label("basicKIX",25,Color.WHITE); title.setTypeface(Typeface.DEFAULT_BOLD); root.addView(title);
        TextView subtitle = label("KIX language quick reference • search words and built-ins",12,Color.rgb(155,169,188));
        LinearLayout.LayoutParams subp = new LinearLayout.LayoutParams(-1,-2); subp.topMargin=dp(4); subp.bottomMargin=dp(12); root.addView(subtitle,subp);

        LinearLayout quickGuide = new LinearLayout(this);
        quickGuide.setOrientation(LinearLayout.VERTICAL);
        quickGuide.setPadding(dp(13), dp(11), dp(13), dp(11));
        GradientDrawable guideBackground = new GradientDrawable();
        guideBackground.setColor(Color.rgb(14, 31, 54));
        guideBackground.setCornerRadius(dp(12));
        guideBackground.setStroke(dp(1), Color.rgb(53, 119, 198));
        quickGuide.setBackground(guideBackground);

        TextView release = label("KIX COMPILER 0.50.3  •  ANDROID ARMv7",11,Color.rgb(117,181,255));
        release.setTypeface(Typeface.DEFAULT_BOLD);
        quickGuide.addView(release);

        TextView steps = label("Quick start: write your code in the editor, tap Run, then enter input when the Output screen asks for it. Use Stop to cancel a running program. Source files use the .kx extension.",12,Color.rgb(207,220,238));
        steps.setPadding(0,dp(6),0,dp(8));
        quickGuide.addView(steps);

        TextView example = label("extern fn puts(str text) -> i32;\n\nfn main() -> i32 {\n    puts(\"Hello, KIX!\");\n    return 0;\n}",12,Color.rgb(161,205,255));
        example.setTypeface(Typeface.MONOSPACE);
        quickGuide.addView(example);
        LinearLayout.LayoutParams guideParams = new LinearLayout.LayoutParams(-1,-2);
        guideParams.bottomMargin = dp(10);
        root.addView(quickGuide,guideParams);

        search = new EditText(this); search.setSingleLine(true); search.setTextSize(15); search.setHint("Search: if, i32, ptr, puts...");
        search.setHintTextColor(Color.GRAY); search.setTextColor(Color.WHITE); search.setPadding(dp(13),0,dp(13),0);
        GradientDrawable inputBg = new GradientDrawable(); inputBg.setColor(Color.rgb(25,33,47)); inputBg.setCornerRadius(dp(12));
        inputBg.setStroke(dp(1),Color.rgb(54,125,207)); search.setBackground(inputBg);
        root.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
        ScrollView scroll = new ScrollView(this); LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-1,0,1f); scp.topMargin=dp(10); root.addView(scroll,scp);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { render(s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
        render("");
    }
    private void render(String query) {
        list.removeAllViews(); String q=query.toLowerCase(Locale.ROOT).trim(); int shown=0;
        String currentCategory="";
        for(String[] word:WORDS) {
            if(!word[0].toLowerCase(Locale.ROOT).contains(q) && !word[1].toLowerCase(Locale.ROOT).contains(q) && !word[2].toLowerCase(Locale.ROOT).contains(q)) continue;
            if(!word[1].equals(currentCategory)) {
                currentCategory=word[1]; TextView heading=label(currentCategory.toUpperCase(Locale.ROOT),10,Color.rgb(255,190,0));
                heading.setTypeface(Typeface.DEFAULT_BOLD); heading.setPadding(dp(3),dp(12),0,dp(5)); list.addView(heading);
            }
            LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(12),dp(9),dp(12),dp(9));
            GradientDrawable bg=new GradientDrawable(); bg.setColor(Color.rgb(20,27,39)); bg.setCornerRadius(dp(10)); bg.setStroke(dp(1),Color.rgb(39,51,69)); card.setBackground(bg);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.bottomMargin=dp(6); list.addView(card,cp);
            TextView name=label(word[0],16,Color.rgb(255,205,65)); name.setTypeface(Typeface.MONOSPACE,Typeface.BOLD); card.addView(name);
            TextView desc=label(word[2],12,Color.rgb(205,214,227)); desc.setPadding(0,dp(4),0,0); card.addView(desc); shown++;
        }
        if(shown==0) { TextView empty=label("No matching KIX word found.",14,Color.LTGRAY); empty.setPadding(dp(8),dp(18),dp(8),dp(8)); list.addView(empty); }
    }
}
