package com.minecolonies.coremod.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IVisitorData;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.SchematicTagConstants.TAG_SITTING;

/**
 * Data for visitors
 */
public class VisitorData extends CitizenData implements IVisitorData
{
    /**
     * Recruit nbt tag
     */
    private static final String TAG_RECRUIT_COST = "rcost";
    private static final String TAG_RECRUIT_COST_QTY = "rcostqty";

    /**
     * The position the citizen is sitting at
     */
    private BlockPos sittingPosition = BlockPos.ZERO;

    /**
     * The recruitment level, used for stats/equipment and costs
     */
    private ItemStack recruitCost = ItemStack.EMPTY;

    /**
     * Texture UUID.
     */
    private UUID textureUUID;

    /**
     * Create a CitizenData given an ID. Used as a super-constructor or during loading.
     *
     * @param id     ID of the Citizen.
     * @param colony Colony the Citizen belongs to.
     */
    public VisitorData(final int id, final IColony colony)
    {
        super(id, colony);
    }

    @Override
    public CompoundTag serializeNBT()
    {
        CompoundTag compoundNBT = super.serializeNBT();
        CompoundTag item = new CompoundTag();
        priceItem().save(item);
        compoundNBT.put(TAG_RECRUIT_COST, item);
        compoundNBT.putInt(TAG_RECRUIT_COST_QTY, recruitCost.getCount());
        BlockPosUtil.write(compoundNBT, TAG_SITTING, sittingPosition);
        if (textureUUID != null)
        {
            compoundNBT.putUUID(TAG_TEXTURE_UUID, textureUUID);
        }
        return compoundNBT;
    }

    @Override
    public void deserializeNBT(final CompoundTag nbtTagCompound)
    {
        super.deserializeNBT(nbtTagCompound);
        textureUUID = null;
        sittingPosition = BlockPosUtil.read(nbtTagCompound, TAG_SITTING);
        final int quantity = nbtTagCompound.getInt(TAG_RECRUIT_COST_QTY);
        final CompoundTag item = nbtTagCompound.getCompound(TAG_RECRUIT_COST);
        // Older saves also wrote quantity as a signed byte and can wrap at 128.
        if (quantity > Byte.MAX_VALUE && item.getByte("Count") <= 0)
        {
            final CompoundTag repaired = item.copy();
            repaired.putByte("Count", (byte) 1);
            recruitCost = ItemStack.of(repaired);
        }
        else recruitCost = ItemStack.of(item);
        if (!recruitCost.isEmpty() && nbtTagCompound.contains(TAG_RECRUIT_COST_QTY)) recruitCost.setCount(Math.max(0, quantity));
        if (nbtTagCompound.contains(TAG_TEXTURE_UUID))
        {
            this.textureUUID = nbtTagCompound.getUUID(TAG_TEXTURE_UUID);
        }
    }

    @Override
    public void setRecruitCosts(final ItemStack item)
    {
        this.recruitCost = item;
    }

    @Override
    public ItemStack getRecruitCost()
    {
        return recruitCost;
    }

    /** Both NBT and vanilla's item packet use a signed byte. The actual price travels separately. */
    private ItemStack priceItem()
    {
        return recruitCost.getCount() > Byte.MAX_VALUE ? recruitCost.copyWithCount(1) : recruitCost;
    }

    /**
     * Loads this citizen data from nbt
     *
     * @param colony colony to load for
     * @param nbt    nbt compound to read from
     * @return new CitizenData
     */
    public static IVisitorData loadVisitorFromNBT(final IColony colony, final CompoundTag nbt)
    {
        final IVisitorData data = new VisitorData(nbt.getInt(TAG_ID), colony);
        data.deserializeNBT(nbt);
        return data;
    }

    @Override
    public void serializeViewNetworkData(@NotNull final FriendlyByteBuf buf)
    {
        super.serializeViewNetworkData(buf);
        buf.writeItem(priceItem());
        buf.writeInt(recruitCost.getCount());
        if (textureUUID == null)
        {
            buf.writeBoolean(false);
        }
        else
        {
            buf.writeBoolean(true);
            buf.writeUUID(textureUUID);
        }
    }

    @Override
    public BlockPos getSittingPosition()
    {
        return sittingPosition;
    }

    @Override
    public void setSittingPosition(final BlockPos pos)
    {
        this.sittingPosition = pos;
    }

    @Override
    public void updateEntityIfNecessary()
    {
        final Entity current = getEntity().orElse(null);
        if (current != null && current.isAlive()) return;
        if (getColony().getWorld() == null) return;
        if (!BlockPos.ZERO.equals(getLastPosition()) && WorldUtil.isEntityBlockLoaded(getColony().getWorld(), getLastPosition()))
        {
            getColony().getVisitorManager().spawnOrCreateCivilian(this, getColony().getWorld(), getLastPosition(), true);
        }
        else if (getHomeBuilding() != null)
        {
            if (WorldUtil.isEntityBlockLoaded(getColony().getWorld(), getHomeBuilding().getID()))
            {
                final BlockPos spawnPos = BlockPosUtil.findSpawnPosAround(getColony().getWorld(), getHomeBuilding().getID());
                if (spawnPos != null)
                {
                    getColony().getVisitorManager().spawnOrCreateCivilian(this, getColony().getWorld(), spawnPos, true);
                }
            }
        }
    }

    @Override
    public void applyResearchEffects()
    {
        // no research effects for now
    }

    @Override
    public void setCustomTexture(final UUID texture)
    {
        this.textureUUID = texture;
    }

    @Override
    public boolean hasCustomTexture()
    {
        return textureUUID != null;
    }
}
