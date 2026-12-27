package com.minecolonies.coremod.network.messages.server;

import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.network.IMessage;
import com.minecolonies.coremod.blocks.BlockPlantationField;
import com.minecolonies.coremod.colony.workorders.WorkOrderPlantationField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Message to request a work order for a plantation field.
 */
public class PlantationFieldBuildRequestMessage implements IMessage
{
    /**
     * The id of the building.
     */
    private BlockPos pos;

    /**
     * The display name of the decoration.
     */
    private String packName;

    /**
     * The name of the decoration.
     */
    private String path;

    /**
     * The rotation.
     */
    private Rotation rotation;

    /**
     * If mirrored.
     */
    private boolean mirror;

    /**
     * The dimension.
     */
    private ResourceKey<Level> dimension;

    /**
     * Type of workorder.
     */
    private WorkOrderType workOrderType;

    /**
     * The builder, or ZERO to auto-assign.
     */
    private BlockPos builder;

    /**
     * Empty constructor used when registering the
     */
    public PlantationFieldBuildRequestMessage()
    {
        super();
    }

    /**
     * Creates a build request for a plantation field.
     *
     * @param pos       the position of it.
     * @param packName  pack name.
     * @param path      blueprint path.
     * @param dimension the dimension we're executing on.
     */
    public PlantationFieldBuildRequestMessage(
      final WorkOrderType workOrderType,
      @NotNull final BlockPos pos,
      final String packName,
      final String path,
      final ResourceKey<Level> dimension,
      final Rotation rotation,
      final boolean mirror,
      final BlockPos builder)
    {
        super();
        this.workOrderType = workOrderType;
        this.pos = pos;
        this.packName = packName;
        this.path = path;
        this.dimension = dimension;
        this.rotation = rotation;
        this.mirror = mirror;
        this.builder = builder;
    }

    @Override
    public void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(this.workOrderType.ordinal());
        buf.writeBlockPos(this.pos);
        buf.writeUtf(this.packName);
        buf.writeUtf(this.path);
        buf.writeUtf(this.dimension.location().toString());
        buf.writeBoolean(this.mirror);
        buf.writeInt(this.rotation.ordinal());
        buf.writeBlockPos(this.builder);
    }

    @Override
    public void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        this.workOrderType = WorkOrderType.values()[buf.readInt()];
        this.pos = buf.readBlockPos();
        this.packName = buf.readUtf(32767);
        this.path = buf.readUtf(32767);
        this.dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(buf.readUtf(32767)));
        this.mirror = buf.readBoolean();
        this.rotation = Rotation.values()[buf.readInt()];
        this.builder = buf.readBlockPos();
    }

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return LogicalSide.SERVER;
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        PlanWorkOrderRequest.toggle(ctxIn.getSender(), dimension, pos, packName, path, builder, WorkOrderPlantationField.class,
          (plan, name) ->
          {
              final BlockState anchor = plan.getRawBlockState(plan.getPrimaryBlockOffset());
              final WorkOrderType type = anchor != null && !(anchor.getBlock() instanceof BlockPlantationField) ? WorkOrderType.BUILD : workOrderType;
              return WorkOrderPlantationField.create(type, packName, path, name, pos, rotation.ordinal(), mirror, 0);
          });
    }
}
