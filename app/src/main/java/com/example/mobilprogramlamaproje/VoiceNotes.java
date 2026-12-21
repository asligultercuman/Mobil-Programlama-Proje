package com.example.mobilprogramlamaproje;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Oyuncunun sesinden üretilen 8 notayı telefonda saklar.
 * Ses kişisel veri olduğu için ham kayıt tutulmaz ve notalar bulut yedeğine girmez.
 */
final class VoiceNotes {

    private static final String TAG = "VoiceNotes";
    private static final String FILE_NAME = "voice_notes.pcm";
    private static final String PREFS_NAME = "app_prefs";
    private static final String KEY_ENABLED = "voice_notes_enabled";

    private VoiceNotes() {
    }

    static boolean exist(Context context) {
        return file(context).getBaseFile().exists();
    }

    static boolean isEnabled(Context context) {
        return exist(context) && prefs(context).getBoolean(KEY_ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static void save(Context context, short[][] notes) throws IOException {
        ByteBuffer bytes = newBuffer();
        for (short[] note : notes) {
            for (short sample : note) {
                bytes.putShort(sample);
            }
        }
        AtomicFile file = file(context);
        FileOutputStream out = file.startWrite();
        try {
            out.write(bytes.array());
            file.finishWrite(out);
        } catch (IOException e) {
            file.failWrite(out);
            throw e;
        }
    }

    /** Kayıtlı notaları okur; kayıt yoksa veya okunamıyorsa null döner. */
    static short[][] load(Context context) {
        if (!exist(context)) {
            return null;
        }
        try {
            byte[] data = file(context).readFully();
            ByteBuffer bytes = newBuffer();
            if (data.length != bytes.capacity()) {
                Log.w(TAG, "Kayıtlı nota dosyasının boyutu beklenenden farklı: " + data.length);
                return null;
            }
            bytes.put(data);
            bytes.flip();
            short[][] notes = new short[VoiceNoteMaker.NOTE_FREQUENCIES.length][VoiceNoteMaker.NOTE_FRAMES];
            for (short[] note : notes) {
                for (int i = 0; i < note.length; i++) {
                    note[i] = bytes.getShort();
                }
            }
            return notes;
        } catch (IOException e) {
            Log.w(TAG, "Kayıtlı notalar okunamadı", e);
            return null;
        }
    }

    static void delete(Context context) {
        file(context).delete();
        setEnabled(context, false);
    }

    private static ByteBuffer newBuffer() {
        int samples = VoiceNoteMaker.NOTE_FREQUENCIES.length * VoiceNoteMaker.NOTE_FRAMES;
        return ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), FILE_NAME));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
