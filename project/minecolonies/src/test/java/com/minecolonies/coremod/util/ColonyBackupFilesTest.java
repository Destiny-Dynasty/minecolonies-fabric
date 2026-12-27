package com.minecolonies.coremod.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class ColonyBackupFilesTest
{
    @TempDir Path root;

    @Test
    void sparseIdsAndTombstonesAreListedIndependently() throws IOException
    {
        final Path folder = ColonyBackupFiles.dimension(root, "example", "sub/level");
        assertTrue(ColonyBackupFiles.list(folder).isEmpty());
        Files.createDirectories(folder);
        for (String name : List.of("colony18721.dat", "colony2.dat.deleted", "colony2.dat", "colony0.dat", "colony6.dat.tmp",
          "colony2147483648.dat", "colony0001.dat", "colony8.dat.deleted.bak", "colony2147483647.dat"))
        {
            Files.createFile(folder.resolve(name));
        }
        Files.createDirectory(folder.resolve("colony23.dat"));
        final var files = ColonyBackupFiles.list(folder);
        assertEquals(List.of(2, 2, 18721, Integer.MAX_VALUE), files.stream().map(ColonyBackupFiles.DataFile::id).toList());
        assertEquals(List.of(false, true, false, false), files.stream().map(ColonyBackupFiles.DataFile::deleted).toList());
        assertThrows(IOException.class, () -> ColonyBackupFiles.dimension(root, "x", "../outside"));
        assertThrows(IOException.class, () -> ColonyBackupFiles.dimension(root, "example", "sub/level/colony2.dat"));
    }

    @Test
    void failedZipAndFailedSnapshotPreserveTheLastGoodFile() throws IOException
    {
        final Path previous = Files.writeString(root.resolve("colonies.dat"), "good");
        final Path archive = root.resolve("colonies-2026-10-07_05.02.35.zip");
        ColonyBackupFiles.zip(archive, zip -> ColonyBackupFiles.add(zip, "colonies.dat", previous));
        final byte[] original = Files.readAllBytes(archive);
        assertThrows(IOException.class, () -> ColonyBackupFiles.zip(archive, zip ->
        {
            ColonyBackupFiles.add(zip, "colonies.dat", previous);
            ColonyBackupFiles.add(zip, "missing.dat", root.resolve("vanished"));
        }));
        assertArrayEquals(original, Files.readAllBytes(archive));
        assertThrows(IOException.class, () -> ColonyBackupFiles.publish(previous, temp ->
        {
            Files.writeString(temp, "bad");
            throw new IOException("interruption");
        }));
        assertEquals("good", Files.readString(previous));
        try (var entries = Files.list(root))
        {
            assertEquals(2, entries.count());
        }
    }

    @Test
    void archivesAreRelativePortableAndKeepDeletedDataSeparate() throws IOException
    {
        final Path live = Files.writeString(root.resolve("colony9.dat"), "live");
        final Path deleted = Files.writeString(root.resolve("colony9.dat.deleted"), "retired");
        final Path archive = root.resolve("export.zip");
        ColonyBackupFiles.zip(archive, zip ->
        {
            ColonyBackupFiles.add(zip, "world\\minecolonies\\colony9.dat", live);
            ColonyBackupFiles.add(zip, "world/minecolonies/colony9.dat.deleted", deleted);
        });
        try (ZipFile zip = new ZipFile(archive.toFile()))
        {
            assertEquals(2, zip.size());
            assertArrayEquals(Files.readAllBytes(live), zip.getInputStream(zip.getEntry("world/minecolonies/colony9.dat")).readAllBytes());
            assertArrayEquals(Files.readAllBytes(deleted), zip.getInputStream(zip.getEntry("world/minecolonies/colony9.dat.deleted")).readAllBytes());
        }
        assertThrows(IOException.class, () -> ColonyBackupFiles.zip(archive, zip -> ColonyBackupFiles.add(zip, "../escape", live)));
        assertThrows(IOException.class, () -> ColonyBackupFiles.zip(archive, zip -> ColonyBackupFiles.add(zip, "C:\\local\\file", live)));
        ColonyBackupFiles.move(live, deleted);
        assertFalse(Files.exists(live));
        assertEquals("live", Files.readString(deleted));
    }

    @Test
    void onlyGeneratedArchivesAreRotatedAndLatestSurvivesClockChanges() throws IOException
    {
        final Path latest = Files.createFile(root.resolve("colonies-2026-10-07_05.02.35.zip"));
        final Path oldest = Files.createFile(root.resolve("colonies-2026-10-07_05.02.34.zip"));
        final Path recent = Files.createFile(root.resolve("colonies-2026-10-07_05.02.34-1.zip"));
        Files.setLastModifiedTime(latest, FileTime.fromMillis(1000));
        Files.setLastModifiedTime(oldest, FileTime.fromMillis(20000));
        Files.setLastModifiedTime(recent, FileTime.fromMillis(30000));
        final var keep = List.of("my-colonies-2011-01-01_01.01.01.zip", "colonies-manual.zip", "colonies-2026-10-07_05.02.35.zip.tmp",
          "colonies-2026-10-07_05.02.35.zip.bak", "colony2Export.zip");
        for (String name : keep) Files.createFile(root.resolve(name));
        final Path dir = Files.createDirectory(root.resolve("colonies-2026-10-07_05.02.36.zip"));
        ColonyBackupFiles.rotate(latest, 2);
        assertFalse(Files.exists(oldest));
        assertTrue(Files.exists(recent));
        ColonyBackupFiles.rotate(latest, 1);
        assertFalse(Files.exists(recent));
        assertTrue(Files.isRegularFile(latest));
        assertTrue(Files.isDirectory(dir));
        for (String name : keep) assertTrue(Files.isRegularFile(root.resolve(name)));
    }
}
