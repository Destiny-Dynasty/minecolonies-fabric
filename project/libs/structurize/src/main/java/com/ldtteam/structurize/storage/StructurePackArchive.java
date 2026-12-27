package com.ldtteam.structurize.storage;

import com.ldtteam.structurize.network.PacketFragments;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A server pack is a temporary, immutable overlay, like a mod's zip file.
 * Never extract into a user's blueprints directory, including when names collide.
 */
public final class StructurePackArchive implements AutoCloseable
{
    // Reserve space for the string, envelope, fragment records and cache entry.
    private static final int MAX_ARCHIVE = PacketFragments.MAX_BYTES - 256 * 1024;
    private final Path file;
    private final FileSystem zip;

    private StructurePackArchive(final Path file, final FileSystem zip)
    {
        this.file = file;
        this.zip = zip;
    }

    public static StructurePackArchive open(final byte[] bytes) throws IOException
    {
        if (bytes.length == 0 || bytes.length > MAX_ARCHIVE) throw new IOException("Invalid structure pack length");
        final Path file = Files.createTempFile("structurize-server-pack-", ".zip");
        try
        {
            Files.write(file, bytes);
            return new StructurePackArchive(file, FileSystems.newFileSystem(file, Map.of()));
        }
        catch (final IOException | RuntimeException failure)
        {
            Files.deleteIfExists(file);
            throw failure;
        }
    }

    public Path root()
    {
        return zip.getPath("/");
    }

    @Override
    public void close() throws IOException
    {
        try
        {
            zip.close();
        }
        finally
        {
            Files.deleteIfExists(file);
        }
    }

    public static byte[] encode(final Path source) throws IOException
    {
        final ByteBuf data = Unpooled.buffer(8192, MAX_ARCHIVE);
        try
        {
            // Close the ZIP first. Closing only its underlying stream loses
            // the central directory and prevents opening it as a file system.
            try (ZipOutputStream out = new ZipOutputStream(new ByteBufOutputStream(data)))
            {
                out.setLevel(Deflater.BEST_SPEED);
                Files.walkFileTree(source, new SimpleFileVisitor<>()
                {
                    @Override
                    public FileVisitResult visitFile(final Path file, final BasicFileAttributes attributes) throws IOException
                    {
                        if (attributes.isRegularFile() && !attributes.isSymbolicLink())
                        {
                            final String relative = source.relativize(file).toString().replace('\\', '/');
                            out.putNextEntry(new ZipEntry(relative));
                            Files.copy(file, out);
                            out.closeEntry();
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
            return ByteBufUtil.getBytes(data, data.readerIndex(), data.readableBytes(), false);
        }
        catch (final IndexOutOfBoundsException tooLarge)
        {
            throw new IOException("Structure pack exceeds the network limit", tooLarge);
        }
        finally
        {
            data.release();
        }
    }
}
