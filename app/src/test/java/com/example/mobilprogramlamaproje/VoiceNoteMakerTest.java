package com.example.mobilprogramlamaproje;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class VoiceNoteMakerTest {

    private static final int RATE = VoiceNoteMaker.SAMPLE_RATE;

    @Test
    public void lowVoiceBecomesEightNotes() {
        assertNotesInTune(VoiceNoteMaker.makeNotes(voice(110, 1.2, 3000)));
    }

    @Test
    public void highVoiceBecomesEightNotes() {
        assertNotesInTune(VoiceNoteMaker.makeNotes(voice(230, 1.2, 3000)));
    }

    @Test
    public void childVoiceAboveNotesBecomesEightNotes() {
        assertNotesInTune(VoiceNoteMaker.makeNotes(voice(380, 1.2, 3000)));
    }

    @Test
    public void shortQuietVoiceBecomesEightNotes() {
        assertNotesInTune(VoiceNoteMaker.makeNotes(voice(180, 0.25, 900)));
    }

    @Test
    public void whistleBecomesEightNotes() {
        short[] recording = new short[RATE * 3 / 2];
        for (int i = RATE / 4; i < RATE; i++) {
            recording[i] = (short) (6000 * Math.sin(2 * Math.PI * 1200 * i / RATE));
        }
        assertNotesInTune(VoiceNoteMaker.makeNotes(recording));
    }

    @Test
    public void clapBecomesEightNotes() {
        Random random = new Random(1);
        short[] recording = new short[RATE * 3 / 2];
        for (int i = 0; i < RATE / 10; i++) {
            recording[RATE / 2 + i] = (short) (random.nextGaussian() * 6000 * Math.exp(-i / 700.0));
        }
        assertNotesInTune(VoiceNoteMaker.makeNotes(recording));
    }

    @Test
    public void silenceAndTooShortRecordingAreRejected() {
        Random random = new Random(2);
        short[] noise = new short[RATE * 2];
        for (int i = 0; i < noise.length; i++) {
            noise[i] = (short) (random.nextGaussian() * 60);
        }
        assertNull(VoiceNoteMaker.makeNotes(noise));
        assertNull(VoiceNoteMaker.makeNotes(new short[RATE]));
        assertNull(VoiceNoteMaker.makeNotes(new short[0]));
    }

    /** Hafif titreyen, "a" benzeri bir insan sesi; başında ve sonunda oda gürültüsü var. */
    private static short[] voice(double frequency, double seconds, double level) {
        Random random = new Random(3);
        short[] out = new short[RATE * 2];
        int start = RATE / 4;
        int length = (int) (seconds * RATE);
        double phase = 0;
        for (int i = 0; i < out.length; i++) {
            double value = random.nextGaussian() * 25;
            if (i >= start && i < start + length) {
                double t = (double) (i - start) / RATE;
                double f = frequency * (1 + 0.02 * Math.sin(2 * Math.PI * 5 * t) - 0.05 * t);
                phase += 2 * Math.PI * f / RATE;
                double fade = Math.min(1, Math.min(t, seconds - t) / 0.03);
                for (int k = 1; k * f < 5000; k++) {
                    double hz = k * f;
                    double formants = 1 / (1 + Math.pow((hz - 750) / 120, 2))
                            + 0.6 / (1 + Math.pow((hz - 1200) / 150, 2))
                            + 0.2 / (1 + Math.pow((hz - 2600) / 250, 2)) + 0.03;
                    value += fade * level * formants * Math.sin(k * phase);
                }
            }
            out[i] = (short) Math.max(-32768, Math.min(32767, value));
        }
        return out;
    }

    private static void assertNotesInTune(short[][] notes) {
        assertNotNull(notes);
        assertEquals(8, notes.length);
        for (int n = 0; n < notes.length; n++) {
            assertEquals(VoiceNoteMaker.NOTE_FRAMES, notes[n].length);
            assertEquals("Baş yumuşak olmalı", 0, notes[n][0]);
            assertEquals("Son yumuşak olmalı", 0, notes[n][notes[n].length - 1]);
            int peak = 0;
            float[] sound = new float[notes[n].length];
            for (int i = 0; i < sound.length; i++) {
                sound[i] = notes[n][i];
                peak = Math.max(peak, Math.abs(notes[n][i]));
            }
            assertTrue("Ses düzeyi " + peak, peak > 5000 && peak <= 12000);
            for (int start = RATE / 10; start <= RATE / 4; start += RATE / 20) {
                double heard = RATE / VoiceNoteMaker.detectPeriod(sound, start);
                double cents = 1200 * Math.log(heard / VoiceNoteMaker.NOTE_FREQUENCIES[n]) / Math.log(2);
                assertTrue("Nota " + n + " " + heard + " Hz", Math.abs(cents) < 25);
            }
        }
    }
}
