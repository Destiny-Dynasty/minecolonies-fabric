package com.minecolonies.fabric.network;

import com.minecolonies.coremod.entity.pathfinding.MNode;
import com.minecolonies.coremod.network.messages.client.colony.ColonyListMessage;
import com.minecolonies.coremod.util.ChunkCapData;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Typed boundary between common packet decoders and the Fabric client. This class has
 * no client-only signatures. The installed implementation is stateless and resolves
 * the current player and level on the client thread when each message is applied.
 */
public abstract class ClientMessageBridge
{
    private static volatile ClientMessageBridge instance;

    protected static void install(final ClientMessageBridge client)
    {
        instance = client;
    }

    /** Absent on a dedicated server, including when GameTests drain a simulated client queue. */
    @Nullable
    public static ClientMessageBridge get()
    {
        return instance;
    }

    public abstract boolean isClientWorldEmpty();

    public abstract void openReactivationWindow(BlockPos pos);

    public abstract void send(ResourceLocation channel, FriendlyByteBuf buffer);

    public abstract void handleColonyViewMessage(int colonyId, FriendlyByteBuf colonyBuffer, boolean isNewSubscription,
      ResourceKey<Level> dimension);

    public abstract void handleColonyListMessage(List<ColonyListMessage.ColonyInfo> colonies);

    public abstract void handleColonyViewRemoveCitizenMessage(int colonyId, int citizenId);

    public abstract void handleOpenCitizenWindowMessage(int colonyId, int citizenId, ResourceKey<Level> dimension);

    public abstract void handleOpenTownHallWindowMessage(BlockPos pos, boolean registeredBuilding, boolean openInventory);

    public abstract void handleColonyViewRemoveBuildingMessage(int colonyId, BlockPos buildingId);

    public abstract void handleColonyViewRemoveWorkOrderMessage(int colonyId, int workOrderId);

    public abstract void handleUpdateChunkCapabilityMessage(ChunkCapData chunkCapData);

    public abstract void handleUpdateChunkRangeCapabilityMessage(List<ChunkCapData> caps);

    public abstract void handleUpdateClientWithCompatibilityMessage(FriendlyByteBuf buffer);

    public abstract void handleGlobalQuestSyncMessage(FriendlyByteBuf buffer);
    public abstract void handleGlobalResearchTreeMessage(FriendlyByteBuf buffer);
    public abstract void handleCustomRecipeManagerMessage(FriendlyByteBuf buffer);

    public abstract void handleOpenBuildWindowMessage(BlockPos pos, String packName, String path, Rotation rotation,
      boolean mirror, boolean plantation);

    public abstract void handleSaveStructureNBTMessage(CompoundTag compoundNBT, String fileName);

    public abstract void handleBlockParticleEffectMessage(BlockPos pos, BlockState block, int side);

    public abstract void handleCompostParticleMessage(BlockPos pos);

    public abstract void handleItemParticleEffectMessage(ItemStack stack, double posX, double posY, double posZ,
      double rotationPitch, double rotationYaw, double eyeHeight);

    public abstract void handleLocalizedParticleEffectMessage(ItemStack stack, double posX, double posY, double posZ);

    public abstract void handleCircleParticleEffectMessage(SimpleParticleType type, double posX, double posY, double posZ,
      int stage);

    public abstract void handleStreamParticleEffectMessage(SimpleParticleType type, double sPosX, double sPosY, double sPosZ,
      double ePosX, double ePosY, double ePosZ, int stage, int maxStage);

    public abstract void handleSleepingParticleMessage(double x, double y, double z);

    public abstract void handleVanillaParticleMessage(double x, double y, double z, SimpleParticleType type);

    public abstract void handleStopMusicMessage();

    public abstract void handlePlayAudioMessage(SoundEvent soundEvent, SoundSource category);

    public abstract void handlePlayMusicAtPosMessage(SoundEvent soundEvent, BlockPos pos, ResourceKey<Level> dimension,
      float volume, float pitch);

    public abstract void handlePlaySoundForCitizenMessage(int entityId, SoundEvent soundEvent, SoundSource soundSource,
      BlockPos pos, ResourceKey<Level> dimension, float volume, float pitch, int length, int repetitions);

    public abstract void handleSyncPathMessage(Set<MNode> visited, Set<MNode> notVisited, Set<MNode> path);

    public abstract void handleSyncPathReachedMessage(Set<BlockPos> reached);
}
