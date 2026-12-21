package com.example.mobilprogramlamaproje;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Process;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Notaları arka planda sürekli açık kalan tek bir AudioTrack üzerinden çalar.
 * Her notada ses kanalı açılıp kapanmadığı için emülatörde cızırtı riski azalır.
 * Ses dosyaları 44100 Hz, mono, 16 bit WAV olmalıdır.
 */
public class SoundManager {

    private static final String TAG = "SoundManager";
    private static final int SAMPLE_RATE = 44100;
    private static final int CHUNK_FRAMES = SAMPLE_RATE / 100; // 10 ms
    private static final int START_BUFFER_FRAMES = CHUNK_FRAMES * 8; // 80 ms
    private static final int MAX_BUFFER_FRAMES = CHUNK_FRAMES * 25; // 250 ms
    private static final int BYTES_PER_FRAME = 2;
    private static final int STOP_ALL = -1;

    private final Context appContext;
    private final int[] rawResIds;
    private final boolean useVoiceNotes;
    private final Queue<Integer> commands = new ConcurrentLinkedQueue<>();
    private final Object lock = new Object();
    private boolean active = false;   // lock ile korunur
    private boolean released = false; // lock ile korunur

    /** useVoiceNotes true ise oyuncunun sesinden üretilen notalar, okunamazsa rawResIds çalınır. */
    public SoundManager(Context context, int[] rawResIds, boolean useVoiceNotes) {
        this.appContext = context.getApplicationContext();
        this.rawResIds = rawResIds.clone();
        this.useVoiceNotes = useVoiceNotes;
        new Thread(this::runAudio, "note-audio").start();
    }

    public void playNote(int index) {
        if (index >= 0) {
            commands.add(index);
        }
    }

    public void stopAll() {
        commands.add(STOP_ALL);
    }

    /** Ekran görünür olunca çağrılır. */
    public void resume() {
        setActive(true);
    }

    /** Ekran görünmez olunca çağrılır; arka planda ses açık kalmaz. */
    public void pause() {
        setActive(false);
    }

    public void release() {
        synchronized (lock) {
            released = true;
            lock.notifyAll();
        }
    }

    private void setActive(boolean value) {
        synchronized (lock) {
            active = value;
            lock.notifyAll();
        }
    }

    private void runAudio() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        AudioTrack track = null;
        try {
            short[][] notes = useVoiceNotes ? VoiceNotes.load(appContext) : null;
            if (notes == null) {
                notes = new short[rawResIds.length][];
                for (int i = 0; i < rawResIds.length; i++) {
                    notes[i] = readWav(rawResIds[i]);
                }
            }
            track = createTrack();
            playLoop(track, notes);
        } catch (IOException | RuntimeException e) {
            // Ses açılamazsa oyun sessiz devam etsin.
            Log.e(TAG, "Ses başlatılamadı", e);
        } finally {
            if (track != null) {
                track.release();
            }
        }
    }

    private void playLoop(AudioTrack track, short[][] notes) {
        NoteMixer mixer = new NoteMixer(SAMPLE_RATE);
        short[] chunk = new short[CHUNK_FRAMES];
        int lastUnderruns = track.getUnderrunCount();

        while (true) {
            synchronized (lock) {
                if (!active && !released) {
                    if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause();
                        track.flush();
                    }
                    while (!active && !released) {
                        try {
                            lock.wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    commands.clear();
                    mixer = new NoteMixer(SAMPLE_RATE);
                }
                if (released) {
                    return;
                }
            }
            if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) {
                track.play();
            }

            Integer command;
            while ((command = commands.poll()) != null) {
                if (command == STOP_ALL) {
                    mixer.stopAll();
                } else if (command < notes.length) {
                    mixer.start(command, notes[command]);
                }
            }
            mixer.mix(chunk);
            if (track.write(chunk, 0, chunk.length) < 0) {
                throw new IllegalStateException("AudioTrack.write başarısız");
            }

            // Cihaz sese yetişemiyorsa tamponu büyüt.
            int underruns = track.getUnderrunCount();
            if (underruns > lastUnderruns) {
                lastUnderruns = underruns;
                track.setBufferSizeInFrames(Math.min(
                        track.getBufferSizeInFrames() + CHUNK_FRAMES * 2, MAX_BUFFER_FRAMES));
            }
        }
    }

    private AudioTrack createTrack() {
        int minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBytes <= 0) {
            throw new IllegalStateException("Ses çıkışı desteklenmiyor: " + minBytes);
        }
        AudioTrack track = new AudioTrack(
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                new AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                Math.max(minBytes, MAX_BUFFER_FRAMES * BYTES_PER_FRAME),
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            throw new IllegalStateException("AudioTrack açılamadı");
        }
        // Kapasite büyük, kullanılan kısım küçük: gecikme az kalır, gerekirse büyütülür.
        track.setBufferSizeInFrames(Math.max(minBytes / BYTES_PER_FRAME, START_BUFFER_FRAMES));
        return track;
    }

    private short[] readWav(int resId) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = appContext.getResources().openRawResource(resId)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
        }
        return parseWav(bytes.toByteArray());
    }

    static short[] parseWav(byte[] wav) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        int position = 12; // "RIFF" + boyut + "WAVE"
        while (position + 8 <= wav.length) {
            boolean isData = wav[position] == 'd' && wav[position + 1] == 'a'
                    && wav[position + 2] == 't' && wav[position + 3] == 'a';
            int size = buffer.getInt(position + 4);
            position += 8;
            if (size < 0) {
                break;
            }
            if (isData) {
                short[] samples = new short[Math.min(size, wav.length - position) / BYTES_PER_FRAME];
                buffer.position(position);
                buffer.asShortBuffer().get(samples);
                return samples;
            }
            position += size + (size & 1);
        }
        throw new IOException("WAV dosyasında ses verisi yok");
    }
}
