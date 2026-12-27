package com.minecolonies.fabric.capability;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ColonySavedDataTest
{
    @TempDir Path directory;

    @Test
    void incompleteSnapshotKeepsLastGoodFileAndRetries() throws IOException
    {
        SharedConstants.tryDetectVersion();
        final File file = directory.resolve("manager.dat").toFile();
        final var data = new Sample();
        data.setDirty();
        data.save(file);
        assertFalse(data.isDirty());
        final byte[] original = Files.readAllBytes(file.toPath());
        final var root = NbtIo.readCompressed(file);
        assertTrue(root.contains("DataVersion"));
        assertEquals(1, root.getCompound("data").getInt("id"));

        data.id = 2;
        data.fail = true;
        data.setDirty();
        data.save(file);
        assertTrue(data.isDirty());
        assertArrayEquals(original, Files.readAllBytes(file.toPath()));

        data.fail = false;
        data.save(file);
        assertFalse(data.isDirty());
        assertEquals(2, NbtIo.readCompressed(file).getCompound("data").getInt("id"));
        try (var files = Files.list(directory))
        {
            assertEquals(1, files.count());
        }
    }

    @Test
    void usesFreshRootAndPreservesOtherOwnersData()
    {
        final CompoundTag payload = new CompoundTag();
        payload.putInt("id", 123);
        assertSame(payload, ColonySavedData.payload(new CompoundTag(), payload));
        final CompoundTag extra = new CompoundTag();
        extra.putString("custom", "untouched");
        assertSame(extra, ColonySavedData.payload(extra, payload));
        assertEquals(123, extra.getInt("id"));
        assertEquals("untouched", extra.getString("custom"));
    }

    private static final class Sample extends ColonySavedData
    {
        private boolean fail;
        private int id = 1;

        @Override
        public CompoundTag save(final CompoundTag tag)
        {
            tag.putInt("id", id);
            if (fail) throw new IllegalStateException("Intentional incomplete colony snapshot");
            return tag;
        }
    }
}
