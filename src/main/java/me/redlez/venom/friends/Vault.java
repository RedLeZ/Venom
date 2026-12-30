package me.redlez.venom.friends;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Keeps the phrase on disk, encrypted with Windows DPAPI so only this Windows user can read it. */
final class Vault {
 private static final Path FILE = Path.of(System.getProperty("user.home"), ".venom-account");

 /** Returns null when there's no account yet. Never replaces a file it can't read. */
 static String load() throws IOException {
  if (mac()) return keychainLoad();
  if (linux()) return Files.exists(FILE) ? Files.readString(FILE).trim() : null;
  if (!Files.exists(FILE)) return null;
  return dpapi("$s = ConvertTo-SecureString ([Console]::In.ReadLine()); [Console]::Out.Write((New-Object Net.NetworkCredential('', $s)).Password)",
    Files.readString(FILE).trim());
 }
 static void save(String phrase) throws IOException {
  if (mac()) { keychainSave(phrase); return; }
  if (linux()) { privateSave(phrase); return; }
  String sealed = dpapi("ConvertFrom-SecureString (ConvertTo-SecureString ([Console]::In.ReadLine()) -AsPlainText -Force)", phrase);
  Files.writeString(FILE, sealed);
 }
 // Linux: a plain file only this user can read. Not encrypted, unlike Windows and macOS.
 private static boolean linux() { return System.getProperty("os.name", "").startsWith("Linux"); }
 private static void privateSave(String phrase) throws IOException {
  var owner = java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
  if (!Files.exists(FILE)) Files.createFile(FILE, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(owner));
  Files.setPosixFilePermissions(FILE, owner);
  Files.writeString(FILE, phrase);
 }

 // macOS keeps it in the login Keychain.
 private static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }
 private static String keychainLoad() throws IOException {
  var process = new ProcessBuilder("/usr/bin/security", "find-generic-password", "-a", "venom", "-s", "me.redlez.venom", "-w")
    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
  String result = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
  int code = finish(process);
  if (code == 44) return null; // nothing saved yet
  if (code != 0 || result.isEmpty()) throw new IOException("The Keychain couldn't open your account");
  return result;
 }
 private static void keychainSave(String phrase) throws IOException {
  String words = phrase.trim();
  if (!words.matches("[A-Za-z ]+")) throw new IOException("Unexpected characters in the phrase");
  // "security -i" reads the command from stdin, so the phrase stays out of the process list.
  var process = new ProcessBuilder("/usr/bin/security", "-i")
    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
  try (var out = process.getOutputStream()) {
   out.write(("add-generic-password -U -a venom -s me.redlez.venom -w \"" + words + "\"\n").getBytes(StandardCharsets.UTF_8));
  }
  finish(process);
  if (!words.equals(keychainLoad())) throw new IOException("The Keychain couldn't save your account");
 }
 private static int finish(Process process) throws IOException {
  try { return process.waitFor(); }
  catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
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
