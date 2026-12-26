package me.redlez.venom.game;

import java.lang.management.ManagementFactory;

public final class Memory {
 /** Installed RAM in MB, or 8192 if the system won't say. */
 public static int total() {
  if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os)
   return (int) Math.min(Integer.MAX_VALUE, os.getTotalMemorySize() / (1024 * 1024));
  return 8192;
 }
 /** Leaves room for Windows; reported totals are a bit under the advertised size. */
 public static int suggested() {
  int total = total();
  if (total <= 4500) return Math.max(1024, total / 2 / 512 * 512);
  if (total <= 8500) return 3072;
  if (total <= 12500) return 4096;
  if (total <= 16500) return 6144;
  return 8192;
 }
 public static int chosen() {
  var p = GameService.prefs;
  return p.getBoolean("autoRam", true) ? suggested() : Math.min(p.getInt("ramMb", suggested()), total());
 }
}
