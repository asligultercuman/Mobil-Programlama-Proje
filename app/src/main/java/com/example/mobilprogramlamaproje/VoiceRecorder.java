package com.example.mobilprogramlamaproje;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.util.Arrays;

/** Mikrofondan en fazla 2 saniyelik ses alır, notalara çevirir ve kaydeder. Tek kullanımlıktır. */
final class VoiceRecorder {

    enum Result { SAVED, NO_SOUND, FAILED }

    /** Bütün çağrılar ana iş parçacığında yapılır. */
    interface Listener {
        void onProcessing();

        void onFinished(Result result);
    }

    private static final String TAG = "VoiceRecorder";
    private static final int SAMPLE_RATE = VoiceNoteMaker.SAMPLE_RATE;
    private static final int MAX_FRAMES = SAMPLE_RATE * 2;
    private static final int SKIPPED_FRAMES = SAMPLE_RATE * 15 / 100; // düğmeye basma sesi kayda girmesin
    private static final int CHUNK_FRAMES = SAMPLE_RATE / 50;

    private final Context appContext;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean stopRequested = false;
    private volatile boolean cancelled = false;

    VoiceRecorder(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
    }

    void start() {
        new Thread(this::run, "voice-recorder").start();
    }

    /** Kaydı erken bitirir; o ana kadar alınan ses kullanılır. */
    void stop() {
        stopRequested = true;
    }

    /** Kaydı bırakır; sonuç bildirilmez. */
    void cancel() {
        cancelled = true;
        stopRequested = true;
    }

    private void run() {
        Result result;
        try {
            short[] recording = record();
            notifyListener(listener::onProcessing);
            short[][] notes = VoiceNoteMaker.makeNotes(recording);
            if (notes == null) {
                result = Result.NO_SOUND;
            } else {
                if (cancelled) {
                    return;
                }
                VoiceNotes.save(appContext, notes);
                result = Result.SAVED;
            }
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Ses kaydedilemedi", e);
            result = Result.FAILED;
        }
        Result finalResult = result;
        notifyListener(() -> listener.onFinished(finalResult));
    }

    private void notifyListener(Runnable call) {
        mainHandler.post(() -> {
            if (!cancelled) {
                call.run();
            }
        });
    }

    @SuppressLint("MissingPermission") // İzin, kayıt başlamadan önce VoiceNotesCard içinde alınır.
    private short[] record() throws IOException {
        int minBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBytes <= 0) {
            throw new IOException("Mikrofon desteklenmiyor: " + minBytes);
        }
        AudioRecord recorder = new AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minBytes, SAMPLE_RATE)); // yarım saniyelik tampon
        try {
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("Mikrofon açılamadı");
            }
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("Kayıt başlatılamadı");
            }
            short[] samples = new short[SKIPPED_FRAMES + MAX_FRAMES];
            int count = 0;
            while (count < samples.length && !stopRequested) {
                int read = recorder.read(samples, count, Math.min(CHUNK_FRAMES, samples.length - count));
                if (read <= 0) {
                    throw new IOException("Mikrofon okunamadı: " + read);
                }
                count += read;
            }
            return Arrays.copyOfRange(samples, Math.min(SKIPPED_FRAMES, count), count);
        } finally {
            recorder.release();
        }
    }
}
