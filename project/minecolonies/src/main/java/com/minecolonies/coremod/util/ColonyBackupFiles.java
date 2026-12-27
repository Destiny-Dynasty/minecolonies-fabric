package com.minecolonies.coremod.util;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** File operations shared by legacy recovery, manual backups and exports. */
final class ColonyBackupFiles
{
    private static final Pattern DATA = Pattern.compile("colony([1-9][0-9]{0,9})\\.dat(\\.deleted)?");
    private static final Pattern ARCHIVE = Pattern.compile("colonies-[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}(?:-[1-9][0-9]*)?\\.zip");

    private ColonyBackupFiles() {}

    record DataFile(int id, boolean deleted, Path path) {}
    private record Archive(Path path, FileTime modified) {}

    @FunctionalInterface
    interface Writer<T>
    {
        void write(T output) throws IOException;
    }

    static Path dimension(final Path root, final String namespace, final String name) throws IOException
    {
        Path folder = root;
        for (final String part : (namespace + "/" + name).split("/", -1))
        {
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.indexOf('\\') >= 0 || part.indexOf(':') >= 0)
            {
                throw new IOException("Invalid dimension folder " + name);
            }
            folder = folder.resolve(part);
            if (Files.exists(folder, NOFOLLOW_LINKS) && !Files.isDirectory(folder, NOFOLLOW_LINKS))
            {
                throw new IOException("Expected a directory at " + folder);
            }
        }
        return folder;
    }

    /** IDs need not be contiguous, even across two successive files in a single dimension. */
    static List<DataFile> list(final Path folder) throws IOException
    {
        if (Files.notExists(folder, NOFOLLOW_LINKS)) return List.of();
        final List<DataFile> files = new ArrayList<>();
        try (var entries = Files.newDirectoryStream(folder, "colony*.dat*"))
        {
            for (final Path file : entries)
            {
                final var match = DATA.matcher(file.getFileName().toString());
                if (!match.matches() || !Files.isRegularFile(file, NOFOLLOW_LINKS)) continue;
                final long id = Long.parseLong(match.group(1));
                if (id <= Integer.MAX_VALUE) files.add(new DataFile((int) id, match.group(2) != null, file));
            }
        }
        files.sort(Comparator.comparingInt(DataFile::id).thenComparing(DataFile::deleted));
        return files;
    }

    static void move(final Path source, final Path target) throws IOException
    {
        try
        {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (final AtomicMoveNotSupportedException unsupported)
        {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void publish(final Path target, final Writer<Path> writer) throws IOException
    {
        final Path parent = target.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        final Path temporary = Files.createTempFile(parent, target.getFileName().toString(), ".tmp");
        try
        {
            writer.write(temporary);
            move(temporary, target);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    static void zip(final Path target, final Writer<ZipOutputStream> writer) throws IOException
    {
        publish(target, temp ->
        {
            try (var zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(temp))))
            {
                writer.write(zip);
            }
        });
    }

    static void add(final ZipOutputStream zip, final String relativePath, final Path file) throws IOException
    {
        final String name = relativePath.replace('\\', '/');
        if (name.startsWith("/") || name.contains(":") || ("/" + name + "/").contains("/../") || !Files.isRegularFile(file, NOFOLLOW_LINKS))
        {
            throw new IOException("Invalid archive source " + file);
        }
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(file, zip);
        zip.closeEntry();
    }

    /** A failed backup never participates in rotation. Also protect the new file after a system clock change. */
    static void rotate(final Path latest, final int keep) throws IOException
    {
        final List<Archive> previous = new ArrayList<>();
        try (var entries = Files.newDirectoryStream(latest.getParent(), "colonies-*.zip"))
        {
            for (final Path file : entries)
            {
                if (file.equals(latest) || !ARCHIVE.matcher(file.getFileName().toString()).matches()) continue;
                final var attrs = Files.readAttributes(file, BasicFileAttributes.class, NOFOLLOW_LINKS);
                if (attrs.isRegularFile()) previous.add(new Archive(file, attrs.lastModifiedTime()));
            }
        }
        final int excess = previous.size() + 1 - Math.max(1, keep);
        if (excess <= 0) return;
        previous.sort(Comparator.comparing(Archive::modified).thenComparing(Archive::path));
        for (int i = 0; i < excess; ++i) Files.deleteIfExists(previous.get(i).path());
    }
}
