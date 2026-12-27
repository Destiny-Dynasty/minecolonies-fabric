package com.minecolonies.coremod.event;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.research.IGlobalResearchTree;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.crafting.CustomRecipeManager;
import com.minecolonies.coremod.compatibility.CraftingTagAuditor;
import com.minecolonies.coremod.datalistener.QuestJsonListener;
import com.minecolonies.coremod.network.messages.client.UpdateClientWithCompatibilityMessage;
import com.minecolonies.coremod.util.FurnaceRecipes;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.minecolonies.fabric.client.event.RecipesUpdatedEvent;
import com.minecolonies.fabric.event.OnDatapackSyncEvent;
import com.minecolonies.fabric.event.server.ServerStartedEvent;
import com.minecolonies.fabric.event.SubscribeEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Handles synching of custom datapack and compatibility data from server to client (and initial population
 * for the server in both single-player and dedicated).
 *
 * As of Forge 36.2.4, at least, events happen in this order:
 *
 * For Single Player, on startup:
 *  -- JsonReloadListeners, TagsUpdatedEvent, FMLServerAboutToStart, FMLServerStarted, OnDatapackSyncEvent, RecipesUpdatedEvent
 * For Dedicated Server, on startup:
 *  -- JsonReloadListeners, TagsUpdatedEvent, FMLServerAboutToStart, FMLServerStarted
 * For Remote Client, on login:
 *  -- OnDatapackSyncEvent [server], PlayerLoggedInEvent [server], RecipesUpdatedEvent [client], TagsUpdatedEvent [client]
 * On /reload:
 *  -- JsonReloadListeners, TagsUpdatedEvent [server], OnDatapackSyncEvent [server], TagsUpdatedEvent [remote client], RecipesUpdatedEvent [client]
 */
public class DataPackSyncEventHandler
{
    /**
     * Events subscribed on both client and server (but mostly for server-side events).
     */
    public static class ServerEvents
    {
        /**
         * Updates internal caches of vanilla recipes and tags.
         * This is only called server-side, after JsonReloadListeners have finished.
         *
         * @param server The server.
         */
        private static void discoverCompatLists(@NotNull final MinecraftServer server)
        {
            FurnaceRecipes.getInstance().loadRecipes(server.getRecipeManager(), server.overworld());
            IMinecoloniesAPI.getInstance().getColonyManager().getCompatibilityManager().discover(server.getRecipeManager(), server.overworld());
            CustomRecipeManager.getInstance().resolveTemplates();
            CustomRecipeManager.getInstance().buildLootData(server.getLootData(), server.overworld());
        }

        /**
         * Send custom sync packets to the given player.
         *
         * @param player    the player to send the sync packets to.
         * @param compatMsg a cached copy of this message, to avoid rebuilding it for each player.
         */
        private static void sendPackets(final java.util.List<ServerPlayer> recipients)
        {
            if (recipients.isEmpty()) return;
            Network.getNetwork().sendToPlayers(new UpdateClientWithCompatibilityMessage(true), recipients);
            CustomRecipeManager.getInstance().sendCustomRecipeManagerPackets(recipients);
            IGlobalResearchTree.getInstance().sendGlobalResearchTreePackets(recipients);
            QuestJsonListener.sendGlobalQuestPackets(recipients);
        }

        /**
         * This event fires on server-side both at initial world load and whenever a new player
         * joins the server (with getPlayer() != null), and also on datapack reload (with null).
         * Note that at this point the client has not yet received the recipes/tags.
         *
         * @param event {@link com.minecolonies.fabric.event.OnDatapackSyncEvent}
         */
        @SubscribeEvent
        public static void onDataPackSync(final OnDatapackSyncEvent event)
        {
            final CustomRecipeManager recipeManager = CustomRecipeManager.getInstance();
            final MinecraftServer server = event.getPlayerList().getServer();
            final GameProfile owner = server.getSingleplayerProfile();

            if (event.getPlayer() == null)
            {
                discoverCompatLists(server);
                for (final var level : server.getAllLevels())
                {
                    for (final var colony : IMinecoloniesAPI.getInstance().getColonyManager().getColonies(level))
                    {
                        colony.getQuestManager().onWorldLoad();
                    }
                }
                sendPackets(event.getPlayerList().getPlayers().stream()
                  .filter(player -> !player.getGameProfile().equals(owner)).toList());
            }
            else if (!event.getPlayer().getGameProfile().equals(owner))
            {
                sendPackets(java.util.List.of(event.getPlayer()));
            }

            if (MineColonies.getConfig().getServer().auditCraftingTags.get() &&
                    (event.getPlayer() == null || event.getPlayerList().getPlayers().isEmpty()))
            {
                CraftingTagAuditor.doRecipeAudit(server, recipeManager);
            }
        }

        /**
         * Fires on a server side only, when the server has started.
         * This event is the first reliable point for server-only parsing of available smelting recipes, which are
         * required for FurnaceRecipes and CompatibilityManager.discoverOres and .discoverFood.
         *
         * @param event {@link ServerStartedEvent}
         */
        @SubscribeEvent
        public static void onServerStarted(@NotNull final ServerStartedEvent event)
        {
            discoverCompatLists(event.getServer());
        }
    }

    /**
     * Events subscribed on client-side only.
     */
    public static class ClientEvents
    {
        /**
         * Fired when the recipes are synched to client.  This happens after the {@link OnDatapackSyncEvent}.
         *
         * @param event {@link RecipesUpdatedEvent}
         */
        @SubscribeEvent
        public static void onRecipesLoaded(@NotNull final RecipesUpdatedEvent event)
        {
            final IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            final GameProfile owner = server == null ? null : server.getSingleplayerProfile();

            if (owner != null && Minecraft.getInstance().player != null && owner.equals(Minecraft.getInstance().player.getGameProfile()))
            {
                // don't need to update on single player, this already happened "server-side".
                return;
            }

            FurnaceRecipes.getInstance().loadRecipes(event.getRecipeManager(), Minecraft.getInstance().level);
        }
    }
}
