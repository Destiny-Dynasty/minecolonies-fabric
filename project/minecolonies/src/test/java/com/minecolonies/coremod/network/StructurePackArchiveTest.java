package com.minecolonies.coremod.network;

import com.google.gson.JsonParser;
import com.ldtteam.structurize.network.PacketFragments;
import com.ldtteam.structurize.storage.StructurePackArchive;
import com.ldtteam.structurize.storage.StructurePackMeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StructurePackArchiveTest
{
    @TempDir Path directory;

    @Test
    void mountedPackUsesPortableNamesAndClosesWithoutTouchingLocalFiles() throws IOException
    {
        final String manifest = """
          {"name":"Village","version":2,"pack-format":1,"icon":"","desc":"test","authors":[],"mods":["structurize"]}
          """;
        final Path source = Files.createDirectory(directory.resolve("server"));
        final Path local = Files.createDirectory(directory.resolve("Village"));
        Files.writeString(local.resolve("personal.txt"), "my scan");
        Files.writeString(source.resolve("pack.json"), manifest);
        final String path = "styles/casas/pequeña.blueprint";
        final Path file = source.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "server plan");

        final Path temporary;
        try (var archive = StructurePackArchive.open(StructurePackArchive.encode(source)))
        {
            final Path root = archive.root();
            final String uri = root.toUri().getSchemeSpecificPart();
            temporary = Path.of(URI.create(uri.substring(0, uri.lastIndexOf("!/"))));
            final var pack = new StructurePackMeta(JsonParser.parseString(Files.readString(root.resolve("pack.json"))).getAsJsonObject(), root, "server");
            assertEquals(path, pack.getSubPath(root.resolve(path)));
            assertEquals(path, pack.getNormalizedSubPath(path.replace('/', '\\')));
            assertEquals("server plan", Files.readString(root.resolve(path)));
            assertTrue(Files.exists(temporary));
        }
        assertFalse(Files.exists(temporary));
        assertEquals("my scan", Files.readString(local.resolve("personal.txt")));
        assertEquals("server plan", Files.readString(file));
    }

    @Test
    void splitServerArchiveReassemblesOnceWithoutPadding() throws IOException
    {
        final byte[] raw = new byte[PacketFragments.TO_CLIENT + 2048];
        new Random(421).nextBytes(raw);
        Files.write(directory.resolve("payload"), raw);
        final byte[] zip = StructurePackArchive.encode(directory);
        final int split = PacketFragments.TO_CLIENT;
        assertTrue(zip.length > split && zip.length < raw.length + 4096);
        final PacketFragments assembler = new PacketFragments();
        assertNull(assembler.accept(false, null, 41, 22, 0, false, Arrays.copyOf(zip, split)));
        final byte[] complete = assembler.accept(false, null, 41, 22, 1, true, Arrays.copyOfRange(zip, split, zip.length));
        assertArrayEquals(zip, complete);
        assertFalse(assembler.pending(41));
        try (var archive = StructurePackArchive.open(complete))
        {
            assertArrayEquals(raw, Files.readAllBytes(archive.root().resolve("payload")));
        }
    }

    @Test
    void invalidArchiveDoesNotReplaceAnExistingDirectory() throws IOException
    {
        Files.writeString(directory.resolve("original"), "keep");
        assertThrows(IOException.class, () -> StructurePackArchive.open(new byte[0]));
        assertThrows(IOException.class, () -> StructurePackArchive.open(new byte[] {1, 2, 3}));
        assertEquals("keep", Files.readString(directory.resolve("original")));
    }
}
