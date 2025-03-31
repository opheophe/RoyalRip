import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class LibraryBackup {

    // Directory where backups are stored.
    private static final String BACKUP_DIR = "backups";
    // Retention policy: keep only the last 7 backups.
    private static final int MAX_BACKUPS = 7;
    // DateTime format for backup file names, e.g., "2025-03-29_14-30-15"
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    /**
     * Creates a ZIP backup file that includes:
     * - library.json
     * - The "books" folder (with all book detail files)
     * - settings.ini
     * - BannedPhrases.txt
     *
     * @param backupFile the backup ZIP file to create.
     * @throws IOException if an I/O error occurs.
     */
    private static void createZipBackup(File backupFile) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(backupFile);
             ZipOutputStream zos = new ZipOutputStream(fos)) {

            // Add library.json to the ZIP archive.
            File libFile = new File("library.json");
            if (libFile.exists()) {
                addFileToZip(zos, libFile, libFile.getName());
            }

            // Add the "books" folder recursively.
            File booksDir = new File("books");
            if (booksDir.exists() && booksDir.isDirectory()) {
                addFolderToZip(zos, booksDir, booksDir.getName() + "/");
            }
            
            // Add settings.ini to the ZIP archive.
            File settingsFile = new File("settings.ini");
            if (settingsFile.exists()) {
                addFileToZip(zos, settingsFile, settingsFile.getName());
            }
            
            // Add BannedPhrases.txt to the ZIP archive.
            File bannedFile = new File("BannedPhrases.txt");
            if (bannedFile.exists()) {
                addFileToZip(zos, bannedFile, bannedFile.getName());
            }
        }
    }

    /**
     * Recursively adds a folder and its files to the ZIP output.
     *
     * @param zos          the ZipOutputStream.
     * @param folder       the folder to add.
     * @param parentFolder the parent folder path in the ZIP archive.
     * @throws IOException if an I/O error occurs.
     */
    private static void addFolderToZip(ZipOutputStream zos, File folder, String parentFolder) throws IOException {
        File[] files = folder.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                addFolderToZip(zos, file, parentFolder + file.getName() + "/");
            } else {
                addFileToZip(zos, file, parentFolder + file.getName());
            }
        }
    }

    /**
     * Adds a single file to the ZIP output.
     *
     * @param zos          the ZipOutputStream.
     * @param file         the file to add.
     * @param zipEntryName the name of the entry in the ZIP archive.
     * @throws IOException if an I/O error occurs.
     */
    private static void addFileToZip(ZipOutputStream zos, File file, String zipEntryName) throws IOException {
        zos.putNextEntry(new ZipEntry(zipEntryName));
        Files.copy(file.toPath(), zos);
        zos.closeEntry();
    }

    /**
     * Creates a ZIP backup of the library, books, settings, and banned phrases,
     * then rotates old backups.
     */
    public static void backupLibrary() {
        try {
            // Ensure the backup directory exists.
            Files.createDirectories(Paths.get(BACKUP_DIR));
            // Generate the backup file name using the current date and time.
            String fileName = "library_backup_" + LocalDateTime.now().format(DATE_TIME_FORMAT) + ".zip";
            File backupFile = new File(BACKUP_DIR, fileName);

            // Create the ZIP backup.
            createZipBackup(backupFile);
            System.out.println("Backup created: " + backupFile.getAbsolutePath());

            // Rotate old backups.
            rotateBackups();
        } catch (IOException ex) {
            System.err.println("Error during backup: " + ex.getMessage());
        }
    }

    /**
     * Rotates backup files by deleting the oldest backups if the total exceeds MAX_BACKUPS.
     */
    public static void rotateBackups() {
        File dir = new File(BACKUP_DIR);
        File[] backups = dir.listFiles((d, name) -> name.startsWith("library_backup_") && name.endsWith(".zip"));
        if (backups != null && backups.length > MAX_BACKUPS) {
            // Sort backups by last modified time (oldest first)
            Arrays.sort(backups, (f1, f2) -> Long.compare(f1.lastModified(), f2.lastModified()));
            // Delete the oldest backups exceeding the maximum allowed.
            for (int i = 0; i < backups.length - MAX_BACKUPS; i++) {
                if (backups[i].delete()) {
                    System.out.println("Deleted old backup: " + backups[i].getName());
                } else {
                    System.out.println("Failed to delete backup: " + backups[i].getName());
                }
            }
        }
    }

    /**
     * Runs the backup process in a separate process.
     */
    public static void runBackupProcess() {
        try {
            String classpath = System.getProperty("java.class.path");
            ProcessBuilder pb = new ProcessBuilder("java", "-cp", classpath, "LibraryBackup");
            pb.inheritIO();
            Process process = pb.start();
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Main method for standalone backup.
     */
    public static void main(String[] args) {
        backupLibrary();
    }
}
