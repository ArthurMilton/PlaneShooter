package com.planeshooter.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Build;
import android.os.Vibrator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Random;

/**
 * 音效管理器:运行时用代码合成 8-bit 风格音效(PCM -> WAV -> SoundPool),
 * 不依赖任何音频素材文件。
 */
public final class SoundManager {

    public static final int SHOOT = 0;
    public static final int EXPLODE = 1;
    public static final int HIT = 2;
    public static final int POWERUP = 3;
    public static final int BOMB = 4;
    public static final int GAMEOVER = 5;
    public static final int CLICK = 6;
    public static final int WARNING = 7;
    public static final int COIN = 8;
    public static final int MISSILE = 9;
    private static final int COUNT = 10;

    private static final int SAMPLE_RATE = 22050;

    private static SoundManager instance;

    private SoundPool pool;
    private final int[] ids = new int[COUNT];
    private boolean ready = false;
    private Context app;

    // 背景音乐(独立 SoundPool 循环播放)
    private SoundPool musicPool;
    private int musicId;
    private int musicStream;
    private boolean musicReady = false;
    private boolean musicWanted = false;

    private SoundManager() {
    }

    public static synchronized SoundManager get(Context c) {
        if (instance == null) {
            instance = new SoundManager();
            instance.init(c.getApplicationContext());
        }
        return instance;
    }

    private void init(final Context c) {
        app = c;
        if (Build.VERSION.SDK_INT >= 21) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            pool = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build();
        } else {
            pool = new SoundPool(8, AudioManager.STREAM_MUSIC, 0);
        }
        // 合成较耗时,放到后台线程
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    generateAll(c);
                    ready = true;
                } catch (Exception ignored) {
                }
            }
        }, "sound-gen").start();
    }

    private void generateAll(Context c) throws IOException {
        File dir = new File(c.getCacheDir(), "sfx");
        if (!dir.exists()) dir.mkdirs();

        ids[SHOOT] = load(dir, "shoot", tone(880, 220, 70, 0.18, true));
        ids[EXPLODE] = load(dir, "explode", noise(320, 0.55, 6));
        ids[HIT] = load(dir, "hit", noise(90, 0.4, 18));
        ids[POWERUP] = load(dir, "powerup", concat(
                tone(523, 523, 70, 0.3, false),
                tone(659, 659, 70, 0.3, false),
                tone(784, 784, 70, 0.3, false),
                tone(1046, 1046, 110, 0.3, false)));
        ids[BOMB] = load(dir, "bomb", mix(noise(600, 0.5, 3), tone(120, 40, 600, 0.5, false)));
        ids[GAMEOVER] = load(dir, "gameover", concat(
                tone(440, 440, 180, 0.32, false),
                tone(349, 349, 180, 0.32, false),
                tone(294, 294, 180, 0.32, false),
                tone(220, 110, 500, 0.34, false)));
        ids[CLICK] = load(dir, "click", tap());
        ids[WARNING] = load(dir, "warning", concat(
                tone(700, 500, 160, 0.35, true),
                silence(60),
                tone(700, 500, 160, 0.35, true)));
        ids[COIN] = load(dir, "coin", concat(
                tone(1318, 1318, 45, 0.22, true),
                tone(1760, 1760, 90, 0.22, true)));
        ids[MISSILE] = load(dir, "missile", noiseSweep(220, 0.18, 400, 1400));

        // 背景音乐
        File mf = new File(dir, "bgm.wav");
        writeWav(mf, renderMusic());
        if (Build.VERSION.SDK_INT >= 21) {
            AudioAttributes ma = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            musicPool = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(ma).build();
        } else {
            musicPool = new SoundPool(1, AudioManager.STREAM_MUSIC, 0);
        }
        musicPool.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
            @Override
            public void onLoadComplete(SoundPool sp, int sampleId, int status) {
                if (status == 0) {
                    musicReady = true;
                    if (musicWanted) startMusic();
                }
            }
        });
        musicId = musicPool.load(mf.getAbsolutePath(), 1);
    }

    /** 开始循环播放背景音乐(受"音乐"开关控制)。 */
    public synchronized void startMusic() {
        musicWanted = true;
        if (!musicReady || musicPool == null) return;
        if (!Prefs.isMusicOn(app)) return;
        if (musicStream != 0) return;
        musicStream = musicPool.play(musicId, 0.32f, 0.32f, 1, -1, 1f);
    }

    public synchronized void stopMusic() {
        musicWanted = false;
        if (musicPool != null && musicStream != 0) {
            musicPool.stop(musicStream);
            musicStream = 0;
        }
    }

    private int load(File dir, String name, short[] pcm) throws IOException {
        File f = new File(dir, name + ".wav");
        writeWav(f, pcm);
        return pool.load(f.getAbsolutePath(), 1);
    }

    /** 播放音效(受设置开关控制)。 */
    public void play(int sound) {
        play(sound, 1f);
    }

    public void play(int sound, float volume) {
        if (!ready || pool == null) return;
        if (!Prefs.isSoundOn(app)) return;
        int id = ids[sound];
        if (id != 0) pool.play(id, volume, volume, 1, 0, 1f);
    }

    /** 震动(受设置开关控制)。 */
    @SuppressWarnings("deprecation")
    public void vibrate(long ms) {
        if (!Prefs.isVibrateOn(app)) return;
        try {
            Vibrator v = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(ms);
        } catch (Exception ignored) {
        }
    }

    // ---------------- PCM 合成 ----------------

    /** 扫频音:freq0 -> freq1,时长 ms,square=true 为方波(8-bit 味)。 */
    private static short[] tone(double freq0, double freq1, int ms, double vol, boolean square) {
        int n = SAMPLE_RATE * ms / 1000;
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double f = freq0 + (freq1 - freq0) * t;
            phase += 2 * Math.PI * f / SAMPLE_RATE;
            double s = Math.sin(phase);
            if (square) s = s >= 0 ? 1 : -1;
            double env = 1.0 - t;                  // 线性衰减
            env *= Math.min(1.0, i / (SAMPLE_RATE * 0.003)); // 3ms 起音防爆音
            out[i] = (short) (s * env * vol * 32767);
        }
        return out;
    }

    /**
     * 按钮声:清脆的一声“嗒”。用正弦波加一点泛音,而不是方波(方波的高频刺耳);
     * 2.5ms 圆滑起音,音高从 1200Hz 滑到 840Hz,自然衰减到 0。
     */
    private static short[] tap() {
        int n = SAMPLE_RATE * 75 / 1000;
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double s = (double) i / SAMPLE_RATE, t = (double) i / n;
            phase += 2 * Math.PI * (840 + 360 * Math.exp(-s / 0.009)) / SAMPLE_RATE;
            double bright = Math.exp(-s / 0.008);      // 泛音只在开头出现,让起音清楚
            double wave = Math.sin(phase) + bright * (0.35 * Math.sin(2 * phase) + 0.06 * Math.sin(3 * phase));
            double env = Math.exp(-s / 0.015);
            if (s < 0.0025) env *= 0.5 - 0.5 * Math.cos(Math.PI * s / 0.0025);
            if (t > 0.8) env *= 0.5 + 0.5 * Math.cos(Math.PI * (t - 0.8) / 0.2);
            out[i] = (short) (wave * env * 0.34 * 32767);
        }
        return out;
    }

    /** 噪声爆炸:时长 ms,decay 越大衰减越快。 */
    private static short[] noise(int ms, double vol, double decay) {
        int n = SAMPLE_RATE * ms / 1000;
        short[] out = new short[n];
        Random r = new Random(42);
        double low = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double s = r.nextDouble() * 2 - 1;
            low = low * 0.82 + s * 0.18;           // 低通让爆炸更闷更有量感
            double env = Math.exp(-decay * t);
            out[i] = (short) (low * env * vol * 32767);
        }
        return out;
    }

    private static short[] silence(int ms) {
        return new short[SAMPLE_RATE * ms / 1000];
    }

    /** 噪声扫频(导弹发射 whoosh)。 */
    private static short[] noiseSweep(int ms, double vol, double f0, double f1) {
        int n = SAMPLE_RATE * ms / 1000;
        short[] out = new short[n];
        Random r = new Random(7);
        double low = 0, phase = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double s = r.nextDouble() * 2 - 1;
            low = low * 0.7 + s * 0.3;
            double f = f0 + (f1 - f0) * t;
            phase += 2 * Math.PI * f / SAMPLE_RATE;
            double mixv = low * 0.6 + Math.sin(phase) * 0.4;
            double env = Math.sin(Math.PI * t); // 起伏包络
            out[i] = (short) (mixv * env * vol * 32767);
        }
        return out;
    }

    // ---------------- 背景音乐合成 ----------------

    private static double midi(double m) {
        return 440.0 * Math.pow(2, (m - 69) / 12.0);
    }

    /**
     * 合成 8 小节循环 BGM(A 小调 Am-F-C-G,贝斯 + 琶音 + 鼓点),
     * 约 17 秒,SoundPool 无缝循环。
     */
    private static short[] renderMusic() {
        int bpm = 112;
        int spb = (int) Math.round(SAMPLE_RATE * 60.0 / bpm);  // 每拍采样数
        int beatsPerBar = 4, bars = 8;
        int total = spb * beatsPerBar * bars;
        double[] mix = new double[total];

        // 和弦根音(MIDI):Am F C G x2
        int[] roots = {45, 41, 36, 43, 45, 41, 36, 43};
        // 琶音音程(相对根音 +1 八度)
        int[][] arps = {
                {0, 3, 7, 12}, {0, 4, 7, 12}, {0, 4, 7, 12}, {0, 4, 7, 12},
                {0, 3, 7, 12}, {0, 4, 7, 12}, {0, 4, 7, 16}, {0, 4, 7, 14},
        };

        for (int bar = 0; bar < bars; bar++) {
            int barStart = bar * beatsPerBar * spb;
            int root = roots[bar];
            for (int beat = 0; beat < beatsPerBar; beat++) {
                int bs = barStart + beat * spb;
                // 贝斯:根音/五度交替,三角波
                double bf = midi(root + (beat % 2 == 0 ? 0 : 7));
                addNote(mix, bs, (int) (spb * 0.92), bf, 0.16, 1);
                // 鼓:1、3 拍低音鼓
                if (beat % 2 == 0) addKick(mix, bs);
                // 琶音:每拍 2 个八分音符
                for (int half = 0; half < 2; half++) {
                    int idx = beat * 2 + half;
                    double af = midi(root + 12 + arps[bar][idx % 4]);
                    addNote(mix, bs + half * spb / 2, (int) (spb * 0.42), af, 0.085, 1);
                }
            }
        }

        short[] out = new short[total];
        for (int i = 0; i < total; i++) {
            double v = mix[i];
            if (v > 1) v = 1;
            if (v < -1) v = -1;
            out[i] = (short) (v * 32767);
        }
        return out;
    }

    /** waveform: 0 方波 1 三角波。 */
    private static void addNote(double[] mix, int start, int dur, double freq, double vol, int waveform) {
        double phase = 0;
        for (int i = 0; i < dur && start + i < mix.length; i++) {
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            double s;
            if (waveform == 0) {
                s = Math.sin(phase) >= 0 ? 1 : -1;
            } else {
                s = 2 / Math.PI * Math.asin(Math.sin(phase)); // 三角波
            }
            double t = (double) i / dur;
            double env = Math.min(1, i / (SAMPLE_RATE * 0.004)) * (1 - t * 0.85);
            mix[start + i] += s * env * vol;
        }
    }

    private static void addKick(double[] mix, int start) {
        int dur = SAMPLE_RATE * 110 / 1000;
        double phase = 0;
        for (int i = 0; i < dur && start + i < mix.length; i++) {
            double t = (double) i / dur;
            double f = 95 - 55 * t;
            phase += 2 * Math.PI * f / SAMPLE_RATE;
            double env = Math.exp(-7 * t);
            mix[start + i] += Math.sin(phase) * env * 0.30;
        }
    }

    private static short[] concat(short[]... parts) {
        int n = 0;
        for (short[] p : parts) n += p.length;
        short[] out = new short[n];
        int off = 0;
        for (short[] p : parts) {
            System.arraycopy(p, 0, out, off, p.length);
            off += p.length;
        }
        return out;
    }

    private static short[] mix(short[] a, short[] b) {
        int n = Math.max(a.length, b.length);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            int v = (i < a.length ? a[i] : 0) + (i < b.length ? b[i] : 0);
            if (v > 32767) v = 32767;
            if (v < -32768) v = -32768;
            out[i] = (short) v;
        }
        return out;
    }

    /** 16-bit 单声道 WAV。 */
    private static void writeWav(File f, short[] pcm) throws IOException {
        OutputStream os = new FileOutputStream(f);
        try {
            int dataLen = pcm.length * 2;
            byte[] h = new byte[44];
            writeAscii(h, 0, "RIFF");
            writeIntLE(h, 4, 36 + dataLen);
            writeAscii(h, 8, "WAVE");
            writeAscii(h, 12, "fmt ");
            writeIntLE(h, 16, 16);
            writeShortLE(h, 20, 1);                 // PCM
            writeShortLE(h, 22, 1);                 // mono
            writeIntLE(h, 24, SAMPLE_RATE);
            writeIntLE(h, 28, SAMPLE_RATE * 2);     // byte rate
            writeShortLE(h, 32, 2);                 // block align
            writeShortLE(h, 34, 16);                // bits
            writeAscii(h, 36, "data");
            writeIntLE(h, 40, dataLen);
            os.write(h);

            byte[] buf = new byte[dataLen];
            for (int i = 0; i < pcm.length; i++) {
                buf[i * 2] = (byte) (pcm[i] & 0xFF);
                buf[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
            }
            os.write(buf);
        } finally {
            os.close();
        }
    }

    private static void writeAscii(byte[] b, int off, String s) {
        for (int i = 0; i < s.length(); i++) b[off + i] = (byte) s.charAt(i);
    }

    private static void writeIntLE(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
        b[off + 2] = (byte) ((v >> 16) & 0xFF);
        b[off + 3] = (byte) ((v >> 24) & 0xFF);
    }

    private static void writeShortLE(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
    }
}
