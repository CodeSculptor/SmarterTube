package com.liskovsoft.smartyoutubetv2.mobile.diag;

import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.misc.DiagSink;
import com.liskovsoft.smartyoutubetv2.mobile.stats.CrashReport;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * A small on-device event log (about 64 KB, newest kept) of the things that matter when playback
 * misbehaves: player errors, why a player closed, which activity called finish(), crashes.
 *
 * It never leaves the device by itself. Only the user pressing "Send diagnostics" (About) shows it
 * and, if they confirm, shares or uploads it. Lines are scrubbed by {@link DiagSanitizer}.
 */
public final class DiagLog {
    private static final String FILE = "diag.log";
    private static final long MAX_BYTES = 64 * 1024;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private static File sFile;

    private DiagLog() {}

    /** Call early in Application.onCreate (before upstream installs its crash handler). */
    public static synchronized void install(Context context) {
        sFile = new File(context.getApplicationContext().getFilesDir(), FILE);
        DiagSink.install(DiagLog::event);

        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                event("crash", CrashReport.trace(e).replace("\n\tat ", " < ")); // message-free
            } catch (Throwable ignored) {
                // never interfere with the crash itself
            }
            if (previous != null) {
                previous.uncaughtException(thread, e);
            }
        });
        event("app", "started");
    }

    public static synchronized void event(String tag, String message) {
        if (sFile == null) {
            return;
        }
        String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                + " " + tag + ": " + DiagSanitizer.clean(message) + "\n";
        try (FileOutputStream out = new FileOutputStream(sFile, true)) {
            out.write(line.getBytes(UTF8));
        } catch (IOException ignored) {
            return;
        }
        if (sFile.length() > MAX_BYTES) {
            trim();
        }
    }

    /** The called-from chain (class.method only, no line numbers or messages) for "who closed it". */
    public static String callers(int max) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (StackTraceElement f : new Throwable().getStackTrace()) {
            String c = f.getClassName();
            if (c.startsWith("com.liskovsoft") && !c.contains("DiagLog")) {
                if (n++ > 0) {
                    sb.append(" < ");
                }
                sb.append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(f.getMethodName());
                if (n >= max) {
                    break;
                }
            }
        }
        return sb.toString();
    }

    public static synchronized List<String> read() {
        List<String> lines = new ArrayList<>();
        if (sFile == null || !sFile.exists()) {
            return lines;
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(sFile), UTF8))) {
            String l;
            while ((l = r.readLine()) != null) {
                lines.add(l);
            }
        } catch (IOException ignored) {
        }
        return lines;
    }

    private static void trim() {
        List<String> lines = read();
        try (FileOutputStream out = new FileOutputStream(sFile, false)) {
            for (int i = lines.size() / 2; i < lines.size(); i++) {
                out.write((lines.get(i) + "\n").getBytes(UTF8));
            }
        } catch (IOException ignored) {
        }
    }
}
