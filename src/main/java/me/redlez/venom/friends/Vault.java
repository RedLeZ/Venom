package me.redlez.venom.friends;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Keeps the phrase on disk, encrypted with Windows DPAPI so only this Windows user can read it. */
final class Vault {
 private static final Path FILE = Path.of(System.getProperty("user.home"), ".venom-account");

 /** Returns null when there's no account yet. Never replaces a file it can't read. */
 static String load() throws IOException {
  if (!Files.exists(FILE)) return null;
  return dpapi("$s = ConvertTo-SecureString ([Console]::In.ReadLine()); [Console]::Out.Write((New-Object Net.NetworkCredential('', $s)).Password)",
    Files.readString(FILE).trim());
 }
 static void save(String phrase) throws IOException {
  String sealed = dpapi("ConvertFrom-SecureString (ConvertTo-SecureString ([Console]::In.ReadLine()) -AsPlainText -Force)", phrase);
  Files.writeString(FILE, sealed);
 }
 // The phrase goes through stdin, so it never shows up in the process list.
 private static String dpapi(String script, String input) throws IOException {
  var process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", "$ErrorActionPreference='Stop'; " + script)
    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
  try (var out = process.getOutputStream()) { out.write((input + "\n").getBytes(StandardCharsets.UTF_8)); }
  String result = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
  try {
   if (process.waitFor() != 0 || result.isEmpty()) throw new IOException("Windows couldn't protect or open the account file");
  } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
  return result;
 }
}
