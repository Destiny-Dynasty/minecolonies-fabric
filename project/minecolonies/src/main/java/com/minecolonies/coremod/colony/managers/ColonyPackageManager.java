package com.minecolonies.coremod.colony.managers;

import com.minecolonies.api.colony.permissions.Rank;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.api.colony.managers.interfaces.IColonyPackageManager;
import com.minecolonies.api.colony.workorders.IWorkManager;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.ColonyView;
import com.minecolonies.coremod.colony.permissions.Permissions;
import com.minecolonies.coremod.network.messages.PermissionsMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewWorkOrderMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import com.minecolonies.api.util.WorldUtil;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.minecolonies.api.util.constant.ColonyConstants.UPDATE_STATE_INTERVAL;
import static com.minecolonies.api.util.constant.Constants.TICKS_HOUR;

public class ColonyPackageManager implements IColonyPackageManager
{
    /**
     * List of players close to the colony receiving updates. Populated by chunk entry events
     */
    @NotNull
    private final Set<ServerPlayer> closeSubscribers = new HashSet<>();

    /**
     * List of players with global permissions, like receiving important messages from far away. Populated on player login and logoff.
     */
    private final Set<ServerPlayer> importantColonyPlayers = new HashSet<>();

    /**
     * New subscribers which havent received a view yet.
     */
    private final Set<ServerPlayer> newSubscribers = new HashSet<>();

    /**
     * Variables taking care of updating the views.
     */
    private boolean isDirty = false;

    /**
     * Amount of ticks passed.
     */
    private int ticksPassed = 0;

    /**
     * The last contact in hours.
     */
    private int lastContactInHours = 0;

    /**
     * The colony of the manager.
     */
    private final Colony colony;

    /**
     * Creates the ColonyPackageManager for a colony.
     *
     * @param colony the colony.
     */
    public ColonyPackageManager(final Colony colony)
    {
        this.colony = colony;
    }

    @Override
    public int getLastContactInHours()
    {
        return lastContactInHours;
    }

    @Override
    public void setLastContactInHours(final int lastContactInHours)
    {
        this.lastContactInHours = lastContactInHours;
    }

    @Override
    public Set<ServerPlayer> getCloseSubscribers()
    {
        return closeSubscribers;
    }

    @Override
    public void updateSubscribers()
    {
        final Level world = colony.getWorld();
        // If the world or server is null, don't try to update the closeSubscribers this tick.
        if (world == null || world.getServer() == null)
        {
            return;
        }

        updateClosePlayers();
        updateColonyViews();
    }

    /**
     * Updates currently close players to the colony
     */
    private void updateClosePlayers()
    {
        for (final Iterator<ServerPlayer> iterator = closeSubscribers.iterator(); iterator.hasNext(); )
        {
            final ServerPlayer player = iterator.next();
            if (player.isAlive() && player.level() == colony.getWorld())
            {
                final var pos = player.chunkPosition();
                final LevelChunk loaded = WorldUtil.getLoadedChunk(player.serverLevel().getChunkSource(), pos.x, pos.z);
                if (loaded != null && CapabilityHooks.getOwningColony(loaded) == colony.getID()) continue;
            }
            iterator.remove();
            if (!importantColonyPlayers.contains(player)) newSubscribers.remove(player);
            colony.forgetVisitor(player);
        }
    }

    /**
     * Updates the away timer for the colony.
     */
    @Override
    public void updateAwayTime()
    {
        if (importantColonyPlayers.isEmpty())
        {
            if (ticksPassed >= TICKS_HOUR)
            {
                ticksPassed = 0;
                lastContactInHours++;
                colony.markDirty();
            }
            ticksPassed += UPDATE_STATE_INTERVAL;
        }
        else if (lastContactInHours != 0)
        {
            lastContactInHours = 0;
            ticksPassed = 0;
            colony.markDirty();
        }
    }

    /**
     * Update the closeSubscribers of the colony.
     */
    public void updateColonyViews()
    {
        final Permissions permissions = colony.getPermissions();
        if (permissions.isDirty() && colony.getWorld() != null && colony.getWorld().getServer() != null)
        {
            // Rank edits and revocations also affect players in other dimensions.
            for (final ServerPlayer player : colony.getWorld().getServer().getPlayerList().getPlayers())
            {
                final Rank rank = permissions.getRank(player);
                if (permissions.hasPermission(rank, Action.CAN_KEEP_COLONY_ACTIVE_WHILE_AWAY)
                      || permissions.hasPermission(rank, Action.RECEIVE_MESSAGES_FAR_AWAY))
                {
                    addImportantColonyPlayer(player);
                }
                else if (importantColonyPlayers.contains(player))
                {
                    removeImportantColonyPlayer(player);
                }
            }
        }

        if (!closeSubscribers.isEmpty() || !newSubscribers.isEmpty())
        {
            //  Send each type of update packet as appropriate:
            //      - To close Subscribers if the data changes
            //      - To New Subscribers even if it hasn't changed

            //ColonyView
            sendColonyViewPackets();

            //Permissions
            sendPermissionsPackets();

            //WorkOrders
            sendWorkOrderPackets();

            colony.getCitizenManager().sendPackets(closeSubscribers, newSubscribers);
            colony.getVisitorManager().sendPackets(closeSubscribers, newSubscribers);
            colony.getBuildingManager().sendPackets(closeSubscribers, newSubscribers);
            colony.getResearchManager().sendPackets(closeSubscribers, newSubscribers);
        }

        // clearDirty() on a citizen can schedule the next delayed update.
        // Do not clear a new notification raised during that pass.
        isDirty = false;
        colony.getPermissions().clearDirty();
        colony.getBuildingManager().clearDirty();
        colony.getCitizenManager().clearDirty();
        colony.getVisitorManager().clearDirty();
        colony.getResearchManager().clearDirty();
        newSubscribers.clear();
    }

    @Override
    public void sendColonyViewPackets()
    {
        final boolean changed = isDirty || colony.getRequestManager().isDirty() || colony.isTicketedChunksDirty();
        if (!changed && newSubscribers.isEmpty()) return;
        if (closeSubscribers.isEmpty() && newSubscribers.isEmpty()) return;

        if (changed)
        {
            final Set<ServerPlayer> existing = ColonyAudience.existing(closeSubscribers, newSubscribers);
            if (!existing.isEmpty()) Network.getNetwork().sendToPlayers(new ColonyViewMessage(colony, false), existing);
        }
        if (!newSubscribers.isEmpty())
        {
            Network.getNetwork().sendToPlayers(new ColonyViewMessage(colony, true), newSubscribers);
        }
        colony.getRequestManager().setDirty(false);
        colony.clearTicketedChunksDirty();
    }

    @Override
    public void sendPermissionsPackets()
    {
        final Permissions permissions = colony.getPermissions();
        final Set<ServerPlayer> players = permissions.isDirty()
          ? ColonyAudience.all(closeSubscribers, newSubscribers) : newSubscribers;
        if (players.isEmpty()) return;
        if (players.size() == 1)
        {
            final ServerPlayer player = players.iterator().next();
            Network.getNetwork().sendToPlayer(new PermissionsMessage.View(colony, permissions.getRank(player)), player);
            return;
        }

        // The only viewer-specific field in this packet is the rank.
        final Map<Rank, List<ServerPlayer>> audiences = new IdentityHashMap<>();
        for (final ServerPlayer player : players)
        {
            audiences.computeIfAbsent(permissions.getRank(player), rank -> new ArrayList<>()).add(player);
        }
        audiences.forEach((rank, audience) -> Network.getNetwork().sendToPlayers(new PermissionsMessage.View(colony, rank), audience));
    }

    @Override
    public void sendWorkOrderPackets()
    {
        final IWorkManager workManager = colony.getWorkManager();
        final Set<ServerPlayer> players = workManager.isDirty()
          ? ColonyAudience.all(closeSubscribers, newSubscribers) : newSubscribers;
        if (players.isEmpty()) return;
        Network.getNetwork().sendToPlayers(new ColonyViewWorkOrderMessage(colony, new ArrayList<>(workManager.getWorkOrders().values())), players);
        workManager.setDirty(false);
    }

    @Override
    public void setDirty()
    {
        this.isDirty = true;
    }

    @Override
    public void addCloseSubscriber(@NotNull final ServerPlayer subscriber)
    {
        if (closeSubscribers.add(subscriber))
        {
            newSubscribers.add(subscriber);
            updateColonyViews();
        }
    }

    @Override
    public void removeCloseSubscriber(@NotNull final ServerPlayer player)
    {
        newSubscribers.remove(player);
        closeSubscribers.remove(player);
        colony.forgetVisitor(player);
    }

    /**
     * On login we're adding global subscribers.
     */
    @Override
    public void addImportantColonyPlayer(@NotNull final ServerPlayer subscriber)
    {
        if (importantColonyPlayers.add(subscriber) && !closeSubscribers.contains(subscriber))
        {
            newSubscribers.add(subscriber);
        }
    }

    /**
     * On logoff we're removing global subscribers.
     */
    @Override
    public void removeImportantColonyPlayer(@NotNull final ServerPlayer subscriber)
    {
        importantColonyPlayers.remove(subscriber);
        if (!closeSubscribers.contains(subscriber)) newSubscribers.remove(subscriber);
    }

    /**
     * Returns the list of online global subscribers of the colony.
     */
    @Override
    public Set<ServerPlayer> getImportantColonyPlayers()
    {
        return importantColonyPlayers;
    }
}
