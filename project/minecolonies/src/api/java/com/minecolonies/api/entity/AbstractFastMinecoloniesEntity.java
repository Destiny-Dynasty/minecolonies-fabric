package com.minecolonies.api.entity;

import com.minecolonies.api.entity.pathfinding.IStuckHandlerEntity;
import com.minecolonies.api.util.EntityUtils;
import com.minecolonies.api.util.LookHandler;
import com.minecolonies.api.util.constant.ColonyConstants;
import com.minecolonies.fabric.common.util.ITeleporter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Special abstract minecolonies mob that overrides laggy vanilla behaviour.
 */
public abstract class AbstractFastMinecoloniesEntity extends PathfinderMob implements IStuckHandlerEntity
{
    /**
     * Whether this entity can be stuck for stuckhandling
     */
    private boolean canBeStuck = true;

    /**
     * Random update variance for this entity, used to spread out updates equalls
     */
    public final int randomVariance = ColonyConstants.rand.nextInt(20);

    /**
     * Cache fluid state
     */
    private boolean isInFluid = false;

    /**
     * Cache fire state
     */
    private boolean onFire = false;

    private static final EntityTypeTest<Entity, Entity> ALL_ENTITIES = EntityTypeTest.forClass(Entity.class);
    private static final Predicate<Entity> PUSHABLE = EntityUtils.pushableBy();
    private final List<Entity> entityPushCache = new ArrayList<>();

    /**
     * Create a new instance.
     *
     * @param type    from type.
     * @param worldIn the world.
     */
    protected AbstractFastMinecoloniesEntity(final EntityType<? extends PathfinderMob> type, final Level worldIn)
    {
        super(type, worldIn);
        lookControl = new LookHandler(this);
    }

    @Override
    public boolean canBeLeashed(Player player)
    {
        return false;
    }

    @Override
    public boolean canBeStuck()
    {
        return canBeStuck;
    }

    /**
     * Sets whether the entity currently can be stuck
     *
     * @param canBeStuck
     */
    public void setCanBeStuck(final boolean canBeStuck)
    {
        this.canBeStuck = canBeStuck;
    }

    public boolean checkBedExists()
    {
        return false;
    }

    @Override
    protected void removeFrost()
    {

    }

    @Override
    protected void tryAddFrost()
    {

    }

    @Override
    public void onInsideBubbleColumn(boolean down)
    {

    }

    @Override
    protected int decreaseAirSupply(final int supply)
    {
        return supply - 1;
    }

    @Override
    protected int increaseAirSupply(final int supply)
    {
        return supply + 1;
    }

    @Override
    protected void onChangedBlock(final BlockPos pos)
    {
        // This just tries to apply soulspeed or frostwalker
    }

    /**
     * Ignores cramming
     */
    @Override
    public void pushEntities()
    {
        final AABB box = getBoundingBox();
        if (level().isClientSide)
        {
            final List<? extends Player> players = level().players();
            for (int i = 0; i < players.size(); i++)
            {
                final Player player = players.get(i);
                if (player.isLocalPlayer() && !player.isRemoved() && box.intersects(player.getBoundingBox()) && PUSHABLE.test(player))
                {
                    doPush(player);
                    return;
                }
            }
            return;
        }

        if (tickCount % 10 == randomVariance % 10)
        {
            entityPushCache.clear();
            level().getEntities(ALL_ENTITIES, box, PUSHABLE, entityPushCache);
        }

        // A neighbor may have moved, died or changed worlds since the last broad-phase query.
        // Some push handlers also transmit disease or interact with inventories.
        for (int i = 0; i < entityPushCache.size(); ++i)
        {
            final Entity other = entityPushCache.get(i);
            if (other != this && !other.isRemoved() && other.level() == level() && box.intersects(other.getBoundingBox()) && PUSHABLE.test(other))
            {
                doPush(other);
            }
        }
    }

    /**
     * A full block under the horizontal centre is the nearest support. Require a previous support at
     * this height, and ask the world again on every check. Exact ties and partial shapes go to vanilla.
     */
    @Nullable
    private BlockPos fullSupport()
    {
        final BlockPos previous = mainSupportingBlockPos.orElse(null);
        if (previous == null || getBoundingBox().minY != previous.getY() + 1.0) return null;
        final BlockPos feet = blockPosition();
        if (feet.getY() != previous.getY() + 1 || getX() == feet.getX() || getZ() == feet.getZ()) return null;
        final BlockPos floor = feet.getX() == previous.getX() && feet.getZ() == previous.getZ() ? previous : feet.below();
        final LevelChunk chunk = level().getChunkSource().getChunkNow(floor.getX() >> 4, floor.getZ() >> 4);
        if (chunk == null) return null;
        final BlockState state = chunk.getBlockState(floor);
        return !state.getBlock().hasDynamicShape() && state.getCollisionShape(level(), floor) == Shapes.block() ? floor : null;
    }

    @Override
    protected Vec3 collide(final Vec3 motion)
    {
        if (motion.y < 0.0 && onGround() && fullSupport() != null)
        {
            if (motion.x == 0.0 && motion.z == 0.0) return Vec3.ZERO;
            if (motion.y >= -0.5 && isWalkingDelta(motion.x) && isWalkingDelta(motion.z))
            {
                final AABB swept = getBoundingBox().expandTowards(motion);
                if (clearWalk(swept) && !level().getWorldBorder().isInsideCloseToBorder(this, swept)
                      && level().getEntityCollisions(this, swept).isEmpty())
                {
                    return new Vec3(motion.x, 0.0, motion.z);
                }
            }
        }
        return super.collide(motion);
    }

    private static boolean isWalkingDelta(final double value)
    {
        return value == 0.0 || (Math.abs(value) >= 1.0E-7 && Math.abs(value) <= 0.5);
    }

    /**
     * On a flat walk Y clips to zero first. Only skip the shape iterator if the body sweeps
     * exclusively through air and nothing can protrude into it. Inspect the same one-cell halo
     * as BlockCollisions, including the ground and moving pistons. Never load adjacent chunks.
     */
    private boolean clearWalk(final AABB swept)
    {
        final int minX = Mth.floor(swept.minX - 1.0E-7);
        final int maxX = Mth.floor(swept.maxX + 1.0E-7);
        final int minZ = Mth.floor(swept.minZ - 1.0E-7);
        final int maxZ = Mth.floor(swept.maxZ + 1.0E-7);
        final int feet = blockPosition().getY();
        final int top = Mth.floor(swept.maxY + 1.0E-7);
        final Level level = level();
        if (level.isOutsideBuildHeight(feet - 2) || level.isOutsideBuildHeight(top + 1)) return false;
        for (int cx = (minX - 1) >> 4; cx <= (maxX + 1) >> 4; ++cx)
        {
            for (int cz = (minZ - 1) >> 4; cz <= (maxZ + 1) >> 4; ++cz)
            {
                final LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null || !clearWalkInChunk(chunk, cx << 4, cz << 4, minX, minZ, maxX, maxZ, feet, top)) return false;
            }
        }
        return true;
    }

    private static boolean clearWalkInChunk(final LevelChunk chunk, final int originX, final int originZ, final int minX, final int minZ,
        final int maxX, final int maxZ, final int feet, final int top)
    {
        final int startX = Math.max(originX, minX - 1);
        final int startZ = Math.max(originZ, minZ - 1);
        final int endX = Math.min(originX + 15, maxX + 1);
        final int endZ = Math.min(originZ + 15, maxZ + 1);
        for (int y = feet - 2; y <= top + 1; ++y)
        {
            final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
            if (section.hasOnlyAir()) continue;
            for (int z = startZ; z <= endZ; ++z)
            {
                for (int x = startX; x <= endX; ++x)
                {
                    final BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                    if (state.isAir()) continue;
                    if ((y >= feet && y <= top && z >= minZ && z <= maxZ && x >= minX && x <= maxX)
                          || state.hasLargeCollisionShape() || state.is(Blocks.MOVING_PISTON)) return false;
                }
            }
        }
        return true;
    }

    @Override
    protected void checkSupportingBlock(final boolean grounded, @Nullable final Vec3 movement)
    {
        if (grounded)
        {
            final BlockPos floor = fullSupport();
            if (floor != null)
            {
                if (mainSupportingBlockPos.orElse(null) != floor) mainSupportingBlockPos = Optional.of(floor);
                return;
            }
        }
        super.checkSupportingBlock(grounded, movement);
    }

    @Override
    protected BlockPos getOnPos(final float offset)
    {
        final BlockPos floor = mainSupportingBlockPos.orElse(null);
        if (floor != null && (offset <= 1.0E-5F || floor.getY() == Mth.floor(getY() - offset)))
        {
            return floor;
        }
        return super.getOnPos(offset);
    }

    // Colony records, raid events and path jobs belong to one level. Fabric has no
    // ITeleporter callback. Portals and direct entity teleports use different vanilla paths.
    @Override
    public boolean canChangeDimensions()
    {
        return false;
    }

    @Nullable
    @Override
    public Entity changeDimension(@NotNull final ServerLevel destination)
    {
        return null;
    }

    @Override
    public boolean teleportTo(@NotNull final ServerLevel destination, final double x, final double y, final double z,
        @NotNull final Set<RelativeMovement> relative, final float yaw, final float pitch)
    {
        return destination == level() && super.teleportTo(destination, x, y, z, relative, yaw, pitch);
    }

    /** @deprecated Kept for callers of the original port. */
    @Deprecated
    @Nullable
    public Entity changeDimension(@NotNull final ServerLevel serverWorld, @NotNull final ITeleporter teleporter)
    {
        return changeDimension(serverWorld);
    }

    @Override
    public boolean canSpawnSprintParticle()
    {
        return false;
    }

    public void updateFluidOnEyes()
    {
        if (tickCount % 20 == randomVariance)
        {
            // The Forge hook is not present in the 1.20.1 mapped Entity API.
            // Fluid pushing and eye-fluid state are maintained by the vanilla tick.
        }
    }

    @Override
    protected boolean updateInWaterStateAndDoFluidPushing()
    {
        // A dry bounding box needs no current calculation. Active fluids, transitions
        // out of a fluid, and chunk boundaries always use the full vanilla update.
        if (!isInFluid && !wasTouchingWater && hasDryBounds())
        {
            return false;
        }
        isInFluid = super.updateInWaterStateAndDoFluidPushing();
        return isInFluid;
    }

    private boolean hasDryBounds()
    {
        // Match Entity.updateFluidHeightAndDoFluidPushing's inset without allocating a new box.
        final AABB box = getBoundingBox();
        final int minX = Mth.floor(box.minX + 0.001);
        final int maxX = Mth.ceil(box.maxX - 0.001);
        final int minZ = Mth.floor(box.minZ + 0.001);
        final int maxZ = Mth.ceil(box.maxZ - 0.001);
        if ((minX >> 4) != ((maxX - 1) >> 4) || (minZ >> 4) != ((maxZ - 1) >> 4)) return false;
        final LevelChunk chunk = level().getChunkSource().getChunkNow(minX >> 4, minZ >> 4);
        if (chunk == null) return false;
        final int minY = Mth.floor(box.minY + 0.001);
        final int maxY = Mth.ceil(box.maxY - 0.001);
        for (int x = minX; x < maxX; ++x)
        {
            for (int z = minZ; z < maxZ; ++z)
            {
                for (int y = minY; y < maxY; ++y)
                {
                    if (!chunk.getFluidState(x, y, z).isEmpty()) return false;
                }
            }
        }
        return true;
    }

    @Override
    public void setSharedFlagOnFire(boolean newState)
    {
        if (newState != onFire)
        {
            super.setSharedFlagOnFire(newState);
            onFire = newState;
        }
    }

    @Override
    protected void handleNetherPortal()
    {
        // Noop our entities dont use portals
    }

    @Override
    public void updateSwimming()
    {
        // Noop our entities dont swim
    }

    @Override
    public boolean isInWall()
    {
        if (tickCount % 10 == randomVariance % 10)
        {
            return super.isInWall();
        }

        return false;
    }

    @Override
    public boolean isInWaterRainOrBubble()
    {
        // Used to extinguish fire, only check if on fire
        if (isInWater() || getRemainingFireTicks() > 0 || level().isClientSide)
        {
            return super.isInWaterRainOrBubble();
        }

        return false;
    }

    @Override
    protected void tryAddSoulSpeed()
    {

    }

    @Override
    protected void removeSoulSpeed()
    {

    }

    @Override
    public boolean canSpawnSoulSpeedParticle()
    {
        return false;
    }

    public void updateFallFlying()
    {
        // Simplified updateFallflying to only set flags when they did change
        if (!this.level().isClientSide && tickCount % 5 == randomVariance % 5)
        {
            boolean flag = this.getSharedFlag(7);
            if (!flag || this.onGround() || this.isPassenger() || this.hasEffect(MobEffects.LEVITATION))
            {
                flag = false;
                this.setSharedFlag(7, flag);
            }
        }
    }

    @Override
    protected void sendDebugPackets()
    {
    }

    @Override
    public void setTicksFrozen(int p_146918_)
    {

    }

    public void updateSwimAmount()
    {

    }
}
