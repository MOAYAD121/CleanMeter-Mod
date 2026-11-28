package app.cleanmeterfork.phone;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Small, dependency-free helpers that read public kernel counters.
 * Every method fails soft: a locked-down device simply shows a dash instead
 * of crashing the monitor.
 */
final class Sys {

    /**
     * Some kernels (and emulators) expose nonsense like "2" kHz for the
     * maximum frequency. Anything below 100 MHz is treated as unreadable so
     * the UI shows a dash instead of a misleading "0 MHz".
     */
    private static final long MIN_PLAUSIBLE_KHZ = 100_000L;

    private Sys() {
    }

    static String readLine(String path) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            return line == null ? null : line.trim();
        } catch (Exception ignored) {
            return null;
        }
    }

    static long parseLong(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    static double parseDouble(String value, double fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    /** @return {totalJiffies, idleJiffies} from the first /proc/stat line. */
    static long[] cpuStat() {
        String line = readLine("/proc/stat");
        if (line == null || !line.startsWith("cpu")) {
            return null;
        }
        String[] parts = line.trim().split("\\s+");
        if (parts.length < 5) {
            return null;
        }
        long total = 0;
        for (int i = 1; i < parts.length; i++) {
            total += parseLong(parts[i], 0);
        }
        long idle = parseLong(parts[4], 0);
        if (parts.length > 5) {
            idle += parseLong(parts[5], 0); // iowait is idle time as well
        }
        return new long[]{total, idle};
    }

    static String cpuModel() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream("/proc/cpuinfo"), StandardCharsets.UTF_8))) {
            String hardware = null;
            String model = null;
            String processor = null;
            String line;
            while ((line = reader.readLine()) != null) {
                int colon = line.indexOf(':');
                if (colon < 0) {
                    continue;
                }
                String key = line.substring(0, colon).trim();
                String value = line.substring(colon + 1).trim();
                if (value.isEmpty()) {
                    continue;
                }
                if (key.equalsIgnoreCase("Hardware")) {
                    hardware = value;
                } else if (key.equalsIgnoreCase("model name")) {
                    model = value;
                } else if (key.equalsIgnoreCase("Processor")) {
                    processor = value;
                }
            }
            if (hardware != null) {
                return hardware;
            }
            if (model != null) {
                return model;
            }
            return processor;
        } catch (Exception ignored) {
            return null;
        }
    }

    static double cpuFreqAvgMHz() {
        double sum = 0;
        int count = 0;
        File[] cpus = cpuDirs();
        if (cpus != null) {
            for (File cpu : cpus) {
                long khz = currentFreqKhz(new File(cpu, "cpufreq"));
                if (khz >= MIN_PLAUSIBLE_KHZ) {
                    sum += khz / 1000.0;
                    count++;
                }
            }
        }
        if (count > 0) {
            return sum / count;
        }
        // Many stock ROMs deny the per-core files but leave the policy nodes
        // readable. Weight each policy by the number of cores it drives, so a
        // two-policy octa-core is not averaged like two single cores.
        sum = 0;
        count = 0;
        File[] policies = policyDirs();
        if (policies != null) {
            for (File policy : policies) {
                long khz = currentFreqKhz(policy);
                if (khz < MIN_PLAUSIBLE_KHZ) {
                    continue;
                }
                int weight = coreCount(policy);
                sum += khz / 1000.0 * weight;
                count += weight;
            }
        }
        return count == 0 ? Double.NaN : sum / count;
    }

    static double cpuFreqMaxMHz() {
        long max = -1;
        File[] cpus = cpuDirs();
        if (cpus != null) {
            for (File cpu : cpus) {
                long khz = maxFreqKhz(new File(cpu, "cpufreq"));
                if (khz >= MIN_PLAUSIBLE_KHZ && khz > max) {
                    max = khz;
                }
            }
        }
        if (max <= 0) {
            File[] policies = policyDirs();
            if (policies != null) {
                for (File policy : policies) {
                    long khz = maxFreqKhz(policy);
                    if (khz >= MIN_PLAUSIBLE_KHZ && khz > max) {
                        max = khz;
                    }
                }
            }
        }
        return max <= 0 ? Double.NaN : max / 1000.0;
    }

    private static File[] cpuDirs() {
        return new File("/sys/devices/system/cpu")
                .listFiles((dir, name) -> name.matches("cpu[0-9]+"));
    }

    private static File[] policyDirs() {
        return new File("/sys/devices/system/cpu/cpufreq")
                .listFiles((dir, name) -> name.matches("policy[0-9]+"));
    }

    /** Current clock of one cpufreq directory, in kHz. */
    private static long currentFreqKhz(File cpufreq) {
        long khz = parseLong(readLine(new File(cpufreq, "scaling_cur_freq").getPath()), -1);
        if (khz < MIN_PLAUSIBLE_KHZ) {
            khz = parseLong(readLine(new File(cpufreq, "cpuinfo_cur_freq").getPath()), -1);
        }
        return khz;
    }

    /** Highest clock the hardware can reach, in kHz. */
    private static long maxFreqKhz(File cpufreq) {
        long khz = parseLong(readLine(new File(cpufreq, "cpuinfo_max_freq").getPath()), -1);
        if (khz < MIN_PLAUSIBLE_KHZ) {
            khz = parseLong(readLine(new File(cpufreq, "scaling_max_freq").getPath()), -1);
        }
        return khz;
    }

    /**
     * How many cores a policy drives. "affected_cpus" lists them as a
     * space-separated string ("0 1 2 3"); a missing list means one core.
     */
    private static int coreCount(File policy) {
        int count = countCores(readLine(new File(policy, "affected_cpus").getPath()));
        if (count > 0) {
            return count;
        }
        count = countCores(readLine(new File(policy, "related_cpus").getPath()));
        return count > 0 ? count : 1;
    }

    private static int countCores(String list) {
        if (list == null || list.trim().isEmpty()) {
            return 0;
        }
        return list.trim().split("\\s+").length;
    }

    static String cpuGovernor() {
        String governor = readLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor");
        if (governor == null || governor.isEmpty()) {
            File[] policies = policyDirs();
            if (policies != null && policies.length > 0) {
                governor = readLine(new File(policies[0], "scaling_governor").getPath());
            }
        }
        return governor == null || governor.isEmpty() ? null : governor;
    }

    /**
     * Best-effort SoC temperature. Explicit CPU zones win over a generic SoC
     * zone, which in turn wins over the hottest remaining zone that is not
     * another part of the phone (battery, charger, GPU, display panel, skin,
     * radios, camera). This keeps a warm SoC reading from masking the actual
     * CPU cluster temperature.
     */
    static double cpuTempC() {
        File thermal = new File("/sys/class/thermal");
        File[] zones = thermal.listFiles((dir, name) -> name.startsWith("thermal_zone"));
        if (zones == null || zones.length == 0) {
            return Double.NaN;
        }
        double cpu = Double.NaN;
        double soc = Double.NaN;
        double fallback = Double.NaN;
        for (File zone : zones) {
            String type = readLine(new File(zone, "type").getPath());
            String raw = readLine(new File(zone, "temp").getPath());
            if (raw == null) {
                continue;
            }
            double value = parseDouble(raw, Double.NaN);
            if (Double.isNaN(value)) {
                continue;
            }
            // Vendors report millidegrees (45 000), tenths (450) or degrees
            // (45). Normalise all three before the plausibility check.
            if (value > 1500.0) {
                value /= 1000.0;
            } else if (value > 150.0) {
                value /= 10.0;
            }
            if (value < -20.0 || value > 150.0) {
                continue;
            }
            String lower = type == null ? "" : type.toLowerCase(Locale.US);
            if (isOtherComponent(lower)) {
                continue;
            }
            if (isCpuZone(lower)) {
                if (Double.isNaN(cpu) || value > cpu) {
                    cpu = value;
                }
            } else if (isSocZone(lower)) {
                if (Double.isNaN(soc) || value > soc) {
                    soc = value;
                }
            } else if (Double.isNaN(fallback) || value > fallback) {
                fallback = value;
            }
        }
        if (!Double.isNaN(cpu)) {
            return cpu;
        }
        return Double.isNaN(soc) ? fallback : soc;
    }

    /** Zones that describe a different part and must never pass as CPU. */
    private static boolean isOtherComponent(String type) {
        return type.contains("battery") || type.contains("gpu") || type.contains("charger")
                || type.contains("adapter") || type.contains("usb") || type.contains("display")
                || type.contains("skin") || type.contains("wifi") || type.contains("modem")
                || type.contains("camera") || type.contains("flash") || type.contains("npu")
                || type.contains("isp") || type.contains("speaker") || type.contains("ambient")
                || type.contains("backlight") || type.contains("pa_") || type.contains("rf_");
    }

    /** Zone names that name a CPU cluster or the CPU package explicitly. */
    private static boolean isCpuZone(String type) {
        return type.contains("cpu") || type.contains("mtktscpu") || type.contains("x86_pkg_temp")
                || type.contains("package") || type.contains("cluster")
                || type.contains("big") || type.contains("little")
                || type.contains("silver") || type.contains("gold") || type.contains("prime")
                || type.contains("core");
    }

    /** Generic SoC / thermal-sensor zones, used only when no CPU zone exists. */
    private static boolean isSocZone(String type) {
        return type.contains("soc") || type.contains("tsens") || type.contains("mtkts")
                || type.contains("junction") || type.contains("ap_");
    }

    static String bytes(long value) {
        if (value < 0) {
            return "—";
        }
        double v = value;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unit = 0;
        while (v >= 1024.0 && unit < units.length - 1) {
            v /= 1024.0;
            unit++;
        }
        if (unit == 0) {
            return String.format(Locale.US, "%.0f %s", v, units[unit]);
        }
        return String.format(Locale.US, "%.1f %s", v, units[unit]);
    }

    static String rate(double bytesPerSecond) {
        if (bytesPerSecond < 0 || Double.isNaN(bytesPerSecond)) {
            return "—";
        }
        return bytes((long) bytesPerSecond) + "/s";
    }

    static String uptime(long millis) {
        long seconds = millis / 1000L;
        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        if (days > 0) {
            return String.format(Locale.US, "%dd %02dh %02dm", days, hours, minutes);
        }
        return String.format(Locale.US, "%02dh %02dm", hours, minutes);
    }

    static String oneDecimal(double value) {
        return Double.isNaN(value) ? "—" : String.format(Locale.US, "%.1f", value);
    }
}
