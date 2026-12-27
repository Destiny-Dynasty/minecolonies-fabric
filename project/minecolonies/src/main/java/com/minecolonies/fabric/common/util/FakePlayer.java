package com.minecolonies.fabric.common.util;

import net.minecraft.server.level.ServerLevel;

import com.mojang.authlib.GameProfile;

/** Server player identity used for worker actions that require a player context. */
public class FakePlayer extends net.fabricmc.fabric.api.entity.FakePlayer
{
    public FakePlayer(final ServerLevel level, final GameProfile profile)
    {
        super(level, profile);
    }
}
