package com.example.mobilprogramlamaproje;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Çalan notaları tek bir ses akışında birleştirir.
 * Yarıda kesilen nota aniden susmaz, birkaç milisaniyede kısılır; ani kesilme "çıt" sesi yapar.
 */
class NoteMixer {

    private static final int MAX_VOICES = 3; // aynı anda duyulan en fazla nota; toplam ses taşmasın diye
    private static final float VOLUME = 0.8f;

    private static final class Voice {
        final int noteIndex;
        final short[] samples;
        int position = 0;
        int fadeRemaining = -1; // -1: kısılmıyor

        Voice(int noteIndex, short[] samples) {
            this.noteIndex = noteIndex;
            this.samples = samples;
        }
    }

    private final int fadeFrames;
    private final List<Voice> voices = new ArrayList<>();
    private float[] sum = new float[0];

    NoteMixer(int sampleRate) {
        fadeFrames = Math.max(1, sampleRate * 8 / 1000); // 8 ms
    }

    void start(int noteIndex, short[] samples) {
        int active = 0;
        for (Voice voice : voices) {
            if (voice.fadeRemaining < 0) {
                if (voice.noteIndex == noteIndex) {
                    voice.fadeRemaining = fadeFrames;
                } else {
                    active++;
                }
            }
        }
        for (Voice voice : voices) { // en eski nota başta
            if (active < MAX_VOICES) {
                break;
            }
            if (voice.fadeRemaining < 0) {
                voice.fadeRemaining = fadeFrames;
                active--;
            }
        }
        voices.add(new Voice(noteIndex, samples));
    }

    void stopAll() {
        for (Voice voice : voices) {
            if (voice.fadeRemaining < 0) {
                voice.fadeRemaining = fadeFrames;
            }
        }
    }

    /** Sıradaki ses parçasını out dizisine yazar; çalan nota yoksa sessizlik yazar. */
    void mix(short[] out) {
        if (sum.length != out.length) {
            sum = new float[out.length];
        }
        Arrays.fill(sum, 0f);

        for (int v = voices.size() - 1; v >= 0; v--) {
            Voice voice = voices.get(v);
            for (int i = 0; i < out.length; i++) {
                if (voice.position >= voice.samples.length || voice.fadeRemaining == 0) {
                    break;
                }
                float gain = VOLUME;
                if (voice.fadeRemaining > 0) {
                    gain *= (float) voice.fadeRemaining / fadeFrames;
                    voice.fadeRemaining--;
                }
                sum[i] += voice.samples[voice.position++] * gain;
            }
            if (voice.position >= voice.samples.length || voice.fadeRemaining == 0) {
                voices.remove(v);
            }
        }

        for (int i = 0; i < out.length; i++) {
            out[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sum[i])));
        }
    }
}
