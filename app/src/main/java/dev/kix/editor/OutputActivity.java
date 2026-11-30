package dev.kix.editor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class OutputActivity extends Activity {
    public static final String EXTRA_OUTPUT="dev.kix.editor.extra.OUTPUT";
    public static final String EXTRA_STATUS="dev.kix.editor.extra.STATUS";
    private static volatile OutputActivity active;
    private static volatile String pendingOutput,pendingStatus;
    private volatile boolean uiReady;
    private TextView console,state;
    private EditText input;
    private Button send;
    private static volatile Runnable stopAction;
    public interface InputAction { void send(String line); }
    private static volatile InputAction inputAction;
    private String latestOutput="";
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved); active=this;
        getWindow().setStatusBarColor(Color.BLACK); getWindow().setNavigationBarColor(Color.BLACK);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK); root.setPadding(dp(12),dp(8),dp(12),dp(10)); setContentView(root);
        LinearLayout header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this); title.setText("KIX / OUTPUT"); title.setTextColor(Color.WHITE);
        title.setTextSize(18); title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1f));
        Button copy=new Button(this); copy.setText("Copy all"); copy.setAllCaps(false);
        header.addView(copy,new LinearLayout.LayoutParams(-2,dp(44)));
        Button stop=new Button(this); stop.setText("Stop"); stop.setAllCaps(false);
        header.addView(stop,new LinearLayout.LayoutParams(-2,dp(44))); root.addView(header);
        state=new TextView(this); state.setTextColor(Color.rgb(115,190,145)); state.setTextSize(12);
        state.setPadding(0,0,0,dp(8)); root.addView(state);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        console=new TextView(this); console.setTextColor(Color.rgb(220,230,220)); console.setTextSize(14);
        console.setTypeface(Typeface.MONOSPACE); console.setTextIsSelectable(true);
        console.setGravity(Gravity.TOP|Gravity.START); console.setPadding(dp(12),dp(12),dp(12),dp(18));
        console.setBackgroundColor(Color.rgb(5,8,7)); scroll.addView(console,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout inputRow=new LinearLayout(this); inputRow.setGravity(Gravity.CENTER_VERTICAL);
        input=new EditText(this); input.setSingleLine(true); input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY); input.setHint("Type program input…"); input.setTextSize(14);
        input.setTypeface(Typeface.MONOSPACE); input.setPadding(dp(10),0,dp(10),0);
        input.setBackgroundColor(Color.rgb(25,33,47)); input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputRow.addView(input,new LinearLayout.LayoutParams(0,dp(48),1f));
        send=new Button(this); send.setText("Send"); send.setAllCaps(false);
        inputRow.addView(send,new LinearLayout.LayoutParams(-2,dp(48))); root.addView(inputRow);
        Button back=new Button(this); back.setText("Back to editor"); back.setAllCaps(false);
        root.addView(back,new LinearLayout.LayoutParams(-1,dp(44))); back.setOnClickListener(v->finish());
        copy.setOnClickListener(v->copyOutput());
        stop.setOnClickListener(v->{Runnable action=stopAction;if(action!=null)action.run();else Toast.makeText(this,"No running program",Toast.LENGTH_SHORT).show();});
        send.setOnClickListener(v->sendInput());
        input.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_SEND){sendInput();return true;}return false;});
        uiReady=true;
        String initial=pendingOutput!=null?pendingOutput:getIntent().getStringExtra(EXTRA_OUTPUT);
        String initialStatus=pendingStatus!=null?pendingStatus:getIntent().getStringExtra(EXTRA_STATUS);
        pendingOutput=null;pendingStatus=null;update(initial,initialStatus);updateInputState();
    }

    private void sendInput(){
        String line=input.getText().toString(); InputAction action=inputAction;
        if(action==null){Toast.makeText(this,"Program is not accepting input",Toast.LENGTH_SHORT).show();return;}
        append("> "+line+"\\n"); action.send(line); input.setText(""); input.requestFocus();
    }
    public static void setInputAction(InputAction action){inputAction=action;OutputActivity s=active;if(s!=null)s.runOnUiThread(s::updateInputState);}
    private void updateInputState(){if(input==null||send==null)return;boolean enabled=inputAction!=null;input.setEnabled(enabled);send.setEnabled(enabled);input.setHint(enabled?"Type input for the running program…":"Program input unavailable");}
    public static void setStopAction(Runnable action){stopAction=action;}

    public static void append(String message){
        OutputActivity s=active;
        if(s==null||!s.uiReady){pendingOutput=(pendingOutput==null?"":pendingOutput)+(message==null?"":message);return;}
        s.runOnUiThread(()->{String value=message==null?"":message;s.latestOutput+=value;s.console.append(value);s.console.post(()->{if(s.console.getParent() instanceof ScrollView)((ScrollView)s.console.getParent()).fullScroll(ScrollView.FOCUS_DOWN);});});
    }
    public static void update(String message,String statusText){
        OutputActivity s=active;
        if(s==null||!s.uiReady){pendingOutput=message;pendingStatus=statusText;return;}
        s.runOnUiThread(()->{s.latestOutput=message==null?"":message;s.console.setText(s.latestOutput);s.state.setText(statusText==null?"":statusText);s.updateInputState();});
    }
    private void copyOutput(){
        ClipboardManager cb=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if(cb==null){Toast.makeText(this,"Clipboard unavailable",Toast.LENGTH_SHORT).show();return;}
        cb.setPrimaryClip(ClipData.newPlainText("KIX output",latestOutput));Toast.makeText(this,"Output copied",Toast.LENGTH_SHORT).show();
    }
    @Override protected void onDestroy(){if(active==this)active=null;super.onDestroy();}
}
