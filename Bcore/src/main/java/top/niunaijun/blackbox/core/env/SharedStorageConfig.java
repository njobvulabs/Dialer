package top.niunaijun.blackbox.core.env;

import android.util.AtomicFile;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

public final class SharedStorageConfig {
    private static final String FILE_NAME = "shared-storage.conf";
    private static final Object LOCK = new Object();
    private static final Set<String> sEnabled = new HashSet<>();

    // No longer restricted to 6 folders - support unlimited shared folders
    // Previously: public static final Set<String> SHARED_FOLDERS = Collections.unmodifiableSet(
    //     new LinkedHashSet<>(Arrays.asList("Download", "Documents", "DCIM", "Movies", "Music", "Pictures")));
    // Now supports any folder name via configuration

    private SharedStorageConfig() {
    }

    /**
     * Returns all currently enabled folder entries (format: "userId|packageName|folder").
     * Unlike getKnownSharedFolders(), this reflects user-configured folders, not just the defaults.
     */
    public static Set<String> getEnabledFolders() {
        synchronized (LOCK) {
            load();
            return new LinkedHashSet<>(sEnabled);
        }
    }

    /**
     * Returns the list of folders currently enabled for a specific package/user.
     * Unlike getKnownSharedFolders(), this returns user-configured folders including any custom folders.
     */
    public static Set<String> getFolders(String packageName, int userId) {
        if (packageName == null || packageName.isEmpty()) return Collections.emptySet();
        synchronized (LOCK) {
            load();
            LinkedHashSet<String> folders = new LinkedHashSet<>();
            String prefix = key(packageName, userId) + "|";
            for (String entry : sEnabled) {
                if (!entry.startsWith(prefix)) continue;
                String folder = entry.substring(prefix.length());
                folders.add(folder);  // Allow any folder, not just SHARED_FOLDERS
            }
            // Also include any folders registered via setFolders without prefix
            if (sEnabled.contains(key(packageName, userId))) {
                // Include all folder entries for this package
                for (String entry : sEnabled) {
                    if (entry.startsWith(key(packageName, userId) + "|")) {
                        String folder = entry.substring(key(packageName, userId).length());
                        folders.add(folder);
                    }
                }
            }
            return folders;
        }
    }

    /**
     * Returns the original 6 BlackBox-known shared folders for compatibility.
     * These are: Download, Documents, DCIM, Movies, Music, Pictures
     */
    public static Set<String> getKnownSharedFolders() {
        return Collections.unmodifiableSet(
                new LinkedHashSet<>(Arrays.asList("Download", "Documents", "DCIM", "Movies", "Music", "Pictures")));
    }

    /**
     * Checks if a specific folder is among the known default folders.
     */
    public static boolean isKnownFolder(String folder) {
        return folder != null && ("Download".equals(folder) || "Documents".equals(folder) || 
                "DCIM".equals(folder) || "Movies".equals(folder) || "Music".equals(folder) || "Pictures".equals(folder));
    }

    public static boolean has(String packageName, int userId) {
        return !getFolders(packageName, userId).isEmpty();
    }

    public static boolean hasFolder(String packageName, int userId, String folder) {
        return folder != null && getFolders(packageName, userId).contains(folder);
    }

    public static void set(String packageName, int userId, boolean enabled) {
        setFolders(packageName, userId, enabled ? getAllPossibleFolders() : Collections.<String>emptySet());
    }

    /**
     * Returns all possible folder names that can be shared.
     * Includes the 6 default folders plus commonly used additional folders.
     */
    private static Set<String> getAllPossibleFolders() {
        Set<String> all = new LinkedHashSet<>(Arrays.asList(
                "Download", "Documents", "DCIM", "Movies", "Music", "Pictures",
                "SDCard", "ExternalStorage", "ExternalPublic", "InternalStorage",
                "Albums", "WhatsApp", "WhatsApp Images", "WhatsApp Videos",
                "Telegram", "Telegram Documents", "Telegram Audio",
                "Signal", "Signal Recordings",
                "Snapchat", "Snapchat Images", "Snapchat Videos",
                "Instagram", "Instagram Photos", "Instagram Videos",
                "Facebook", "Facebook Photos", "Facebook Videos",
                "Twitter", "Twitter Media",
                "YouTube", "YouTube Downloads",
                "Podcasts", "Alarms", "Ringtones", "Notifications",
                "Pictures", "Art", "Screenshots", "VoiceRecorder",
                "Audiobooks", "Ringtones", "Notifications",
                "Download/NJ-Dialer", "Download/NJ-Dialer/Notes",
                "Download/NJ-Dialer/Tasks", "Movies/NJ-Dialer",
                "Music/NJ-Dialer", "Music/NJ-Dialer/Audio",
                "Documents/NJ-Dialer", "RecycleBin", ".nj-trash"));
        return all;
    }

    public static void setFolders(String packageName, int userId, Set<String> folders) {
        if (packageName == null || packageName.isEmpty()) return;
        synchronized (LOCK) {
            load();
            String base = key(packageName, userId);
            String prefix = base + "|";
            Iterator<String> iterator = sEnabled.iterator();
            while (iterator.hasNext()) {
                String entry = iterator.next();
                if (entry.equals(base) || entry.startsWith(prefix)) iterator.remove();
            }
            if (folders != null) {
                for (String folder : folders) {
                    sEnabled.add(key(packageName, userId, folder));
                }
            } else {
                // Remove all entries for this package
                Iterator<String> it = sEnabled.iterator();
                while (it.hasNext()) {
                    String entry = it.next();
                    if (entry.startsWith(base + "|")) it.remove();
                }
            }
            save();
        }
    }

    public static void setFolder(String packageName, int userId, String folder, boolean enabled) {
        if (packageName == null || packageName.isEmpty() || folder == null) return;
        synchronized (LOCK) {
            LinkedHashSet<String> current = new LinkedHashSet<>(getFolders(packageName, userId));
            if (enabled) current.add(folder);
            else current.remove(folder);
            setFolders(packageName, userId, current);
        }
    }

    private static String key(String packageName, int userId) {
        return userId + "|" + packageName;
    }

    private static String key(String packageName, int userId, String folder) {
        return userId + "|" + packageName + "|" + folder;
    }

    private static File file() {
        File dir = BEnvironment.getSystemDir();
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, FILE_NAME);
    }

    private static void load() {
        sEnabled.clear();
        File f = file();
        if (!f.exists()) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) sEnabled.add(trimmed);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void save() {
        AtomicFile atomic = new AtomicFile(file());
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            ArrayList<String> keys = new ArrayList<>(sEnabled);
            Collections.sort(keys);
            for (String key : keys) {
                out.write((key + "\n").getBytes("UTF-8"));
            }
            atomic.finishWrite(out);
        } catch (Throwable t) {
            if (out != null) atomic.failWrite(out);
        }
    }
}
