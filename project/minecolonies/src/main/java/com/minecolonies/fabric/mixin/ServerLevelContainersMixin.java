package com.minecolonies.fabric.mixin;

import com.minecolonies.fabric.inventory.ContainerUpdateHooks;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The inventory index shares the server dimension's lifetime. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelContainersMixin implements ContainerUpdateHooks.Holder
{
    @Unique
    private final ContainerUpdateHooks minecolonies$containerIndex = new ContainerUpdateHooks();

    @Override
    public ContainerUpdateHooks minecolonies$containers()
    {
        return minecolonies$containerIndex;
    }
}
