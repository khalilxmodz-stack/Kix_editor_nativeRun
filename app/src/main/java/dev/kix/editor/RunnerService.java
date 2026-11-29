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

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public class RunnerService extends Service {
    public static final int MSG_RUN = 1;
    public static final int MSG_CANCEL = 2;
    public static final int MSG_RESULT = 3;
    public static final String EXTRA_LIBRARY = "dev.kix.editor.runner.LIBRARY";
    public static final String EXTRA_STDIN = "dev.kix.editor.runner.STDIN";
    public static final String EXTRA_OUTPUT = "dev.kix.editor.runner.OUTPUT";
    public static final String EXTRA_RESULT = "dev.kix.editor.runner.RESULT";
    public static final String EXTRA_PROGRAM_OUTPUT = "dev.kix.editor.runner.PROGRAM_OUTPUT";

    static {
        System.loadLibrary("kix_jni");
    }

    private static native String nativeRun(String libraryPath, String stdinPath, String outputPath);

    private final Messenger endpoint = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message message) {
            if (message.what == MSG_CANCEL) {
                // This process contains only the disposable program runner.
                Process.killProcess(Process.myPid());
                return;
            }
            if (message.what != MSG_RUN) return;

            Bundle data = message.getData();
            final String library = data.getString(EXTRA_LIBRARY, "");
            final String stdin = data.getString(EXTRA_STDIN, "");
            final String output = data.getString(EXTRA_OUTPUT, "");
            final Messenger reply = message.replyTo;

            new Thread(() -> {
                String result;
                String programOutput;
                try {
                    result = nativeRun(library, stdin, output);
                    programOutput = readText(output);
                } catch (Throwable error) {
                    result = "ERROR\nRunner error: " + error.getClass().getSimpleName()
                            + ": " + String.valueOf(error.getMessage());
                    programOutput = "";
                }

                if (reply != null) {
                    Message response = Message.obtain(null, MSG_RESULT);
                    Bundle payload = new Bundle();
                    payload.putString(EXTRA_RESULT, result == null ? "ERROR\nNo native result." : result);
                    payload.putString(EXTRA_PROGRAM_OUTPUT, programOutput);
                    response.setData(payload);
                    try { reply.send(response); } catch (RemoteException ignored) {}
                }
                RunnerService.this.stopSelf();
            }, "KIX-native-program").start();
        }
    });

    private static String readText(String path) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream input = new FileInputStream(path)) {
            byte[] bytes = new byte[4096];
            int count;
            while ((count = input.read(bytes)) != -1) buffer.write(bytes, 0, count);
        }
        return buffer.toString("UTF-8");
    }

    @Override public IBinder onBind(Intent intent) {
        return endpoint.getBinder();
    }
}
