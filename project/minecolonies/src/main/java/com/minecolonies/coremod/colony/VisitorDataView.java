package com.minecolonies.coremod.colony;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.IVisitorViewData;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * View data for visitors
 */
public class VisitorDataView extends CitizenDataView implements IVisitorViewData
{
    /**
     * The recruitment costs
     */
    private ItemStack recruitmentCosts;

    /**
     * Texture UUID.
     */
    private UUID textureUUID;

    /**
     * Cached player info for custom texture.
     */
    private Skin skin;

    /** An asynchronous texture callback must not retain a colony view or affect a replacement visitor. */
    private static final class Skin
    {
        private volatile ResourceLocation texture;

        private Skin(final UUID id)
        {
            texture = DefaultPlayerSkin.getDefaultSkin(id);
            Minecraft.getInstance().getSkinManager().registerSkins(new GameProfile(id, "mcoltexturequery"),
              (type, location, profile) -> {
                  if (type == MinecraftProfileTexture.Type.SKIN) texture = location;
              }, true);
        }
    }

    /**
     * Create a CitizenData given an ID. Used as a super-constructor or during loading.
     *
     * @param id     ID of the Citizen.
     * @param colony Colony the Citizen belongs to.
     */
    public VisitorDataView(final int id, final IColonyView colony)
    {
        super(id, colony);
    }

    @Override
    public void deserialize(@NotNull final FriendlyByteBuf buf)
    {
        super.deserialize(buf);
        recruitmentCosts = buf.readItem();
        final int quantity = buf.readInt();
        if (!recruitmentCosts.isEmpty()) recruitmentCosts.setCount(Math.max(0, quantity));
        final UUID next = buf.readBoolean() ? buf.readUUID() : null;
        if (!java.util.Objects.equals(textureUUID, next))
        {
            textureUUID = next;
            skin = null;
        }
    }

    @Override
    public ItemStack getRecruitCost()
    {
        return recruitmentCosts;
    }

    @Override
    public ResourceLocation getCustomTexture()
    {
        if (textureUUID == null) return null;
        if (skin == null) skin = new Skin(textureUUID);
        return skin.texture;
    }
}
