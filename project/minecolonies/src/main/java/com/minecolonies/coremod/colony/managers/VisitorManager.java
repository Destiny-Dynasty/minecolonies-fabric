package com.minecolonies.coremod.colony.managers;

import com.minecolonies.coremod.colony.buildings.modules.TavernBuildingModule;
import com.minecolonies.api.colony.ICivilianData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IVisitorData;
import com.minecolonies.api.colony.managers.interfaces.IVisitorManager;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.citizen.AbstractCivilianEntity;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.VisitorData;
import com.minecolonies.coremod.entity.citizen.VisitorCitizen;
import com.minecolonies.coremod.network.messages.client.colony.ColonyVisitorViewDataMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.minecolonies.api.util.constant.Constants.SLIGHTLY_UP;
import static com.minecolonies.api.util.constant.PathingConstants.HALF_A_BLOCK;

/**
 * Manages all visiting entities to the colony
 */
public class VisitorManager implements IVisitorManager
{
    /**
     * NBT Tags
     */
    public static String TAG_VISIT_MANAGER = "visitManager";
    public static String TAG_VISITORS      = "visitors";
    public static String TAG_NEXTID        = "nextID";

    /**
     * Map with visitor ID and data
     */
    private Map<Integer, IVisitorData> visitorMap = new HashMap<>();

    /**
     * Whether this manager is dirty and needs re-serialize
     */
    private boolean isDirty = false;

    /**
     * The colony of the manager.
     */
    private final IColony colony;

    /**
     * The next free ID
     */
    private int nextVisitorID = -1;

    public VisitorManager(final IColony colony)
    {
        this.colony = colony;
    }

    @Override
    public void registerCivilian(final AbstractCivilianEntity visitor)
    {
        final IVisitorData data = visitorMap.get(visitor.getCivilianID());
        final AbstractEntityCitizen existing = data == null ? null : data.getEntity().orElse(null);
        if (visitor.getCivilianID() == 0 || data == null || !visitor.isAlive() || visitor.level() != colony.getWorld()
              || (existing != null && existing != visitor && existing.isAlive())
              || (data instanceof VisitorData guest && !guest.acceptsEntity(visitor.getUUID())))
        {
            visitor.remove(Entity.RemovalReason.DISCARDED);
            return;
        }
        // setEntity initializes the visitor as well.
        if (existing != visitor) data.setEntity(visitor);
    }

    @Override
    public void unregisterCivilian(final AbstractCivilianEntity entity)
    {
        final IVisitorData data = visitorMap.get(entity.getCivilianID());
        if (data != null && data.getEntity().orElse(null) == entity) data.setEntity(null);
    }

    @Override
    public void read(@NotNull final CompoundTag compound)
    {
        for (final IVisitorData previous : visitorMap.values())
        {
            previous.getEntity().ifPresent(entity -> entity.remove(Entity.RemovalReason.DISCARDED));
        }
        visitorMap.clear();
        nextVisitorID = -1;
        if (compound.contains(TAG_VISIT_MANAGER))
        {
            final CompoundTag visitorManagerNBT = compound.getCompound(TAG_VISIT_MANAGER);
            final ListTag citizenList = visitorManagerNBT.getList(TAG_VISITORS, Tag.TAG_COMPOUND);
            for (final Tag citizen : citizenList)
            {
                final IVisitorData data = VisitorData.loadVisitorFromNBT(colony, (CompoundTag) citizen);
                if (data.getId() < 0)
                {
                    visitorMap.put(data.getId(), data);
                    nextVisitorID = Math.min(nextVisitorID, data.getId() - 1);
                }
            }

            nextVisitorID = Math.min(nextVisitorID, visitorManagerNBT.getInt(TAG_NEXTID));
        }
        markDirty();
    }

    @Override
    public void write(@NotNull final CompoundTag compoundNBT)
    {
        final CompoundTag visitorManagerNBT = new CompoundTag();

        final ListTag citizenList = new ListTag();
        for (Map.Entry<Integer, IVisitorData> entry : visitorMap.entrySet())
        {
            citizenList.add(entry.getValue().serializeNBT());
        }

        visitorManagerNBT.put(TAG_VISITORS, citizenList);
        visitorManagerNBT.putInt(TAG_NEXTID, nextVisitorID);
        compoundNBT.put(TAG_VISIT_MANAGER, visitorManagerNBT);
    }

    @Override
    public void sendPackets(@NotNull final Set<ServerPlayer> closeSubscribers, @NotNull final Set<ServerPlayer> newSubscribers)
    {
        final boolean full = isDirty;
        final Set<ServerPlayer> refresh = full ? ColonyAudience.all(closeSubscribers, newSubscribers) : newSubscribers;
        if (!refresh.isEmpty())
        {
            // An empty refresh is significant: it removes the last visitor on the client.
            Network.getNetwork().sendToPlayers(new ColonyVisitorViewDataMessage(colony, new HashSet<>(visitorMap.values()), true), refresh);
        }

        Set<IVisitorData> changed = null;
        for (final IVisitorData data : visitorMap.values())
        {
            if (!full && data.isDirty())
            {
                if (changed == null) changed = new HashSet<>();
                changed.add(data);
            }
            data.clearDirty();
        }
        if (changed != null)
        {
            final Set<ServerPlayer> existing = ColonyAudience.existing(closeSubscribers, newSubscribers);
            if (!existing.isEmpty()) Network.getNetwork().sendToPlayers(new ColonyVisitorViewDataMessage(colony, changed, false), existing);
        }
        clearDirty();
    }

    @NotNull
    @Override
    public Map<Integer, ICivilianData> getCivilianDataMap()
    {
        return Collections.unmodifiableMap(visitorMap);
    }

    @Override
    public IVisitorData getCivilian(final int citizenId)
    {
        return visitorMap.get(citizenId);
    }

    @Override
    public <T extends IVisitorData> T getVisitor(int citizenId)
    {
        return (T) visitorMap.get(citizenId);
    }

    @Override
    public IVisitorData spawnOrCreateCivilian(ICivilianData data, final Level world, final BlockPos spawnPos, final boolean force)
    {
        if (world == null || world != colony.getWorld()
              || (data != null && (visitorMap.get(data.getId()) != data || data.getEntity().filter(Entity::isAlive).isPresent()))
              || !WorldUtil.isEntityBlockLoaded(world, spawnPos))
        {
            return (IVisitorData) data;
        }

        if (data == null)
        {
            data = createAndRegisterCivilianData();
        }

        VisitorCitizen citizenEntity = (VisitorCitizen) ModEntities.VISITOR.create(colony.getWorld());

        if (citizenEntity == null)
        {
            return (IVisitorData) data;
        }

        citizenEntity.setPos(spawnPos.getX() + HALF_A_BLOCK, spawnPos.getY() + SLIGHTLY_UP, spawnPos.getZ() + HALF_A_BLOCK);
        if (!world.addFreshEntity(citizenEntity) || !citizenEntity.isAlive()) return (IVisitorData) data;
        if (data instanceof VisitorData guest) guest.authorizeSpawn(citizenEntity.getUUID());

        citizenEntity.getCitizenColonyHandler().registerWithColony(data.getColony().getID(), data.getId());

        return (IVisitorData) data;
    }

    @Override
    public IVisitorData createAndRegisterCivilianData()
    {
        markDirty();
        final IVisitorData data = new VisitorData(nextVisitorID--, colony);
        data.initForNewCivilian();
        visitorMap.put(data.getId(), data);
        return data;
    }

    @Override
    public void removeCivilian(@NotNull final ICivilianData citizen)
    {
        if (citizen == null || visitorMap.get(citizen.getId()) != citizen) return;
        final IVisitorData data = visitorMap.remove(citizen.getId());
        data.getEntity().ifPresent(entity -> entity.remove(Entity.RemovalReason.DISCARDED));
        data.setEntity(null);
        final var home = data.getHomeBuilding();
        if (home != null && home.hasModule(TavernBuildingModule.class))
        {
            home.getFirstModuleOccurance(TavernBuildingModule.class).removeCitizen(data.getId());
        }
        markDirty();
    }

    @Override
    public void markDirty()
    {
        this.isDirty = true;
    }

    @Override
    public void clearDirty()
    {
        this.isDirty = false;
    }

    @Override
    public void onColonyTick(final IColony colony)
    {
        if (colony.hasTownHall())
        {
            for (final IVisitorData data : visitorMap.values())
            {
                data.updateEntityIfNecessary();
            }
        }
    }
}
