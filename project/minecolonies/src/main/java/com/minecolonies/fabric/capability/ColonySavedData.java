package com.minecolonies.fabric.capability;

import com.minecolonies.api.util.Log;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.saveddata.SavedData;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Vanilla 1.20.1 SavedData envelope, written beside the destination before replacing it. */
abstract class ColonySavedData extends SavedData
{
    @Override
    public final void save(final File file)
    {
        if (!isDirty()) return;
        Path temporary = null;
        try
        {
            final CompoundTag root = new CompoundTag();
            root.put("data", save(new CompoundTag()));
            NbtUtils.addCurrentDataVersion(root);
            final Path target = file.toPath().toAbsolutePath();
            temporary = Files.createTempFile(target.getParent(), file.getName(), ".tmp");
            NbtIo.writeCompressed(root, temporary.toFile());
            try
            {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (final AtomicMoveNotSupportedException ignored)
            {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
            setDirty(false);
        }
        catch (final IOException | RuntimeException failure)
        {
            setDirty();
            Log.getLogger().error("Could not save {}. Will retry on the next world save.", file, failure);
        }
        finally
        {
            if (temporary != null)
            {
                try
                {
                    Files.deleteIfExists(temporary);
                }
                catch (final IOException failure)
                {
                    Log.getLogger().warn("Could not remove temporary save {}", temporary, failure);
                }
            }
        }
    }

    /** The provider gives us a new root on each save. Use it directly for the vanilla empty destination. */
    protected static CompoundTag payload(final CompoundTag destination, final CompoundTag fresh)
    {
        return destination.isEmpty() ? fresh : destination.merge(fresh);
    }
}
