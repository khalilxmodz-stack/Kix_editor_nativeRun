package dev.kix.editor;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class RunnerService extends Service {
    public static final int MSG_RUN=1, MSG_CANCEL=2, MSG_RESULT=3, MSG_INPUT=4, MSG_OUTPUT=5;
    public static final String EXTRA_LIBRARY="dev.kix.editor.runner.LIBRARY";
    public static final String EXTRA_STDIN="dev.kix.editor.runner.STDIN";
    public static final String EXTRA_OUTPUT="dev.kix.editor.runner.OUTPUT";
    public static final String EXTRA_RESULT="dev.kix.editor.runner.RESULT";
    public static final String EXTRA_PROGRAM_OUTPUT="dev.kix.editor.runner.PROGRAM_OUTPUT";
    public static final String EXTRA_INPUT_LINE="dev.kix.editor.runner.INPUT_LINE";
    public static final String EXTRA_CHUNK="dev.kix.editor.runner.CHUNK";
    static { System.loadLibrary("kix_jni"); }
    private static native String nativeRun(String libraryPath,String stdinPath,String outputPath);
    private volatile FileOutputStream inputWriter;
    private final Object inputLock = new Object();
    private final java.util.ArrayDeque<String> pendingInput = new java.util.ArrayDeque<>();

    private final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message message) {
            if(message.what==MSG_CANCEL){ Process.killProcess(Process.myPid()); return; }
            if(message.what==MSG_INPUT){
                String line=message.getData().getString(EXTRA_INPUT_LINE,"");
                synchronized(inputLock) {
                    FileOutputStream writer=inputWriter;
                    if(writer==null) { pendingInput.addLast(line); return; }
                    try { writer.write(line.getBytes("UTF-8")); writer.flush(); }
                    catch(IOException ignored){}
                }
                return;
            }
            if(message.what!=MSG_RUN)return;
            Bundle data=message.getData();
            new Thread(() -> runProgram(data.getString(EXTRA_LIBRARY,""),
                    data.getString(EXTRA_STDIN,""),data.getString(EXTRA_OUTPUT,""),message.replyTo),
                    "KIX-native-program").start();
        }
    });

    private void runProgram(String library,String stdin,String output,Messenger reply) {
        Thread inputOpen=new Thread(() -> {
            try {
                FileOutputStream writer=new FileOutputStream(stdin);
                synchronized(inputLock) {
                    inputWriter=writer;
                    while(!pendingInput.isEmpty()) {
                        writer.write(pendingInput.removeFirst().getBytes("UTF-8"));
                    }
                    writer.flush();
                }
            } catch(IOException ignored) {}
        },"KIX-stdin-pipe");
        Thread outputRead=new Thread(() -> {
            try(InputStream stream=new FileInputStream(output)){
                byte[] bytes=new byte[2048]; int count;
                while((count=stream.read(bytes))!=-1){
                    if(reply!=null){
                        Bundle data=new Bundle(); data.putString(EXTRA_CHUNK,new String(bytes,0,count,"UTF-8"));
                        Message update=Message.obtain(null,MSG_OUTPUT); update.setData(data);
                        try{reply.send(update);}catch(RemoteException ignored){}
                    }
                }
            }catch(IOException ignored){}
        },"KIX-stdout-pipe");
        inputOpen.start();
        outputRead.start();

        String result;
        try{
            // nativeRun opens the FIFO ends; the Java stream threads rendezvous with it.
            result=nativeRun(library,stdin,output);
        }catch(Throwable e){
            result="ERROR\nRunner error: "+e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage());
        }finally{
            synchronized(inputLock) {
                FileOutputStream writer=inputWriter; inputWriter=null; pendingInput.clear();
                if(writer!=null)try{writer.close();}catch(IOException ignored){}
            }
        }
        try{outputRead.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        if(reply!=null){
            Message response=Message.obtain(null,MSG_RESULT); Bundle data=new Bundle();
            data.putString(EXTRA_RESULT,result==null?"ERROR\nNo native result.":result);
            response.setData(data); try{reply.send(response);}catch(RemoteException ignored){}
        }
        stopSelf();
    }
    @Override public IBinder onBind(Intent intent){return endpoint.getBinder();}
}
