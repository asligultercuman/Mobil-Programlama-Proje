package com.example.mobilprogramlamaproje;

import java.util.ArrayList;
import java.util.List;

/**
 * Kaydedilen tek bir sesten oyunun 8 notasını (Do4 - Do5) üretir.
 *
 * Perdesi olan seslerde ("laaa", ıslık) ses, periyot uzunluğunda küçük parçalara ayrılır ve
 * parçalar notanın frekansında yeniden dizilir (PSOLA). Böylece perde değişir ama sesin süresi
 * ve kime ait olduğu korunur. Perdesi olmayan seslerde (alkış, masaya vurma) kayıt, notanın
 * frekansında titreşen bir tele vurulmuş gibi işlenir (Karplus-Strong).
 */
final class VoiceNoteMaker {

    static final int SAMPLE_RATE = 44100;
    static final int NOTE_FRAMES = SAMPLE_RATE * 45 / 100; // melodide notalar 500 ms arayla çalar
    static final double[] NOTE_FREQUENCIES = {
            261.63, 293.66, 329.63, 349.23, 392.00, 440.00, 493.88, 523.25
    };

    private static final int MIN_LAG = SAMPLE_RATE / 2000; // en tiz: 2000 Hz
    private static final int MAX_LAG = SAMPLE_RATE / 70;   // en pes: 70 Hz
    private static final int COMPARE_FRAMES = 1024;
    private static final int HOP = SAMPLE_RATE / 50;       // 20 ms
    private static final double YIN_THRESHOLD = 0.15;
    private static final double MIN_LEVEL = 300;           // bundan sessiz kayıt kabul edilmez
    private static final int MIN_VOICED_HOPS = 4;
    private static final int MAX_SOURCE_FRAMES = SAMPLE_RATE * 7 / 10;

    // Üç nota üst üste binince NoteMixer'da taşma olmasın: 3 x 0.8 x 12000 < 32767
    private static final double TARGET_RMS = 4500;
    private static final double MAX_PEAK = 12000;

    private VoiceNoteMaker() {
    }

    /** Kayıttan 8 nota üretir; kayıtta duyulur bir ses yoksa null döner. */
    static short[][] makeNotes(short[] recording) {
        float[] sound = highPass(recording);
        int hops = sound.length / HOP;
        double[] levels = new double[hops];
        int loudest = 0;
        for (int h = 0; h < hops; h++) {
            levels[h] = rms(sound, h * HOP, HOP);
            if (levels[h] > levels[loudest]) {
                loudest = h;
            }
        }
        if (hops == 0 || levels[loudest] < MIN_LEVEL) {
            return null;
        }

        double[] periods = new double[hops]; // 0: bu bölümde perde yok
        double quiet = Math.max(MIN_LEVEL / 2, levels[loudest] * 0.15);
        for (int h = 0; h < hops; h++) {
            if (levels[h] >= quiet) {
                periods[h] = detectPeriod(sound, h * HOP);
            }
        }

        int[] run = findBestVoicedRun(levels, periods);
        List<Double> marks = run == null ? new ArrayList<>() : findPitchMarks(sound, periods, run);
        short[][] notes = new short[NOTE_FREQUENCIES.length][];
        for (int i = 0; i < notes.length; i++) {
            double frequency = NOTE_FREQUENCIES[i];
            float[] note = marks.size() >= 3
                    ? shiftVoice(sound, periods, marks, frequency)
                    : pluck(sound, Math.max(0, loudest - 1) * HOP, frequency);
            notes[i] = finish(note);
        }
        return notes;
    }

    /**
     * start'tan başlayan bölümün periyodunu örnek sayısı olarak bulur (YIN yöntemi).
     * Perde yoksa 0 döner.
     */
    static double detectPeriod(float[] sound, int start) {
        if (start + COMPARE_FRAMES + MAX_LAG + 1 >= sound.length) {
            return 0;
        }
        double[] score = new double[MAX_LAG + 2];
        double total = 0;
        for (int lag = 1; lag < score.length; lag++) {
            float difference = 0;
            for (int i = start; i < start + COMPARE_FRAMES; i++) {
                float d = sound[i] - sound[i + lag];
                difference += d * d;
            }
            total += difference;
            score[lag] = total == 0 ? 1 : difference * lag / total;
        }
        for (int lag = MIN_LAG; lag <= MAX_LAG; lag++) {
            if (score[lag] < YIN_THRESHOLD) {
                while (lag < MAX_LAG && score[lag + 1] < score[lag]) {
                    lag++;
                }
                return lag + peakOffset(score[lag - 1], score[lag], score[lag + 1]);
            }
        }
        return 0;
    }

    /** Perdesi ani değişmeyen bölümlerden en güçlüsünü {ilk, son + 1} olarak döner. */
    private static int[] findBestVoicedRun(double[] levels, double[] periods) {
        int[] best = null;
        double bestEnergy = 0;
        int start = 0;
        while (start < periods.length) {
            if (periods[start] == 0) {
                start++;
                continue;
            }
            int end = start + 1;
            double energy = levels[start];
            while (end < periods.length && periods[end] > 0
                    && Math.abs(periods[end] / periods[end - 1] - 1) < 0.25) {
                energy += levels[end++];
            }
            if (end - start >= MIN_VOICED_HOPS && energy > bestEnergy) {
                bestEnergy = energy;
                best = new int[]{start, end};
            }
            start = end;
        }
        return best;
    }

    /**
     * Her periyodun aynı noktasını işaretler; parçalar bu noktalardan kesilir.
     * Konumlar kesirlidir: tam sayıya yuvarlanırsa hata her adımda birikir ve nota yanlış perdeden çıkar.
     */
    private static List<Double> findPitchMarks(float[] sound, double[] periods, int[] run) {
        List<Double> marks = new ArrayList<>();
        int from = run[0] * HOP;
        int to = Math.min(run[1] * HOP, from + MAX_SOURCE_FRAMES);
        int firstPeriod = (int) Math.round(periods[run[0]]);
        int first = from + firstPeriod;
        for (int i = first; i < from + 2 * firstPeriod && i < sound.length; i++) {
            if (sound[i] > sound[first]) {
                first = i;
            }
        }
        double mark = first;
        while (mark < to) {
            marks.add(mark);
            double period = periods[(int) mark / HOP];
            int center = (int) Math.round(mark);
            int half = (int) Math.round(period / 2);
            int slack = Math.max(2, (int) Math.round(period * 0.2));
            int expected = (int) Math.round(period);
            if (center - half < 0 || center + expected + slack + half >= sound.length) {
                break;
            }
            double[] matches = new double[2 * slack + 1];
            int best = 0;
            for (int c = 0; c < matches.length; c++) {
                matches[c] = similarity(sound, center, center + expected - slack + c, half);
                if (matches[c] > matches[best]) {
                    best = c;
                }
            }
            double step = expected - slack + best;
            if (best > 0 && best < matches.length - 1) {
                step += peakOffset(matches[best - 1], matches[best], matches[best + 1]);
            }
            mark += step;
        }
        return marks;
    }

    private static double similarity(float[] sound, int a, int b, int half) {
        double match = 0;
        double energy = 1;
        for (int i = -half; i <= half; i++) {
            match += sound[a + i] * sound[b + i];
            energy += sound[b + i] * sound[b + i];
        }
        return match / Math.sqrt(energy);
    }

    /** Üç komşu değerden geçen parabolün tepe (veya çukur) noktasının ortadakine uzaklığı. */
    private static double peakOffset(double before, double middle, double after) {
        double curve = before - 2 * middle + after;
        double offset = curve == 0 ? 0 : (before - after) / (2 * curve);
        return Math.max(-0.5, Math.min(0.5, offset));
    }

    private static float[] shiftVoice(float[] sound, double[] periods, List<Double> marks,
                                      double frequency) {
        float[] out = new float[NOTE_FRAMES];
        double targetPeriod = SAMPLE_RATE / frequency;
        double firstMark = marks.get(0);
        double sourceLength = marks.get(marks.size() - 1) - firstMark;
        int nearest = 0;
        for (double center = 0; center < NOTE_FRAMES; center += targetPeriod) {
            double wanted = firstMark + center / NOTE_FRAMES * sourceLength;
            while (nearest + 1 < marks.size()
                    && Math.abs(marks.get(nearest + 1) - wanted) <= Math.abs(marks.get(nearest) - wanted)) {
                nearest++;
            }
            double mark = marks.get(nearest);
            double period = periods[(int) mark / HOP];
            // Ses notadan tizse (ıslık, çocuk sesi) parça yavaş okunur, yoksa nota pesleşmez.
            double speed = Math.min(1, period / targetPeriod);
            double half = period / speed;
            int begin = Math.max(0, (int) Math.ceil(center - half));
            int end = Math.min(NOTE_FRAMES - 1, (int) Math.floor(center + half));
            for (int i = begin; i <= end; i++) {
                double distance = i - center;
                double window = 0.5 + 0.5 * Math.cos(Math.PI * distance / half);
                out[i] += (float) (window * sampleAt(sound, mark + distance * speed));
            }
        }
        return out;
    }

    private static float[] pluck(float[] sound, int start, double frequency) {
        float[] out = new float[NOTE_FRAMES];
        // Ortalama alan süzgeç yarım örnek gecikme ekler.
        double delay = SAMPLE_RATE / frequency - 0.5;
        int whole = (int) delay;
        float part = (float) (delay - whole);
        int hitFrames = SAMPLE_RATE * 60 / 1000;
        for (int i = 0; i < NOTE_FRAMES; i++) {
            float value = 0;
            if (i < hitFrames && start + i < sound.length) {
                value = sound[start + i] * (1 - (float) i / hitFrames);
            }
            if (i >= whole + 2) {
                float now = out[i - whole] * (1 - part) + out[i - whole - 1] * part;
                float previous = out[i - whole - 1] * (1 - part) + out[i - whole - 2] * part;
                value += 0.99f * 0.5f * (now + previous);
            }
            out[i] = value;
        }
        return out;
    }

    /** Ses düzeyini diğer notalarla eşitler, başını ve sonunu yumuşatır. */
    private static short[] finish(float[] note) {
        int attack = SAMPLE_RATE * 5 / 1000;
        int release = SAMPLE_RATE * 80 / 1000;
        double peak = 1;
        for (int i = 0; i < note.length; i++) {
            float gain = Math.min(1f, Math.min((float) i / attack, (float) (note.length - 1 - i) / release));
            note[i] *= gain;
            peak = Math.max(peak, Math.abs(note[i]));
        }
        double level = Math.max(1, rms(note, 0, note.length));
        double scale = Math.min(TARGET_RMS / level, MAX_PEAK / peak);
        short[] out = new short[note.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) Math.round(note[i] * scale);
        }
        return out;
    }

    /** Mikrofonun sabit kaymasını ve 60 Hz altındaki uğultuyu azaltır. */
    private static float[] highPass(short[] in) {
        float[] out = new float[in.length];
        float keep = (float) Math.exp(-2 * Math.PI * 60 / SAMPLE_RATE);
        for (int i = 1; i < in.length; i++) {
            out[i] = keep * (out[i - 1] + in[i] - in[i - 1]);
        }
        return out;
    }

    private static double sampleAt(float[] sound, double position) {
        int index = (int) Math.floor(position);
        if (index < 0 || index + 1 >= sound.length) {
            return 0;
        }
        double part = position - index;
        return sound[index] * (1 - part) + sound[index + 1] * part;
    }

    private static double rms(float[] values, int start, int count) {
        double sum = 0;
        for (int i = start; i < start + count; i++) {
            sum += values[i] * values[i];
        }
        return Math.sqrt(sum / count);
    }
}
