package io.github.infestdead.acam;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * The quiet sounds an alarm can make, on top of the camera's own sound or without it. They are
 * worked out here rather than shipped as recordings: each is a second or less of a few sine notes.
 * Played as media, so the volume keys set how loud they are.
 */
final class AlarmTone {
    static final int OFF = 0, CHIRP = 1, CHIME = 2, DROP = 3;
    static final String[] NAMES = {"Off", "Chirp", "Chime", "Drop"};

    private static final int RATE = 44100;

    private AudioTrack track;
    private int loaded = OFF;

    /** Plays the tone from its start; one that is still sounding is cut short. */
    void play(int tone) {
        if (tone < CHIRP || tone > DROP) return;
        try {
            if (track == null || loaded != tone) {
                release();
                short[] pcm = render(tone);
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(pcm.length * 2)
                        .build();
                track.write(pcm, 0, pcm.length);
                loaded = tone;
            } else {
                track.stop();
                track.reloadStaticData();
            }
            track.play();
        } catch (RuntimeException e) {
            release(); // no sound this time; the red glow is still there
        }
    }

    void release() {
        if (track != null) {
            try {
                track.release();
            } catch (RuntimeException ignored) { }
        }
        track = null;
        loaded = OFF;
    }

    private static short[] render(int tone) {
        float[] out;
        switch (tone) {
            case CHIRP:
                // A small bird: three short whistles, each sliding in pitch, the last one falling.
                out = new float[RATE * 45 / 100];
                whistle(out, 0.000, 0.070, 3100, 4300, 0.30f);
                whistle(out, 0.115, 0.060, 3500, 4700, 0.30f);
                whistle(out, 0.220, 0.110, 4400, 3300, 0.26f);
                break;
            case CHIME:
                // Two soft bell notes, the second a third lower, each ringing out.
                out = new float[RATE * 110 / 100];
                bell(out, 0.00, 1318.5, 0.28f);
                bell(out, 0.28, 1046.5, 0.28f);
                break;
            default:
                // Two drops of water: a short note that bends upwards as it dies away.
                out = new float[RATE * 45 / 100];
                drop(out, 0.00, 620, 1250, 0.34f);
                drop(out, 0.19, 820, 1650, 0.28f);
                break;
        }
        short[] pcm = new short[out.length];
        for (int i = 0; i < out.length; i++) {
            pcm[i] = (short) (Math.max(-1f, Math.min(1f, out[i])) * 32767);
        }
        return pcm;
    }

    /** A sine sliding from one pitch to another under a smooth rise and fall. */
    private static void whistle(float[] out, double at, double length, double from, double to, float gain) {
        int start = (int) (at * RATE), n = (int) (length * RATE);
        double phase = 0;
        for (int i = 0; i < n && start + i < out.length; i++) {
            double t = (double) i / n;
            phase += 2 * Math.PI * (from + (to - from) * t) / RATE;
            double shape = Math.sin(Math.PI * t);
            out[start + i] += (float) (gain * shape * shape * Math.sin(phase));
        }
    }

    /** A struck note: the pitch with two fainter overtones that die away sooner. */
    private static void bell(float[] out, double at, double pitch, float gain) {
        int start = (int) (at * RATE);
        for (int i = 0; start + i < out.length; i++) {
            double t = (double) i / RATE;
            double attack = Math.min(1.0, t / 0.004);
            double w = 2 * Math.PI * pitch * t;
            double v = Math.exp(-t * 5.5) * Math.sin(w)
                    + 0.30 * Math.exp(-t * 9) * Math.sin(2.0 * w)
                    + 0.12 * Math.exp(-t * 14) * Math.sin(2.76 * w);
            out[start + i] += (float) (gain * attack * v);
        }
    }

    private static void drop(float[] out, double at, double from, double to, float gain) {
        int start = (int) (at * RATE), n = (int) (0.16 * RATE);
        double phase = 0;
        for (int i = 0; i < n && start + i < out.length; i++) {
            double t = (double) i / RATE;
            double bend = 1 - Math.exp(-t / 0.035); // most of the rise happens straight away
            phase += 2 * Math.PI * (from + (to - from) * bend) / RATE;
            double attack = Math.min(1.0, t / 0.003);
            double tail = Math.min(1.0, (n - i) / (0.01 * RATE)); // no click where it is cut off
            out[start + i] += (float) (gain * attack * tail * Math.exp(-t * 28) * Math.sin(phase));
        }
    }
}
