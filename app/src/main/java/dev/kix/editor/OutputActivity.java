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
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
public class OutputActivity extends Activity {
 public static final String EXTRA_OUTPUT="dev.kix.editor.extra.OUTPUT", EXTRA_STATUS="dev.kix.editor.extra.STATUS";
 private static volatile OutputActivity active; private static volatile String pendingOutput,pendingStatus;
 private volatile boolean uiReady; private TextView console,state; private EditText input; private Button send;
 private static volatile Runnable stopAction; public interface InputAction { void send(String line); }
 private static volatile InputAction inputAction; private String latestOutput="";
 private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 @Override protected void onCreate(Bundle saved){
  super.onCreate(saved);active=this;getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);root.setPadding(dp(4),dp(4),dp(4),dp(4));setContentView(root);
  LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setBackgroundColor(Color.BLACK);
  Button copy=new Button(this);copy.setText("Copy");copy.setAllCaps(false);Button stop=new Button(this);stop.setText("Stop");stop.setAllCaps(false);Button back=new Button(this);back.setText("Editor");back.setAllCaps(false);
  toolbar.addView(copy);toolbar.addView(stop);toolbar.addView(back);root.addView(toolbar);
  state=new TextView(this);state.setTextColor(Color.GRAY);state.setTextSize(10);state.setPadding(dp(4),0,dp(4),dp(2));root.addView(state);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);
  console=new TextView(this);console.setTextColor(Color.WHITE);console.setTextSize(16);console.setTypeface(Typeface.MONOSPACE);console.setTextIsSelectable(true);console.setGravity(Gravity.TOP|Gravity.START);console.setPadding(dp(4),dp(4),dp(4),dp(8));console.setBackgroundColor(Color.BLACK);
  scroll.addView(console,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
  LinearLayout inputRow=new LinearLayout(this);inputRow.setGravity(Gravity.CENTER_VERTICAL);inputRow.setBackgroundColor(Color.BLACK);
  input=new EditText(this);input.setSingleLine(true);input.setTextColor(Color.WHITE);input.setTextSize(16);input.setTypeface(Typeface.MONOSPACE);input.setPadding(dp(4),0,dp(4),0);input.setBackgroundColor(Color.BLACK);input.setCursorVisible(true);
  input.setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_EXTRACT_UI);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
  inputRow.addView(input,new LinearLayout.LayoutParams(0,dp(42),1f));send=new Button(this);send.setText("↵");send.setAllCaps(false);inputRow.addView(send,new LinearLayout.LayoutParams(dp(48),dp(42)));root.addView(inputRow);
  copy.setOnClickListener(v->copyOutput());back.setOnClickListener(v->finish());stop.setOnClickListener(v->{Runnable a=stopAction;if(a!=null)a.run();else Toast.makeText(this,"No running program",Toast.LENGTH_SHORT).show();});
  send.setOnClickListener(v->sendInput());input.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_SEND||id==EditorInfo.IME_ACTION_DONE||id==EditorInfo.IME_ACTION_UNSPECIFIED){sendInput();return true;}return false;});
  uiReady=true;String initial=pendingOutput!=null?pendingOutput:getIntent().getStringExtra(EXTRA_OUTPUT);String initialStatus=pendingStatus!=null?pendingStatus:getIntent().getStringExtra(EXTRA_STATUS);
  pendingOutput=null;pendingStatus=null;update(initial,initialStatus);updateInputState();
 }
 private void sendInput(){String line=input.getText().toString();InputAction a=inputAction;if(a==null)return;append(line+"\n");a.send(line);input.setText("");}
 public static void setInputAction(InputAction a){inputAction=a;OutputActivity s=active;if(s!=null)s.runOnUiThread(()->{s.updateInputState();if(a!=null)s.showKeyboardForInput();});}
 private void showKeyboardForInput(){if(input==null||!input.isEnabled())return;input.requestFocus();input.post(()->{InputMethodManager imm=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);if(imm!=null)imm.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);});}
 private void updateInputState(){if(input==null||send==null)return;boolean enabled=inputAction!=null;input.setEnabled(enabled);send.setEnabled(enabled);}
 public static void setStopAction(Runnable a){stopAction=a;}
 public static void append(String message){OutputActivity s=active;if(s==null||!s.uiReady){pendingOutput=(pendingOutput==null?"":pendingOutput)+(message==null?"":message);return;}s.runOnUiThread(()->{String v=message==null?"":message;s.latestOutput+=v;s.console.append(v);s.console.post(()->{if(s.console.getParent() instanceof ScrollView)((ScrollView)s.console.getParent()).fullScroll(ScrollView.FOCUS_DOWN);});});}
 public static void update(String message,String statusText){OutputActivity s=active;if(s==null||!s.uiReady){pendingOutput=message;pendingStatus=statusText;return;}s.runOnUiThread(()->{s.latestOutput=message==null?"":message;s.console.setText(s.latestOutput);s.state.setText(statusText==null?"":statusText);s.updateInputState();});}
 private void copyOutput(){ClipboardManager cb=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);if(cb==null){Toast.makeText(this,"Clipboard unavailable",Toast.LENGTH_SHORT).show();return;}cb.setPrimaryClip(ClipData.newPlainText("KIX output",latestOutput));Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show();}
 @Override protected void onDestroy(){if(active==this)active=null;super.onDestroy();}
}