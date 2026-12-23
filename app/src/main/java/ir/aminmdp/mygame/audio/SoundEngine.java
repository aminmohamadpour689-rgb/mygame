package ir.aminmdp.mygame.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/**
 * Small procedural synthesizer: ambient wind/water/rain, relaxing pentatonic music
 * and one-shot sound effects. No audio asset files are needed.
 */
public class SoundEngine {
    public static final int SFX_CLICK = 0, SFX_CAST = 1, SFX_SPLASH = 2, SFX_NIBBLE = 3, SFX_BITE = 4,
            SFX_HOOK = 5, SFX_DASH = 6, SFX_REEL = 7, SFX_CATCH = 8, SFX_LOST = 9, SFX_BREAK = 10, SFX_BUY = 11;

    private static final int RATE = 22050;
    private static final int BLOCK = 512;
    private static final int MAX_VOICES = 10;

    private volatile AudioTrack track;
    private Thread thread;
    private volatile boolean running = false;
    private volatile float musicVol = 0.7f, sfxVol = 0.8f;
    private volatile float rain = 0f;
    private volatile boolean paused = false;

    private static class Voice {
        int type;
        float t, dur, ph, lp;
        boolean active;
    }

    private final Voice[] voices = new Voice[MAX_VOICES];
    private final Random rnd = new Random();

    public SoundEngine() {
        for (int i = 0; i < MAX_VOICES; i++) voices[i] = new Voice();
    }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            try {
                int minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (minBuf <= 0) minBuf = 4096;
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(minBuf * 2)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                track.play();
                if (paused) track.pause();
                short[] buf = new short[BLOCK];
                while (running) {
                    if (paused) {
                        try { Thread.sleep(20); } catch (InterruptedException ignored) {}
                        continue;
                    }
                    render(buf);
                    if (track != null) track.write(buf, 0, BLOCK);
                }
            } catch (Throwable t) {
                android.util.Log.w("SoundEngine", "Audio synth thread stopped", t);
            } finally {
                try {
                    if (track != null) { track.stop(); track.release(); }
                } catch (Throwable ignored) {}
                track = null;
            }
        }, "FishingSynth");
        thread.setDaemon(true);
        thread.start();
    }

    public void release() {
        running = false;
        AudioTrack t = track;
        try { if (t != null) { t.pause(); t.flush(); } } catch (Throwable ignored) {}
        thread = null;
    }

    public void setVolumes(float music, float sfx) {
        musicVol = clamp(music);
        sfxVol = clamp(sfx);
    }

    public void setRain(float r) { rain = clamp(r); }

    /** Pauses or resumes audio output (used when the app goes to the background). */
    public void setPaused(boolean p) {
        paused = p;
        AudioTrack t = track;
        try {
            if (t != null) {
                if (p) t.pause();
                else t.play();
            }
        } catch (Throwable ignored) {
        }
    }

    public void play(int type) {
        synchronized (voices) {
            for (int i = 0; i < MAX_VOICES; i++) {
                if (!voices[i].active) {
                    Voice v = voices[i];
                    v.type = type;
                    v.t = 0f;
                    v.ph = 0f;
                    v.lp = 0f;
                    v.active = true;
                    v.dur = durationOf(type);
                    return;
                }
            }
            // steal the oldest
            Voice v = voices[0];
            v.type = type; v.t = 0f; v.ph = 0f; v.lp = 0f; v.active = true; v.dur = durationOf(type);
        }
    }

    private static float durationOf(int type) {
        switch (type) {
            case SFX_CLICK: return 0.06f;
            case SFX_CAST: return 0.45f;
            case SFX_SPLASH: return 0.7f;
            case SFX_NIBBLE: return 0.12f;
            case SFX_BITE: return 0.55f;
            case SFX_HOOK: return 0.25f;
            case SFX_DASH: return 0.5f;
            case SFX_REEL: return 0.05f;
            case SFX_CATCH: return 1.1f;
            case SFX_LOST: return 0.8f;
            case SFX_BREAK: return 0.35f;
            case SFX_BUY: return 0.35f;
            default: return 0.2f;
        }
    }

    private static float clamp(float v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }

    // ---- continuous generator state
    private float musicStep = 0f, musicStepDur = 0.44f;
    private int musicIdx = 0;
    private float noteEnv = 0f, noteFreq = 220f, bassFreq = 110f, bassEnv = 0f;
    private float windLp = 0f, rainLp = 0f, waterLp = 0f, birdT = 0f, birdDur = 0f, birdPh = 0f, birdFreq = 0f;
    private float nextBird = 4f;
    private float tAmbient = 0f;
    private static final float[] SCALE = {0f, 3f, 5f, 7f, 10f, 12f, 15f, 17f, 19f, 22f, 24f};
    private static final int[] PATTERN = {0, 2, 3, 2, 5, 3, 4, 2, 0, 2, 3, 5, 7, 5, 4, 2};

    private void render(short[] out) {
        float mVol = musicVol, sVol = sfxVol, rainAmt = rain;
        float stepInc = 1f / RATE;
        synchronized (voices) {
        for (int i = 0; i < BLOCK; i++) {
            float s = 0f;

            // ---------- music: soft pentatonic arpeggio + bass pad
            musicStep += stepInc;
            if (musicStep >= musicStepDur) {
                musicStep -= musicStepDur;
                musicIdx = (musicIdx + 1) & 15;
                int deg = PATTERN[musicIdx];
                noteFreq = 220f * (float) Math.pow(2, SCALE[deg] / 12f);
                noteEnv = 0.55f;
                if (musicIdx == 0) {
                    bassFreq = 110f * (float) Math.pow(2, (musicIdx % 8 == 0 ? 0 : 0) / 12f);
                    bassEnv = 0.5f;
                }
                if (musicIdx == 8) bassFreq = 130.81f;
            }
            noteEnv *= 0.9993f;
            float music = musicVoice(noteFreq, noteEnv) + bassVoice(bassFreq, bassEnv);
            bassEnv *= 0.99995f;
            s += music * 0.22f * mVol;

            // ---------- ambient wind / water
            float n = rnd.nextFloat() * 2f - 1f;
            windLp += (n - windLp) * 0.02f;
            waterLp += (n - waterLp) * 0.08f;
            tAmbient += stepInc;
            float swell = 0.55f + 0.45f * (float) Math.sin(tAmbient * 0.9f) * (float) Math.sin(tAmbient * 0.31f + 1.3f);
            float amb = windLp * 0.55f * swell + waterLp * 0.08f * swell;
            s += amb * 0.55f * sVol;

            // ---------- rain
            if (rainAmt > 0.001f) {
                rainLp += (n - rainLp) * 0.35f;
                s += rainLp * 0.35f * rainAmt * sVol;
            }

            // ---------- birds (only when not raining heavily)
            if (rainAmt < 0.5f) {
                nextBird -= stepInc;
                if (nextBird <= 0f) {
                    nextBird = 5f + rnd.nextFloat() * 9f;
                    birdDur = 0.18f + rnd.nextFloat() * 0.25f;
                    birdT = birdDur;
                    birdFreq = 2200f + rnd.nextFloat() * 1800f;
                }
                if (birdT > 0f) {
                    birdT -= stepInc;
                    float u = 1f - birdT / birdDur;
                    float f = birdFreq + (float) Math.sin(u * 22f) * 500f + u * 400f;
                    birdPh += f / RATE * 6.2832f;
                    float e = (float) Math.sin(Math.PI * u);
                    s += (float) Math.sin(birdPh) * e * 0.11f * mVol;
                }
            }

            // ---------- sfx voices
            for (Voice v : voices) {
                if (!v.active) continue;
                s += voiceSample(v, stepInc) * sVol;
            }

            if (s > 1f) s = 1f;
            if (s < -1f) s = -1f;
            out[i] = (short) (s * 30000f);
        }
        }
    }

    // Separate accumulators for the music voices.
    private float notePhase = 0f, bassPhase = 0f;

    private float musicVoice(float freq, float env) {
        notePhase += freq / RATE * 6.2832f;
        if (notePhase > 6.2832f * 64) notePhase -= 6.2832f * 64;
        float s = (float) Math.sin(notePhase) + 0.35f * (float) Math.sin(notePhase * 2f);
        return s * env * 0.35f;
    }

    private float bassVoice(float freq, float env) {
        bassPhase += freq / RATE * 6.2832f;
        return (float) Math.sin(bassPhase) * env * 0.45f;
    }

    private float voiceSample(Voice v, float dt) {
        v.t += dt;
        if (v.t >= v.dur) { v.active = false; return 0f; }
        float u = v.t / v.dur;
        float n = rnd.nextFloat() * 2f - 1f;
        v.ph += dt * 6.2832f;
        switch (v.type) {
            case SFX_CLICK:
                return (float) Math.sin(v.ph * 1400f) * (1f - u) * 0.22f;
            case SFX_CAST: {
                v.lp += (n - v.lp) * (0.06f + 0.4f * u);
                return v.lp * (float) Math.sin(Math.PI * u) * 0.8f;
            }
            case SFX_SPLASH: {
                v.lp += (n - v.lp) * 0.3f;
                float e = (float) Math.exp(-u * 4.5f);
                return (v.lp * 0.9f + (float) Math.sin(v.ph * (180f - 90f * u)) * 0.25f) * e * 0.85f;
            }
            case SFX_NIBBLE: {
                float e = (float) Math.exp(-u * 6f);
                return (float) Math.sin(v.ph * (500f - 300f * u)) * e * 0.5f;
            }
            case SFX_BITE: {
                v.lp += (n - v.lp) * 0.35f;
                float e = (float) Math.exp(-u * 5f);
                float plop = (float) Math.sin(v.ph * (420f - 360f * Math.min(1f, u * 2f))) * (float) Math.exp(-u * 9f);
                return (plop * 0.8f + v.lp * 0.55f) * Math.max(e, 0.15f) * 0.9f;
            }
            case SFX_HOOK: {
                float e = (float) Math.exp(-u * 6f);
                return ((float) Math.sin(v.ph * (700f + 500f * u)) * 0.5f + n * 0.2f) * e * 0.7f;
            }
            case SFX_DASH: {
                v.lp += (n - v.lp) * 0.12f;
                return (v.lp * 0.8f + (float) Math.sin(v.ph * (120f + 160f * u)) * 0.35f) * (float) Math.sin(Math.PI * u) * 0.8f;
            }
            case SFX_REEL:
                return (n * 0.5f + (float) Math.sin(v.ph * 900f) * 0.5f) * (1f - u) * 0.35f;
            case SFX_CATCH: {
                // rising three-note chime
                int note = (int) (u * 3f);
                float nf = note == 0 ? 523.25f : note == 1 ? 659.25f : 783.99f;
                float local = (u * 3f) - note;
                float e = (float) Math.exp(-local * 2.5f) * Math.min(1f, local * 30f + 0.2f);
                return ((float) Math.sin(v.ph * nf) + 0.3f * (float) Math.sin(v.ph * nf * 2f)) * e * 0.5f;
            }
            case SFX_LOST: {
                float f = 420f - 260f * u;
                return ((float) Math.sin(v.ph * f) * 0.5f + n * 0.08f) * (1f - u) * 0.42f;
            }
            case SFX_BREAK: {
                float e = (float) Math.exp(-u * 14f);
                return (n * 0.9f + (float) Math.sin(v.ph * 180f) * 0.4f) * e * 0.9f;
            }
            case SFX_BUY: {
                float nf = u < 0.5f ? 659.25f : 880f;
                float e = (float) Math.exp(-u * 4f);
                return ((float) Math.sin(v.ph * nf) * 0.5f + 0.2f * (float) Math.sin(v.ph * nf * 2f)) * e * 0.5f;
            }
            default:
                return 0f;
        }
    }
}
