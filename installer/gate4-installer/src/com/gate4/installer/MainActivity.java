package com.gate4.installer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Gate4 Installer: a root-powered kexec launcher for the Quest 3 r73
 * driver-handoff target, with preflight checks, payload integrity checks,
 * human-readable failure explanations and a persistent log/report.
 *
 * The app does not itself embed an exploit. It requires an existing root
 * provider: KernelSU (su in PATH) or Cleanroot's /data/local/tmp/su.
 */
public class MainActivity extends Activity {
    private static final String TAG = "Gate4Installer";
    private static final String PAYLOAD_LABEL = "earlystorage";
    private static final String VERSION = "2.4 (2027-01-02; " + PAYLOAD_LABEL + " / plan v7)";
    private static final String DEST = "/data/local/tmp/q3a";
    private static final String PREFS = "gate4_installer";

    private static final String[] NAMES = new String[]{
            "Image.el1",
            "initrd.cpio.gz",
            "runtime-android.dtb",
            "quest-el1",
            "quest_el1_kexec.ko",
            "plan-android-device-v7.sh",
            "android-go3.sh",
            "pre-dsp.sh",
            "pre-wlan.sh",
            "property_set_ctx",
            "write_uh8"
    };
    private static final long[] SIZES = new long[]{
            34945536L, 30776883L, 697994L, 851848L, 2674424L,
            4197L, 3158L, 1092L, 360L, 710680L, 706360L
    };
    private static final String[] SHA256 = new String[]{
            "01577c07426ba9273c353810694f8a27066375d40545ec0db667a7f5edb31fa6",
            "c8e4d7d367e3303c971d2a1c9353e6fe4e0a0db09a0b2a1faf763b8fbfa14186",
            "ff68c91541d26a8973a97237b65d517e5772b3a701d0de58560bc6e52bdd117f",
            "53f183bc609abc7087711e5a8fe9b9d46d031dfb44439c46b90ae25e355b0392",
            "4ad40b61b9972b82827326ee5a5198e342d55be9a7d215b1fc88bd40cc25776e",
            "06fbca6eb641fa8df240845cf3ea53b9aef0d5414e1b45cab5be08654e5852ae",
            "1bc5855159f0c5cc56e6ca817c9154a296df82d11c8fd8eb724d336043b48c2d",
            "765150f15fad1f3b94127e649a4e10509e408b9afcf42574947c039340a6b1ad",
            "e0b8bed8d76e839b7160205ab111ff8a930cad1b148af2fdf6cbf91fd9b7bd13",
            "30a0f6164251adeb141e7f36cf9dd8efbffa1250603f586663a91ecec065efbd",
            "b193bf842c91124a8e4c4fd34e3223aa8418233b8d5eb707161004d326b2e5ab"
    };
    private static final boolean[] EXECUTABLE = new boolean[]{
            false, false, false, true, false, true, true, true, true, true, true
    };
    private static final long PAYLOAD_TOTAL = 71372532L;

    private static final String INSMOD_CMD =
            "insmod " + DEST + "/quest_el1_kexec.ko allow_tee=1 stop_remoteprocs=pas " +
                    "trace_path=" + DEST + "/exec.trace skip_storage_shutdown=1 " +
                    "sdam_node=/soc/qcom,spmi@c42d000/qcom,pmk8550@0/sdam@7100 sdam_offset=0x6d";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Object logLock = new Object();
    private final StringBuilder logBuf = new StringBuilder();

    private TextView tvStatus;
    private TextView tvChecks;
    private TextView tvLog;
    private Button btnCheck;
    private Button btnInstall;
    private Button btnReport;
    private Button btnShare;
    private File logFile;
    private SharedPreferences prefs;

    private volatile boolean working = false;
    private volatile CheckState current = new CheckState();

    /** Preflight snapshot. */
    static class CheckState {
        String kernel = "";
        String bootId = "";
        String uptime = "";
        String device = "";
        String product = "";
        String fingerprint = "";
        String release = "";
        int sdk = 0;
        boolean eureka = false;
        boolean buildOk = false;
        boolean stock = false;
        boolean target = false;

        boolean rootChecked = false;
        boolean rootOk = false;
        String rootHow = "";
        String rootProbe = "";

        boolean payloadOk = false;
        String payloadDetail = "";
        boolean spaceOk = false;
        long freeBytes = 0;
        boolean batteryOk = true;
        int battery = -1;
        boolean charging = false;

        boolean installable() {
            return stock && eureka && buildOk && rootOk && payloadOk && spaceOk && batteryOk && !target;
        }

        String blockReason() {
            StringBuilder b = new StringBuilder();
            if (!eureka) b.append("• Устройство не Quest 3 (нужен eureka).\n");
            if (!buildOk) b.append("• Неподходящая сборка Android (нужен Android 14, oculus/eureka).\n");
            if (target) b.append("• Target уже активен (ядро va48-H2O). Установка не требуется; обычный reboot вернёт сток.\n");
            if (!stock && !target) b.append("• Ядро не опознано как стоковое 5.10.246-gd018cc32fc4f.\n");
            if (!rootChecked) b.append("• Root ещё не проверялся — нажмите «Проверить всё».\n");
            else if (!rootOk) b.append("• Нет root-доступа (su / Cleanroot).\n");
            if (!payloadOk) b.append("• Payload не прошёл проверку SHA-256: ").append(payloadDetail).append("\n");
            if (!spaceOk) b.append("• Недостаточно места на /data (свободно ").append(freeBytes / (1024 * 1024)).append(" МБ).\n");
            if (!batteryOk) b.append("• Батарея ниже 20%. Подключите питание или зарядите шлем.\n");
            return b.toString();
        }
    }

    private static String fmt(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(ms));
    }

    private static String shortTime() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }

    private static String readText(String path, int cap) {
        try (FileInputStream fis = new FileInputStream(path)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = fis.read(b)) > 0 && bos.size() < cap) {
                bos.write(b, 0, Math.min(n, cap - bos.size()));
            }
            return new String(bos.toByteArray(), "UTF-8").trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String tail(String s, int max) {
        if (s == null) return "";
        s = s.trim();
        return s.length() <= max ? s : "…" + s.substring(s.length() - max);
    }

    private static String firstToken(String s) {
        if (s == null) return "";
        String t = s.trim();
        int i = 0;
        while (i < t.length() && !Character.isWhitespace(t.charAt(i))) i++;
        return t.substring(0, i).toLowerCase(Locale.US);
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }

    private static int dp(Context c, int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** Reads a payload member straight from our own APK zip (AssetManager indexing is unreliable with this manual build). */
    private InputStream openPayload(String name) throws IOException {
        ZipFile zf = new ZipFile(getApplicationInfo().sourceDir);
        ZipEntry ze = zf.getEntry("assets/payload/" + name);
        if (ze == null) ze = zf.getEntry("assets/payload\\" + name); // aapt2 on Windows stored backslash separators
        if (ze == null) {
            StringBuilder dn = new StringBuilder();
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            int cnt = 0;
            while (en.hasMoreElements() && cnt < 8) { dn.append(en.nextElement().getName()).append(','); cnt++; }
            int zs = zf.size();
            zf.close();
            throw new FileNotFoundException("assets/payload/" + name + " (src=" + getApplicationInfo().sourceDir + ", zipEntries=" + zs + ", first=" + dn + ")");
        }
        final ZipFile closeMe = zf;
        return new FilterInputStream(zf.getInputStream(ze)) {
            @Override
            public void close() throws IOException {
                try { super.close(); } finally { closeMe.close(); }
            }
        };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i(TAG, "onCreate " + VERSION);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        logFile = new File(getFilesDir(), "gate4-installer.log");
        loadOldLog();
        buildUi();
        appendLog("=== Gate4 Installer " + VERSION + " запущен ===");
        appendLog("Устройство: " + Build.DEVICE + " / " + Build.PRODUCT + " / Android " + Build.VERSION.RELEASE + " (sdk " + Build.VERSION.SDK_INT + ")");
        appendLog("Ядро: " + System.getProperty("os.version", "?"));
        checkPreviousLaunch();
        runChecks(false);
    }

    private void loadOldLog() {
        if (logFile == null || !logFile.exists()) return;
        String old = "";
        try (FileInputStream fis = new FileInputStream(logFile)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = fis.read(b)) > 0 && bos.size() < 250000) bos.write(b, 0, n);
            old = new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable ignored) {
        }
        if (old.length() > 0) {
            synchronized (logLock) {
                logBuf.append("--- предыдущий журнал ---\n").append(old);
                if (logBuf.length() > 300000) logBuf.delete(0, logBuf.length() - 250000);
            }
        }
    }

    private void checkPreviousLaunch() {
        String prevBoot = prefs.getString("last_launch_boot", "");
        String prevKernel = prefs.getString("last_launch_kernel", "");
        long prevMs = prefs.getLong("last_launch_ms", 0L);
        if (prevBoot.isEmpty()) return;
        String nowBoot = readText("/proc/sys/kernel/random/boot_id", 128);
        String nowKernel = System.getProperty("os.version", "?");
        if (!nowBoot.isEmpty() && !nowBoot.equals(prevBoot)) {
            String msg = "Прошлый запуск " + fmt(prevMs) + ": boot_id изменился (" + prevBoot + " -> " + nowBoot + "). Текущее ядро: " + nowKernel;
            appendLog(msg);
            if (nowKernel.contains("va48-H2O")) appendLog("Похоже, target успешно запущен.");
            prefs.edit().remove("last_launch_boot").apply();
        } else {
            appendLog("Последний запуск " + fmt(prevMs) + " был в этом же boot (kernel=" + prevKernel + ").");
        }
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(Color.rgb(245, 247, 250));

        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(this, 18), dp(this, 18), dp(this, 18), dp(this, 24));

        TextView title = new TextView(this);
        title.setText("Gate4 Installer — Quest 3 kernel handoff");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.rgb(20, 30, 50));
        ll.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Gate4 Installer " + VERSION + " • /data/local/tmp/q3a");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(Color.rgb(90, 100, 110));
        subtitle.setPadding(0, dp(this, 2), 0, dp(this, 10));
        ll.addView(subtitle);

        TextView warn = new TextView(this);
        warn.setText("Экспериментальная процедура. Обычная перезагрузка возвращает сток. Ничего не пишется в разделы. Не отключайте питание во время установки.");
        warn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        warn.setTextColor(Color.rgb(120, 70, 0));
        warn.setBackgroundColor(Color.rgb(255, 243, 205));
        warn.setPadding(dp(this, 8), dp(this, 6), dp(this, 8), dp(this, 8));
        ll.addView(warn);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvStatus.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatus.setPadding(0, dp(this, 12), 0, dp(this, 4));
        ll.addView(tvStatus);

        tvChecks = new TextView(this);
        tvChecks.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvChecks.setTypeface(Typeface.MONOSPACE);
        tvChecks.setTextColor(Color.rgb(25, 35, 45));
        tvChecks.setLineSpacing(2f, 1.0f);
        ll.addView(tvChecks);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(this, 10), 0, 0);
        btnCheck = new Button(this);
        btnCheck.setText("Проверить всё");
        btnCheck.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runChecks(true);
            }
        });
        row1.addView(btnCheck, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnInstall = new Button(this);
        btnInstall.setText("Установить target");
        btnInstall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askInstall();
            }
        });
        row1.addView(btnInstall, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ll.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        btnReport = new Button(this);
        btnReport.setText("Сохранить отчёт");
        btnReport.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveReport();
            }
        });
        row2.addView(btnReport, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnShare = new Button(this);
        btnShare.setText("Поделиться");
        btnShare.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareReport();
            }
        });
        row2.addView(btnShare, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ll.addView(row2);

        TextView logTitle = new TextView(this);
        logTitle.setText("Журнал:");
        logTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        logTitle.setTypeface(Typeface.DEFAULT_BOLD);
        logTitle.setPadding(0, dp(this, 14), 0, dp(this, 4));
        ll.addView(logTitle);

        tvLog = new TextView(this);
        tvLog.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvLog.setTypeface(Typeface.MONOSPACE);
        tvLog.setTextColor(Color.rgb(20, 20, 20));
        tvLog.setBackgroundColor(Color.rgb(232, 236, 240));
        tvLog.setPadding(dp(this, 6), dp(this, 6), dp(this, 6), dp(this, 6));
        tvLog.setTextIsSelectable(true);
        tvLog.setHorizontallyScrolling(true);
        tvLog.setGravity(Gravity.START);
        ll.addView(tvLog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(this, 360)));

        sv.addView(ll);
        setContentView(sv);
        synchronized (logLock) {
            tvLog.setText(tail(logBuf.toString(), 100000));
        }
    }

    private void appendLog(String s) {
        final String line = "[" + shortTime() + "] " + s;
        synchronized (logLock) {
            logBuf.append(line).append('\n');
            if (logBuf.length() > 260000) logBuf.delete(0, logBuf.length() - 220000);
            try (FileOutputStream fos = new FileOutputStream(logFile, true)) {
                fos.write(line.getBytes("UTF-8"));
                fos.write('\n');
            } catch (Throwable ignored) {
            }
        }
        Log.i(TAG, s.length() > 500 ? s.substring(0, 500) : s);
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (tvLog != null) {
                    synchronized (logLock) {
                        tvLog.setText(tail(logBuf.toString(), 100000));
                    }
                }
            }
        });
    }

    private void appendLogBlock(String title, String body) {
        appendLog("--- " + title + " ---");
        if (body == null) return;
        String[] lines = body.replace("\r", "").split("\n");
        int shown = 0;
        for (String l : lines) {
            if (l.length() == 0) continue;
            appendLog("  " + l);
            shown++;
            if (shown >= 60) {
                appendLog("  … (см. полный вывод в отчёте)");
                break;
            }
        }
    }

    private void setWorking(final boolean w, final String status) {
        working = w;
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (tvStatus != null && status != null) tvStatus.setText(status);
                updateButtons();
            }
        });
    }

    private void updateButtons() {
        boolean ok = current.installable() && !working;
        btnInstall.setEnabled(ok);
        btnInstall.setAlpha(ok ? 1f : 0.45f);
        btnCheck.setEnabled(!working);
        btnReport.setEnabled(!working);
        btnShare.setEnabled(!working);
    }

    private CheckState computeChecks(boolean doRoot) {
        CheckState cs = new CheckState();
        cs.kernel = System.getProperty("os.version", "?");
        cs.bootId = readText("/proc/sys/kernel/random/boot_id", 128);
        cs.uptime = readText("/proc/uptime", 128);
        cs.device = Build.DEVICE;
        cs.product = Build.PRODUCT;
        cs.fingerprint = Build.FINGERPRINT;
        cs.release = Build.VERSION.RELEASE;
        cs.sdk = Build.VERSION.SDK_INT;

        cs.eureka = "eureka".equals(Build.DEVICE) || "eureka".equals(Build.PRODUCT);
        cs.buildOk = Build.VERSION.SDK_INT == 34 && Build.FINGERPRINT.contains("oculus/eureka/eureka:14/");
        cs.stock = cs.kernel.contains("5.10.246-gd018cc32fc4f");
        cs.target = cs.kernel.contains("5.10.246-va48-H2O");

        if (doRoot) {
            RootShell.discover();
            cs.rootChecked = true;
            cs.rootOk = RootShell.hasRoot() && RootShell.probeLog() != null && RootShell.probeLog().contains("uid=0");
            cs.rootHow = RootShell.description();
            cs.rootProbe = RootShell.probeLog();
        }

        long found = 0;
        int bad = 0;
        StringBuilder pd = new StringBuilder();
        for (int i = 0; i < NAMES.length; i++) {
            try (InputStream in = openPayload(NAMES[i])) {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] buf = new byte[64 * 1024];
                int n;
                long size = 0;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                    size += n;
                }
                String h = hex(md.digest());
                if (size == SIZES[i] && h.equalsIgnoreCase(SHA256[i])) {
                    found++;
                } else {
                    bad++;
                    if (pd.length() < 800) pd.append(NAMES[i]).append("=BAD(").append(size).append(", ").append(h.substring(0, 12)).append("…) ");
                }
            } catch (Throwable t) {
                bad++;
                if (pd.length() < 800) pd.append(NAMES[i]).append("=").append(t.toString()).append(" ");
            }
        }
        cs.payloadOk = (bad == 0 && found == NAMES.length);
        cs.payloadDetail = found + "/" + NAMES.length + " ok" + (bad > 0 ? "; " + pd : "");

        try {
            StatFs sf = new StatFs("/data/local/tmp");
            cs.freeBytes = sf.getAvailableBytes();
        } catch (Throwable t) {
            cs.freeBytes = getFilesDir().getUsableSpace();
        }
        cs.spaceOk = cs.freeBytes >= PAYLOAD_TOTAL + 32L * 1024L * 1024L;

        try {
            Intent batt = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batt != null) {
                cs.battery = batt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                cs.charging = batt.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            }
            cs.batteryOk = cs.charging || cs.battery < 0 || cs.battery >= 20;
        } catch (Throwable t) {
            cs.batteryOk = true;
        }
        return cs;
    }

    private void renderState(final CheckState cs) {
        current = cs;
        StringBuilder sb = new StringBuilder();
        sb.append("Устройство: ").append(cs.device).append(" / ").append(cs.product).append(cs.eureka ? "  ✔ eureka" : "  ✘ не eureka").append('\n');
        sb.append("Прошивка: Android ").append(cs.release).append(" SDK ").append(cs.sdk).append(cs.buildOk ? "  ✔ oculus/eureka" : "  ✘").append('\n');
        sb.append("Ядро: ").append(cs.kernel).append('\n');
        if (cs.target) sb.append("        ✔ TARGET va48-H2O (уже активен)\n");
        else if (cs.stock) sb.append("        ✔ СТОК gd018cc32fc4f (поддерживается)\n");
        else sb.append("        ✘ ядро не опознано как сток 5.10.246-gd018cc32fc4f\n");
        sb.append("Root: ");
        if (!cs.rootChecked) sb.append("не проверялся — нажмите «Проверить всё»\n");
        else if (cs.rootOk) sb.append("✔ uid=0 (").append(cs.rootHow).append(")\n");
        else sb.append("✘ недоступен (su / /data/local/tmp/su)\n");
        if (cs.rootChecked && !cs.rootOk && cs.rootProbe.length() > 0) {
            String[] pl = cs.rootProbe.split("\n");
            for (int i = 0; i < Math.min(3, pl.length); i++) sb.append("        ").append(tail(pl[i], 160)).append('\n');
        }
        sb.append("Payload: ").append(cs.payloadOk ? "✔ " : "✘ ").append(cs.payloadDetail).append(" (").append(PAYLOAD_TOTAL / (1024 * 1024)).append(" МБ)\n");
        sb.append("Место: ").append(cs.freeBytes / (1024 * 1024)).append(" МБ свободно").append(cs.spaceOk ? "  ✔" : "  ✘").append('\n');
        sb.append("Батарея: ").append(cs.battery < 0 ? "?" : cs.battery + "%").append(cs.charging ? " (зарядка)" : "").append(cs.batteryOk ? "  ✔" : "  ✘ <20%").append('\n');
        sb.append("boot_id: ").append(cs.bootId).append('\n');
        sb.append("uptime: ").append(cs.uptime).append('\n');
        tvChecks.setText(sb.toString());

        String st;
        int color;
        if (cs.target) {
            st = "TARGET АКТИВЕН — 5.10.246-va48-H2O";
            color = Color.rgb(0, 120, 60);
        } else if (cs.stock) {
            st = "СТОК — готов к установке target";
            color = Color.rgb(20, 70, 160);
        } else {
            st = "НЕИЗВЕСТНОЕ ЯДРО";
            color = Color.rgb(170, 30, 30);
        }
        if (working) st = st + "  •  выполняется…";
        tvStatus.setText(st);
        tvStatus.setTextColor(color);
        updateButtons();
    }

    private void runChecks(final boolean doRoot) {
        if (working) return;
        setWorking(true, "Проверка…");
        appendLog(doRoot ? "=== Проверка (с root) ===" : "=== Автопроверка ===");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final CheckState cs;
                try {
                    cs = computeChecks(doRoot);
                } catch (Throwable t) {
                    appendLog("Ошибка проверки: " + Log.getStackTraceString(t));
                    setWorking(false, "Ошибка проверки");
                    return;
                }
                if (doRoot) {
                    if (!cs.rootOk) appendLogBlock("root probe", cs.rootProbe);
                    appendLog("Root: " + (cs.rootOk ? "OK " + cs.rootHow : "нет доступа"));
                }
                appendLog("payload detail: " + cs.payloadDetail);
                appendLog("Проверка: model=" + cs.eureka + " build=" + cs.buildOk + " stock=" + cs.stock + " target=" + cs.target
                        + " payload=" + cs.payloadOk + " space=" + cs.spaceOk + " battery=" + cs.batteryOk);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        renderState(cs);
                        setWorking(false, null);
                        renderState(cs); // keep status text (setWorking(null) didn't change it)
                    }
                });
            }
        });
    }

    private void askInstall() {
        if (working) return;
        setWorking(true, "Проверка перед установкой…");
        appendLog("=== Проверка перед установкой ===");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final CheckState cs;
                try {
                    cs = computeChecks(true);
                } catch (Throwable t) {
                    appendLog("Ошибка проверки: " + Log.getStackTraceString(t));
                    setWorking(false, "Ошибка проверки");
                    return;
                }
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        renderState(cs);
                        setWorking(false, null);
                        renderState(cs);
                        if (!cs.rootOk) {
                            appendLogBlock("root probe", cs.rootProbe);
                            showDialog("Нет root-доступа",
                                    "Приложение не смогло получить uid=0.\n\nПроверено:\n" + RootShell.probeLog() +
                                            "\n\nЧто делать:\n1) Запустите Cleanroot (на стоке он создаёт /data/local/tmp/su) или дайте root в KernelSU.\n" +
                                            "2) Снова нажмите «Проверить всё».\n\nADB не требуется — всё делает приложение через su.");
                            return;
                        }
                        if (!cs.installable()) {
                            showDialog("Установка невозможна", cs.blockReason());
                            return;
                        }
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Запустить target Android?")
                                .setMessage("Будут перезаписаны файлы в /data/local/tmp/q3a (Image, initrd " + PAYLOAD_LABEL + ", DTB, скрипты), затем insmod + plan/load + kexec.\n\n" +
                                        "Устройство уйдёт в перезагрузку в target. Это займёт 1–3 минуты. Обычный reboot потом вернёт сток.\n\n" +
                                        "boot_id: " + cs.bootId + "\nЯдро: " + cs.kernel + "\n\nПродолжить?")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Установить target", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        startInstall();
                                    }
                                }).show();
                    }
                });
            }
        });
    }

    private void startInstall() {
        if (working) return;
        setWorking(true, "Установка…");
        appendLog("=== INSTALL START ===");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                installBlocking();
            }
        });
    }

    private String readWakefulness() {
        RootShell.Result w = RootShell.run("dumpsys power | grep mWakefulness=", 15000);
        String out = w.output;
        int i = out.indexOf("mWakefulness=");
        if (i < 0) return "unknown";
        int j = i + "mWakefulness=".length();
        int k = j;
        while (k < out.length() && Character.isLetter(out.charAt(k))) k++;
        return out.substring(j, k);
    }

    private boolean ensureScreenAsleepForKexec() {
        String w = readWakefulness();
        appendLog("wakefulness before handoff: " + w);
        if ("Asleep".equals(w)) {
            appendLog("sleep precondition OK");
            return true;
        }
        RootShell.Result pk = RootShell.run("/system/bin/input keyevent 26", 10000);
        appendLog("POWER key rc=" + pk.code + " " + tail(pk.output, 120));
        long t0 = System.currentTimeMillis();
        long deadline = t0 + 20000L;
        String last = w;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            last = readWakefulness();
            if ("Asleep".equals(last)) {
                appendLog("sleep precondition OK, wakefulness=" + last + " after " + (System.currentTimeMillis() - t0) + " ms");
                return true;
            }
        }
        appendLog("sleep precondition FAILED, wakefulness=" + last);
        return false;
    }

    private void installBlocking() {
        try {
            if (!RootShell.hasRoot()) RootShell.discover();
            if (!RootShell.hasRoot()) {
                failInstall("Нет root", "su не найден/не дал uid=0.", RootShell.probeLog());
                return;
            }
            appendLog("Root: " + RootShell.description());

            RootShell.Result mk = RootShell.run("mkdir -p " + DEST, 10000);
            if (!mk.ok()) {
                failInstall("Не удалось создать " + DEST, "mkdir вернул ошибку.", mk.output);
                return;
            }

            for (int i = 0; i < NAMES.length; i++) {
                final String name = NAMES[i];
                appendLog("Копирую " + name + " (" + SIZES[i] + " байт)…");
                File tmp = new File(getFilesDir(), "gate4-" + name);
                try (InputStream in = openPayload(name); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] tmpbuf = new byte[64 * 1024];
                    int tn;
                    while ((tn = in.read(tmpbuf)) > 0) out.write(tmpbuf, 0, tn);
                    out.getFD().sync();
                }
                RootShell.Result cr = RootShell.run("cp -f '" + tmp.getAbsolutePath() + "' '" + DEST + "/" + name + "'", 180000L);
                tmp.delete();
                if (!cr.ok()) {
                    failInstall("Ошибка копирования " + name, "su cp не смог записать файл. Проверьте место и root.", cr.output);
                    return;
                }
                if (EXECUTABLE[i]) {
                    RootShell.Result ch = RootShell.run("chmod 755 '" + DEST + "/" + name + "'", 10000);
                    if (!ch.ok()) {
                        failInstall("chmod " + name, "Не удалось выставить права 755.", ch.output);
                        return;
                    }
                }
                RootShell.Result sh = RootShell.run("sha256sum '" + DEST + "/" + name + "'", 30000);
                String got = firstToken(sh.output);
                if (!sh.ok() || !got.equalsIgnoreCase(SHA256[i])) {
                    failInstall("SHA-256 не совпал: " + name,
                            "Ожидалось " + SHA256[i] + "\nПолучено " + got + "\nФайл скопирован не полностью или повреждён.",
                            sh.output);
                    return;
                }
                appendLog("  SHA256 OK");
            }
            appendLog("Все 11 файлов записаны, SHA256 совпали.");

            RootShell.Result sync = RootShell.run("sync", 30000);
            appendLog("sync rc=" + sync.code);

            appendLog("insmod quest_el1_kexec.ko …");
            RootShell.Result ir = RootShell.run(INSMOD_CMD, 60000);
            appendLog("insmod rc=" + ir.code + " " + tail(ir.output, 500));
            if (!ir.ok()) {
                failInstall("insmod не сработал",
                        "Ядро не приняло quest_el1_kexec.ko.\nЧастые причины: модуль уже был загружен прошлой попыткой (тогда нужен reboot в сток) или несовпадение ядра.\n" +
                                "Текущее ядро: " + System.getProperty("os.version", "?"), ir.output);
                return;
            }

            RootShell.Result rr = RootShell.run("cat /dev/quest_el1 > " + DEST + "/report.txt", 15000);
            appendLog("report.txt rc=" + rr.code);

            appendLog("plan …");
            String planScript = DEST + "/plan-android-device-v7.sh";
            RootShell.Result pl = RootShell.run("sh " + planScript + " plan", 60000);

            if (!pl.ok() && pl.output.contains("overlaps")) {
                String[] alts = new String[]{"0x90000000", "0x92000000", "0x91000000",
                        "0x8e800000", "0x9a400000", "0xc7c00000", "0xdc800000", "0x82800000"};
                for (String addr : alts) {
                    appendLog("plan: initrd overlaps; пробую --initrd-addr " + addr + " …");
                    RootShell.Result sed = RootShell.run(
                            "sed 's/--initrd-addr 0x93000000/--initrd-addr " + addr + "/' '" +
                                    DEST + "/plan-android-device-v7.sh' > '" + DEST + "/plan-try.sh' && chmod 755 '" +
                                    DEST + "/plan-try.sh'", 10000);
                    if (!sed.ok()) { appendLog("sed plan-try rc=" + sed.code + " " + tail(sed.output, 300)); continue; }
                    RootShell.Result tr = RootShell.run("sh " + DEST + "/plan-try.sh plan", 60000);
                    appendLog("plan@" + addr + " rc=" + tr.code + " " + tail(tr.output, 400));
                    pl = tr;
                    if (tr.ok()) { planScript = DEST + "/plan-try.sh"; break; }
                    if (!tr.output.contains("overlaps")) break;
                }
            }
            appendLog("plan rc=" + pl.code + " " + tail(pl.output, 800));
            if (!pl.ok()) {
                failInstall("plan не прошёл", "quest-el1 plan вернул ошибку (ни один из резервных адресов initrd не подошёл). Смотрите вывод.", pl.output);
                return;
            }

            appendLog("load … " + planScript);
            RootShell.Result ld = RootShell.run("sh " + planScript + " load", 60000);
            appendLog("load rc=" + ld.code + " " + tail(ld.output, 800));
            if (!ld.ok()) {
                failInstall("load не прошёл", "quest-el1 load вернул ошибку. Смотрите вывод.", ld.output);
                return;
            }

            RootShell.Result st = RootShell.run(DEST + "/quest-el1 status", 30000);
            appendLogBlock("quest-el1 status", st.output);
            if (!st.ok() || !st.output.contains("loaded=1")) {
                failInstall("Kexec-образ не загружен", "quest-el1 status не показал loaded=1. Загрузка отменена — устройство НЕ переключено.", st.output);
                return;
            }

            if (!ensureScreenAsleepForKexec()) {
                failInstall("Экран не переведён в Asleep",
                        "Kexec отменён: перед handoff требуется mWakefulness=Asleep.\n" +
                                "Экран не заснул за 20 секунд после POWER. Проверьте, что экран не удерживается датчиком/приложением, и повторите.",
                        "");
                return;
            }

            String bootId = readText("/proc/sys/kernel/random/boot_id", 128);
            prefs.edit()
                    .putString("last_launch_boot", bootId)
                    .putString("last_launch_kernel", System.getProperty("os.version", "?"))
                    .putLong("last_launch_ms", System.currentTimeMillis())
                    .apply();

            appendLog("Всё готово. Запускаю android-go3.sh (kexec)…");
            RootShell.Result go = RootShell.run("setsid nohup sh " + DEST + "/android-go3.sh </dev/null >" + DEST + "/android-go3.out 2>&1 & echo GATE4_LAUNCHED", 20000);
            appendLog("go3 rc=" + go.code + " out=" + tail(go.output, 300));
            if (!go.output.contains("GATE4_LAUNCHED")) {
                failInstall("android-go3.sh не запустился", "Фоновая команда не подтвердила запуск.", go.output);
                return;
            }
            appendLog("LAUNCHED. Ядро подменяется; устройство уйдёт в target. Этот экран закроется.");
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setWorking(false, "LAUNCHED — target загружается…");
                    tvStatus.setText("LAUNCHED — target загружается (1–3 мин)…");
                    tvStatus.setTextColor(Color.rgb(0, 120, 60));
                    showDialog("Запущено",
                            "kexec запущен. Устройство уйдёт в перезагрузку в target Android на 1–3 минуты.\n\n" +
                                    "После загрузки проверьте: Настройки / Cleanroot должны показать ядро 5.10.246-va48-H2O.\n\n" +
                                    "Обычный reboot возвращает сток. Журнал сохранён в приложении.");
                }
            });
        } catch (Throwable t) {
            appendLog("EXCEPTION: " + Log.getStackTraceString(t));
            failInstall("Исключение", "Непредвиденная ошибка во время установки: " + t, "");
        }
    }

    private void failInstall(final String stage, final String explanation, final String raw) {
        appendLog("!!! FAIL [" + stage + "] " + explanation);
        if (raw != null && raw.trim().length() > 0) appendLogBlock("raw output", raw);
        ui.post(new Runnable() {
            @Override
            public void run() {
                setWorking(false, null);
                renderState(current);
                String msg = stage + "\n\n" + explanation;
                if (raw != null && raw.trim().length() > 0) msg += "\n\nВывод:\n" + tail(raw, 1200);
                msg += "\n\nЕсли не помогло — нажмите «Сохранить отчёт» и покажите его разработчику.";
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Ошибка установки")
                        .setMessage(msg)
                        .setPositiveButton("Понятно", null).show();
            }
        });
    }

    private void showDialog(String title, String msg) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private String buildReportText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Gate4 Installer report\n");
        sb.append("time: ").append(fmt(System.currentTimeMillis())).append('\n');
        sb.append("app: ").append(VERSION).append('\n');
        sb.append("device: ").append(Build.DEVICE).append(" product=").append(Build.PRODUCT).append(" model=").append(Build.MODEL).append('\n');
        sb.append("android: ").append(Build.VERSION.RELEASE).append(" sdk=").append(Build.VERSION.SDK_INT).append('\n');
        sb.append("fingerprint: ").append(Build.FINGERPRINT).append('\n');
        sb.append("kernel: ").append(System.getProperty("os.version", "?")).append('\n');
        sb.append("boot_id: ").append(readText("/proc/sys/kernel/random/boot_id", 128)).append('\n');
        sb.append("uptime: ").append(readText("/proc/uptime", 128)).append('\n');
        CheckState cs = current;
        sb.append("checks: eureka=").append(cs.eureka).append(" buildOk=").append(cs.buildOk)
                .append(" stock=").append(cs.stock).append(" target=").append(cs.target)
                .append(" rootOk=").append(cs.rootOk).append(" payloadOk=").append(cs.payloadOk)
                .append(" spaceOk=").append(cs.spaceOk).append(" batteryOk=").append(cs.batteryOk).append('\n');
        sb.append("freeBytes: ").append(cs.freeBytes).append(" battery=").append(cs.battery).append(" charging=").append(cs.charging).append('\n');
        if (cs.rootChecked) sb.append("\nRoot probe:\n").append(cs.rootProbe).append('\n');
        if (RootShell.hasRoot()) {
            RootShell.Result dm = RootShell.run("dmesg | tail -120", 15000);
            sb.append("\ndmesg tail:\n").append(tail(dm.output, 6000)).append('\n');
            RootShell.Result fl = RootShell.run("ls -l " + DEST, 10000);
            sb.append("\n" + DEST + ":\n").append(tail(fl.output, 3000)).append('\n');
        }
        sb.append("\n--- log ---\n");
        synchronized (logLock) {
            sb.append(logBuf.toString());
        }
        return sb.toString();
    }

    private void saveReport() {
        if (working) return;
        setWorking(true, "Сохранение отчёта…");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                String report;
                try {
                    report = buildReportText();
                } catch (Throwable t) {
                    report = "report build failed: " + Log.getStackTraceString(t);
                }
                String name = "gate4-report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
                String where = null;
                try {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                    cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Gate4Installer");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri != null) {
                        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                            os.write(report.getBytes("UTF-8"));
                        }
                        where = "Downloads/Gate4Installer/" + name;
                    }
                } catch (Throwable t) {
                    appendLog("MediaStore save failed: " + t);
                }
                if (where == null) {
                    try {
                        File dir = getExternalFilesDir(null);
                        File f = new File(dir, name);
                        try (FileOutputStream fos = new FileOutputStream(f)) {
                            fos.write(report.getBytes("UTF-8"));
                        }
                        where = f.getAbsolutePath();
                    } catch (Throwable t) {
                        appendLog("file save failed: " + t);
                    }
                }
                final String w = where;
                appendLog("Отчёт сохранён: " + w);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        setWorking(false, null);
                        renderState(current);
                        Toast.makeText(MainActivity.this, "Отчёт: " + w, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void shareReport() {
        try {
            String report = buildReportText();
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "Gate4 Installer report");
            i.putExtra(Intent.EXTRA_TEXT, tail(report, 150000));
            startActivity(Intent.createChooser(i, "Поделиться отчётом"));
        } catch (Throwable t) {
            Toast.makeText(this, "Не удалось поделиться: " + t, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
