package com.example.mobilprogramlamaproje;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

public class SoundManager {
    private final SoundPool soundPool;
    private final int[] soundIds;
    private final boolean[] loaded;

    public SoundManager(Context context, int[] rawResIds) {
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(8)
                .setAudioAttributes(audioAttributes)
                .build();

        soundIds = new int[rawResIds.length];
        loaded = new boolean[rawResIds.length];

        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            if (status == 0) {
                for (int i = 0; i < soundIds.length; i++) {
                    if (soundIds[i] == sampleId) {
                        loaded[i] = true;
                        break;
                    }
                }
            }
        });

        for (int i = 0; i < rawResIds.length; i++) {
            soundIds[i] = soundPool.load(context, rawResIds[i], 1);
        }
    }

    public void playNote(int index) {
        if (index < 0 || index >= soundIds.length) {
            return;
        }
        if (loaded[index]) {
            soundPool.play(soundIds[index], 1.0f, 1.0f, 1, 0, 1.0f);
        }
    }

    public void release() {
        soundPool.release();
    }
}
