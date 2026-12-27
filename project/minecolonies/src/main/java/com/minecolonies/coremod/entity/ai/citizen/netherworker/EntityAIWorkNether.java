package com.minecolonies.coremod.entity.ai.citizen.netherworker;

import com.google.common.collect.ImmutableList;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.compatibility.tinkers.TinkersToolHelper;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGear;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGearBuilder;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.IToolType;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.modules.ExpeditionLogModule;
import com.minecolonies.coremod.colony.buildings.modules.ItemListModule;
import com.minecolonies.coremod.colony.buildings.modules.expedition.ExpeditionLog;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingNetherWorker;
import com.minecolonies.coremod.colony.jobs.JobNetherWorker;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAICrafting;
import com.minecolonies.coremod.items.ItemAdventureToken;
import com.minecolonies.coremod.util.TeleportHelper;
import com.minecolonies.fabric.common.ToolActions;
import com.minecolonies.fabric.inventory.IItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.*;
import static com.minecolonies.api.util.constant.CitizenConstants.*;
import static com.minecolonies.api.util.constant.GuardConstants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.ToolLevelConstants.*;
import static com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingNetherWorker.FOOD_EXCLUSION_LIST;
import static com.minecolonies.coremod.entity.ai.citizen.miner.EntityAIStructureMiner.*;

public class EntityAIWorkNether extends AbstractEntityAICrafting<JobNetherWorker, BuildingNetherWorker>
{

    /**
     * Delay for each of the crafting operations.
     */
    private static final int TICK_DELAY = 40;

    /**
     * Objective to use to pass the hut level to the loottable
     */
    private static final String OBJECTIVE_HUT_LEVEL = "HutLevel";

    /**
     * Objective to use to pass the worker's secondary skill level to the loottable
     */
    private static final String OBJECTIVE_SECONDARY_SKILL = "SecSkillLevel";

    /**
     * Multiplier for damage reduction.
     */
    private static final float SECONDARY_DAMAGE_REDUCTION = .005f;

    /** A custom mob with an excessive health pool must not stall the server inside a simulated encounter. */
    private static final int MAX_COMBAT_ROUNDS = 128;
    private boolean warnedMissingPortal;

    /**
     * List of items that are required by the guard based on building level and guard level.  This array holds a pointer to the building level and then pointer to GuardGear
     */
    public final List<List<GuardGear>> itemsNeeded = new ArrayList<>();

    public EntityAIWorkNether(@NotNull JobNetherWorker job)
    {
        super(job);
        super.registerTargets(
          new AITarget(NETHER_LEAVE, this::leaveForNether, TICK_DELAY),
          new AITarget(NETHER_AWAY, this::stayInNether, TICK_DELAY),
          new AITarget(NETHER_RETURN, this::returnFromNether, TICK_DELAY),
          new AITarget(NETHER_OPENPORTAL, this::openPortal, TICK_DELAY),
          new AITarget(NETHER_CLOSEPORTAL, this::closePortal, TICK_DELAY)
        );
        worker.setCanPickUpLoot(true);

        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_IRON, ARMOR_LEVEL_MAX, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_CHAIN, ARMOR_LEVEL_DIAMOND, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_IRON, LEATHER_BUILDING_LEVEL_RANGE, IRON_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_CHAIN, LEATHER_BUILDING_LEVEL_RANGE, CHAIN_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_GOLD, LEATHER_BUILDING_LEVEL_RANGE, GOLD_BUILDING_LEVEL_RANGE));
    }

    @Override
    protected void updateRenderMetaData()
    {
        StringBuilder renderData = new StringBuilder(getState() == CRAFT
                                                       || getState() == NETHER_LEAVE
                                                       || getState() == NETHER_RETURN
                                                       || getState() == NETHER_OPENPORTAL
                                                       || getState() == NETHER_CLOSEPORTAL? RENDER_META_WORKING : "");

        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            final ItemStack stack = worker.getInventoryCitizen().getStackInSlot(slot);
            if (stack.getItem() == Items.TORCH && renderData.indexOf(RENDER_META_TORCH) == -1)
            {
                renderData.append(RENDER_META_TORCH);
            }
            else if (ToolActions.canPerformAction(stack, ToolActions.PICKAXE_DIG) && renderData.indexOf(RENDER_META_PICKAXE) == -1)
            {
                renderData.append(RENDER_META_PICKAXE);
            }
            else if (ToolActions.canPerformAction(stack, ToolActions.SHOVEL_DIG) && renderData.indexOf(RENDER_META_SHOVEL) == -1)
            {
                renderData.append(RENDER_META_SHOVEL);
            }
        }

        worker.setRenderMetadata(renderData.toString());
    }

    @Override
    public Class<BuildingNetherWorker> getExpectedBuildingClass()
    {
        return BuildingNetherWorker.class;
    }

    @Override
    public IAIState getStateAfterPickUp()
    {
        return START_WORKING;
    }

    @Override
    public boolean canBeInterrupted()
    {
        return !worker.isInvisible();
    }

    private void goToVault()
    {
        worker.playSound(SoundEvents.PORTAL_TRIGGER, worker.getRandom().nextFloat() * 0.5F + 0.25F, 0.25F);
        worker.setInvisible(true);
        worker.setSilent(true);
        BlockPos vaultPos = building.getVaultLocation();
        if (vaultPos != null && WorldUtil.isBlockLoaded(world, vaultPos))
        {
            TeleportHelper.teleportCitizen(worker, world, vaultPos);
        }
    }

    private void returnFromVault(final boolean force)
    {
        final BlockPos vault = building.getVaultLocation();
        final BlockPos portal = building.getPortalLocation();
        // A failed teleport (or a portal right next to the vault) must not leave
        // the worker looping invisibly. The silent flag marks the first attempt.
        if (worker.isSilent() && vault != null && EntityUtils.isLivingAtSite(worker, vault.getX(), vault.getY(), vault.getZ(), 2))
        {
            if (portal == null || !WorldUtil.isBlockLoaded(world, portal) || !TeleportHelper.teleportCitizen(worker, world, portal))
            {
                TeleportHelper.teleportCitizen(worker, world, building.getID());
            }
            worker.setSilent(false);
            worker.playSound(SoundEvents.PORTAL_TRIGGER, worker.getRandom().nextFloat() * 0.5F + 0.25F, 0.25F);
            if (!force) return;
        }
        worker.setInvisible(false);
        worker.setSilent(false);
    }

    @Override
    protected IAIState decide()
    {
        if (job.isReturning()) return NETHER_RETURN;
        if (job.isInNether())
        {
            if (!worker.isInvisible())
            {
                goToVault();
            }
            return NETHER_AWAY;
        }

        if (worker.isInvisible())
        {
            returnFromVault(true);
        }

        IAIState crafterState = super.decide();

        if (crafterState != IDLE && crafterState != START_WORKING)
        {
            return crafterState;
        }

        // Get Armor if available. 
        // This is async, so we could go to the nether without it. 
        if (!building.isReadyForTrip())
        {
            worker.getCitizenData().setIdleAtJob(true);
            setDelay(120);
            return IDLE;
        }

        final BlockPos portal = building.getPortalLocation();
        if (portal == null)
        {
            if (!warnedMissingPortal)
            {
                Log.getLogger().warn("Nether worker building at {} has no portal tag", building.getID());
                warnedMissingPortal = true;
            }
            setDelay(120);
            return IDLE;
        }
        warnedMissingPortal = false;
        checkAndRequestArmor();

        // Check for materials needed to go to the Nether: 
        IRecipeStorage rs = building.getFirstModuleOccurance(BuildingNetherWorker.CraftingModule.class).getFirstRecipe(ItemStack::isEmpty);
        boolean hasItemsAvailable = true;
        if (rs != null)
        {
            for (ItemStorage item : rs.getInput())
            {
                if (!checkIfRequestForItemExistOrCreateAsync(new ItemStack(item.getItem(), 1), item.getAmount(), item.getAmount()))
                {
                    hasItemsAvailable = false;
                }
            }
        }

        if (!hasItemsAvailable)
        {
            setDelay(60);
            return IDLE;
        }

        final List<ItemStack> foods = getEdiblesList();
        if (!foods.isEmpty()) checkIfRequestForItemExistOrCreate(new StackList(foods, "Edible Food", 16));

        // Get other adventuring supplies. These are required. 
        // Done this way to get all the requests in parallel
        boolean missingAxe = checkForToolOrWeapon(ToolType.AXE);
        boolean missingPick = checkForToolOrWeapon(ToolType.PICKAXE);
        boolean missingShovel = checkForToolOrWeapon(ToolType.SHOVEL);
        boolean missingSword = checkForToolOrWeapon(ToolType.SWORD);
        boolean missingLighter = checkForToolOrWeapon(ToolType.FLINT_N_STEEL);
        if (missingAxe || missingPick || missingShovel || missingSword || missingLighter)
        {
            worker.getCitizenData().setIdleAtJob(true);
            setDelay(60);
            return IDLE;
        }

        if (currentRecipeStorage == null)
        {
            final ICraftingBuildingModule module = building.getFirstModuleOccurance(BuildingNetherWorker.CraftingModule.class);
            currentRecipeStorage = module.getFirstFulfillableRecipe(ItemStackUtils::isEmpty, 1, false);
            worker.getCitizenData().setIdleAtJob(true);

            if (currentRecipeStorage == null && building.shallClosePortalOnReturn())
            {
                final BlockState block = world.getBlockState(portal);
                if (block.is(Blocks.NETHER_PORTAL))
                {
                    return NETHER_CLOSEPORTAL;
                }
            }

            return getState();
        }
        else
        {
            if (walkTo != null || walkToBuilding())
            {
                return getState();
            }
            if (InventoryUtils.isItemHandlerFull(worker.getInventoryCitizen()))
            {
                return INVENTORY_FULL;
            }

            IAIState checkResult = checkForItems(currentRecipeStorage);

            if (checkResult == GET_RECIPE)
            {
                currentRecipeStorage = null;
                worker.getCitizenData().setIdleAtJob(true);
                setDelay(60);
                return IDLE;
            }
            if (checkResult != CRAFT)
            {
                return checkResult;
            }
        }
        return NETHER_LEAVE;
    }

    /**
     * Leave for the Nether by walking to the portal and going invisible.
     */
    protected IAIState leaveForNether()
    {
        if (InventoryUtils.isItemHandlerFull(worker.getInventoryCitizen()))
        {
            return INVENTORY_FULL;
        }

        if (currentRecipeStorage == null)
        {
            job.setInNether(false);
            worker.getCitizenData().setIdleAtJob(true);
            return IDLE;
        }

        // Set up Objectives and scores. 
        final BlockPos portal = building.getPortalLocation();
        if (portal == null || !building.isReadyForTrip())
        {
            currentRecipeStorage = null;
            return IDLE;
        }
        if (walkToBlock(portal, 1)) return getState();
        if (!WorldUtil.isBlockLoaded(world, portal) || !world.getBlockState(portal).is(Blocks.NETHER_PORTAL)) return NETHER_OPENPORTAL;

        if (!world.getScoreboard().hasObjective(OBJECTIVE_HUT_LEVEL))
        {
            world.getScoreboard().addObjective(OBJECTIVE_HUT_LEVEL, ObjectiveCriteria.DUMMY, Component.literal("Worker Building Level"), ObjectiveCriteria.RenderType.INTEGER);
        }
        if (!world.getScoreboard().hasObjective(OBJECTIVE_SECONDARY_SKILL))
        {
            world.getScoreboard()
              .addObjective(OBJECTIVE_SECONDARY_SKILL, ObjectiveCriteria.DUMMY, Component.literal("Worker Secondary Skill Level"), ObjectiveCriteria.RenderType.INTEGER);
        }
        final Objective hutLevelObjective = world.getScoreboard().getObjective(OBJECTIVE_HUT_LEVEL);
        final Objective secondarySkillLevelObjective = world.getScoreboard().getObjective(OBJECTIVE_SECONDARY_SKILL);

        Score s = world.getScoreboard().getOrCreatePlayerScore(worker.getScoreboardName(), hutLevelObjective);
        s.setScore(building.getBuildingLevel());
        s = world.getScoreboard().getOrCreatePlayerScore(worker.getScoreboardName(), secondarySkillLevelObjective);
        s.setScore(getSecondarySkillLevel());

        final List<ItemStack> loot = currentRecipeStorage.fullfillRecipeAndCopy(getLootContext(), ImmutableList.of(worker.getItemHandlerCitizen()), false);
        if (loot == null)
        {
            currentRecipeStorage = null;
            worker.getCitizenData().setIdleAtJob(true);
            return IDLE;
        }

        final ExpeditionLog expeditionLog = building.getFirstModuleOccurance(ExpeditionLogModule.class).getLog();
        expeditionLog.reset();
        expeditionLog.setCitizen(worker);
        expeditionLog.setStatus(ExpeditionLog.Status.IN_PROGRESS);
        final List<ItemStack> results = new ArrayList<>(loot);
        Collections.shuffle(results, worker.getCitizenData().getRandom());
        job.addCraftedResultsList(results);
        building.recordTrip();
        job.setInNether(true);
        worker.getCitizenData().setIdleAtJob(false);
        logAllEquipment(expeditionLog, false);
        goToVault();
        return NETHER_AWAY;
    }

    /**
     * Stay "in the Nether" and process the queues
     */
    protected IAIState stayInNether()
    {
        if (job.isReturning()) return NETHER_RETURN;
        if (building.getVaultLocation() == null)
        {
            //Ensure we stay put in the portal
            final BlockPos portal = building.getPortalLocation();
            if (portal != null && walkToBlock(portal, 1))
            {
                return getState();
            }
            if (!worker.isInvisible())
            {
                worker.setInvisible(true);
            }
        }

        final ExpeditionLog expeditionLog = building.getFirstModuleOccurance(ExpeditionLogModule.class).getLog();

        //This is the adventure loop. 
        if (!job.getCraftedResults().isEmpty())
        {
            ItemStack currStack = job.getCraftedResults().poll();
            if (currStack.getItem() instanceof ItemAdventureToken)
            {
                if (currStack.hasTag())
                {
                    CompoundTag tag = currStack.getTag();
                    if (tag.contains(TAG_DAMAGE))
                    {
                        equipArmor(true);
                        worker.setItemSlot(EquipmentSlot.MAINHAND, findTool(ToolType.SWORD));

                        DamageSource source = world.damageSources().source(DamageSourceKeys.NETHER);

                        //Set up the mob to do battle with
                        EntityType<?> mobType = EntityType.ZOMBIE;
                        if (tag.contains(TAG_ENTITY_TYPE))
                        {
                            mobType = EntityType.byString(tag.getString(TAG_ENTITY_TYPE)).orElse(EntityType.ZOMBIE);
                        }
                        if (!(mobType.create(world) instanceof LivingEntity mob))
                        {
                            worker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                            equipArmor(false);
                            return getState();
                        }
                        float mobHealth = mob.getHealth();

                        // Calculate how much damage the mob will do if it lands a hit (Before armor)
                        float incomingDamage = tag.getFloat(TAG_DAMAGE);
                        incomingDamage = Math.max(0, incomingDamage * (1 - getSecondarySkillLevel() * SECONDARY_DAMAGE_REDUCTION));

                        for (int hit = 0; hit < MAX_COMBAT_ROUNDS && mobHealth > 0 && !worker.isDeadOrDying(); hit++)
                        {
                            // Clear anti-hurt timers.
                            worker.hurtTime = 0;
                            worker.invulnerableTime = 0;
                            float damageToDo = BASE_PHYSICAL_DAMAGE;

                            // Figure out who gets to hit who this round
                            boolean doDamage = worker.getRandom().nextBoolean();
                            boolean takeDamage = worker.getRandom().nextBoolean();

                            // Calculate if the sword still exists, how much damage will be done to the mob
                            final ItemStack sword = worker.getItemBySlot(EquipmentSlot.MAINHAND);
                            if (!sword.isEmpty())
                            {
                                if (sword.getItem() instanceof SwordItem)
                                {
                                    damageToDo += ((SwordItem) sword.getItem()).getDamage();
                                }
                                else
                                {
                                    damageToDo += TinkersToolHelper.getDamage(sword);
                                }
                                damageToDo += EnchantmentHelper.getDamageBonus(sword, mob.getMobType()) / 2.5;
                                if (doDamage)
                                {
                                    sword.hurtAndBreak(1, worker, entity -> {});
                                    if (sword.isEmpty()) worker.setItemSlot(EquipmentSlot.MAINHAND, findTool(ToolType.SWORD));
                                }
                            }

                            // Hit the mob
                            if (doDamage)
                            {
                                mobHealth -= damageToDo;
                            }

                            // Get hit by the mob
                            if (takeDamage && incomingDamage > 0)
                            {
                                worker.hurt(source, incomingDamage);
                            }

                            // Every other round, heal up if possible, to compensate for all of this happening in a single tick. 
                            if (hit % 2 == 0)
                            {
                                float healAmount = checkHeal(worker);
                                final float saturationFactor = 0.25f;
                                if (healAmount > 0)
                                {
                                    worker.getCitizenData().decreaseSaturation(healAmount * saturationFactor);
                                }
                            }
                            else
                            {
                                if (worker.getCitizenData().getSaturation() < AVERAGE_SATURATION)
                                {
                                    attemptToEat();
                                }
                            }
                        }

                        worker.getInventoryCitizen().markDirty();
                        expeditionLog.setCitizen(worker);
                        logAllEquipment(expeditionLog, true);

                        if (worker.isDeadOrDying())
                        {
                            expeditionLog.setKilled();

                            // Stop processing loot table data, as the worker died before finishing the trip.
                            InventoryUtils.clearItemHandler(worker.getItemHandlerCitizen());
                            job.getCraftedResults().clear();
                            job.getProcessedResults().clear();
                            return IDLE;
                        }
                        if (mobHealth > 0 || !Float.isFinite(mobHealth))
                        {
                            worker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                            equipArmor(false);
                            return getState();
                        }
                        else
                        {
                            final LootParams context = new LootParams.Builder((ServerLevel) world)
                              .withParameter(LootContextParams.THIS_ENTITY, mob)
                              .withParameter(LootContextParams.ORIGIN, worker.position())
                              .withParameter(LootContextParams.DAMAGE_SOURCE, world.damageSources().mobAttack(worker))
                              .withParameter(LootContextParams.KILLER_ENTITY, worker)
                              .withParameter(LootContextParams.DIRECT_KILLER_ENTITY, worker)
                              .withLuck((float) getEffectiveSkillLevel(getPrimarySkillLevel()))
                              .create(LootContextParamSets.ENTITY);
                            LootTable loot = world.getServer().getLootData().getLootTable(mob.getLootTable());
                            List<ItemStack> mobLoot = loot.getRandomItems(context);
                            job.addProcessedResultsList(mobLoot);

                            expeditionLog.addMob(mobType);
                            expeditionLog.addLoot(mobLoot);
                        }

                        worker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        equipArmor(false);
                    }

                    if (currStack.getTag().contains(TAG_XP_DROPPED))
                    {
                        worker.getCitizenExperienceHandler().addExperience(worker.getCitizenItemHandler().applyMending(currStack.getTag().getInt(TAG_XP_DROPPED)));
                    }
                }
            }
            else if (!currStack.isEmpty())
            {
                int itemDelay = 0;
                if (currStack.getItem() instanceof BlockItem bi)
                {
                    final Block block = bi.getBlock();

                    ItemStack tool = findTool(block.defaultBlockState(), worker.blockPosition());
                    if (tool.getItem() instanceof TieredItem)
                    {
                        worker.setItemSlot(EquipmentSlot.MAINHAND, tool);

                        for (int i = 0; i < currStack.getCount() && !tool.isEmpty(); i++)
                        {
                            final List<ItemStack> drops = block.defaultBlockState().getDrops(new LootParams.Builder((ServerLevel) world)
                              .withParameter(LootContextParams.ORIGIN, worker.position())
                              .withParameter(LootContextParams.THIS_ENTITY, worker)
                              .withParameter(LootContextParams.TOOL, tool)
                              .withLuck((float) getEffectiveSkillLevel(getPrimarySkillLevel())));

                            job.addProcessedResultsList(drops);
                            expeditionLog.addLoot(drops);
                            tool.hurtAndBreak(1, worker, entity -> {});
                            if (tool.isEmpty())
                            {
                                // it's unlikely the worker will have a spare tool (mobs probably don't drop any), but
                                // just in case, let's not be silly and ignore it if we do have one
                                tool = findTool(block.defaultBlockState(), worker.blockPosition());
                                worker.setItemSlot(EquipmentSlot.MAINHAND, tool);
                            }
                            worker.getCitizenExperienceHandler().addExperience(worker.getCitizenItemHandler().applyMending(xpOnDrop(block)));

                            itemDelay += TICK_DELAY;
                        }

                        worker.getInventoryCitizen().markDirty();
                        worker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        logAllEquipment(expeditionLog, false);
                    }
                    else
                    {
                        //we didn't have a tool to use. 
                        itemDelay = TICK_DELAY;
                    }
                }
                else
                {
                    job.addProcessedResultsList(ImmutableList.of(currStack));
                    expeditionLog.addLoot(Collections.singletonList(currStack));
                    itemDelay = TICK_DELAY * currStack.getCount();
                }
                setDelay(itemDelay);
            }

            return getState();
        }

        if (!job.getProcessedResults().isEmpty())
        {
            if (!worker.isDeadOrDying())
            {
                expeditionLog.setStatus(ExpeditionLog.Status.RETURNING_HOME);
                final ItemStack item = job.getProcessedResults().peek();
                if (!item.isEmpty() && !InventoryUtils.addItemStackToItemHandler(worker.getItemHandlerCitizen(), item))
                {
                    // Keep the unclaimed loot in the saved queue until we are back at the hut.
                    job.startReturn();
                    return NETHER_RETURN;
                }
                job.getProcessedResults().remove();
                if (!item.isEmpty())
                {
                    worker.decreaseSaturationForContinuousAction();
                    worker.getCitizenExperienceHandler().addExperience(0.2);
                }
            }
            else
            {
                job.getProcessedResults().clear();
            }
            return getState();
        }

        job.startReturn();
        return NETHER_RETURN;
    }

    // calculate the XP coming from certain ores
    private int xpOnDrop(Block block)
    {
        RandomSource rnd = worker.getRandom();
        if (block == Blocks.COAL_ORE)
        {
            return rnd.nextInt(0, 2);
        }
        else if (block == Blocks.DIAMOND_ORE)
        {
            return rnd.nextInt(3, 7);
        }
        else if (block == Blocks.EMERALD_ORE)
        {
            return rnd.nextInt(3, 7);
        }
        else if (block == Blocks.LAPIS_ORE)
        {
            return rnd.nextInt(2, 5);
        }
        else if (block == Blocks.NETHER_QUARTZ_ORE)
        {
            return rnd.nextInt(2, 5);
        }
        else
        {
            return block == Blocks.NETHER_GOLD_ORE ? rnd.nextInt(0, 1) : 0;
        }
    }

    /**
     * Return from the nether by going visible, walking to building and preparing to close the portal
     */
    protected IAIState returnFromNether()
    {
        if (worker.isInvisible())
        {
            // we deliberately let this loop twice to give the worker time to teleport before becoming visible again
            returnFromVault(false);
            return getState();
        }

        final BlockPos portal = building.getPortalLocation();
        if (portal != null && building.shallClosePortalOnReturn() && WorldUtil.isBlockLoaded(world, portal)
              && world.getBlockState(portal).is(Blocks.NETHER_PORTAL) && !findTool(ToolType.FLINT_N_STEEL).isEmpty())
        {
            return NETHER_CLOSEPORTAL;
        }

        if (walkToBuilding())
        {
            return getState();
        }

        while (!job.getProcessedResults().isEmpty())
        {
            final ItemStack item = job.getProcessedResults().remove();
            if (item.isEmpty()) continue;
            storeOrDrop(item);
            worker.decreaseSaturationForContinuousAction();
            worker.getCitizenExperienceHandler().addExperience(0.2);
        }
        building.getFirstModuleOccurance(ExpeditionLogModule.class).getLog().setStatus(ExpeditionLog.Status.COMPLETED);
        worker.getCitizenData().setIdleAtJob(true);
        job.setInNether(false);

        currentRecipeStorage = null;
        return INVENTORY_FULL;
    }

    /**
     * Open the portal to the nether if it's not open
     */
    protected IAIState openPortal()
    {
        // Attempt to light the portal and travel
        final BlockPos portal = building.getPortalLocation();
        if (portal != null && currentRecipeStorage != null)
        {
            if (walkToBlock(portal, 1))
            {
                return getState();
            }

            final BlockState block = world.getBlockState(portal);
            final Optional<PortalShape> ps = PortalShape.findPortalShape(world, portal, p -> p.isValid(), Direction.Axis.X);

            if (!ps.isPresent())
            {
                // Can't find the portal
                return IDLE;
            }

            if (!block.is(Blocks.NETHER_PORTAL))
            {
                if (!useFlintAndSteel()) return IDLE;
                ps.get().createPortalBlocks();
                return NETHER_LEAVE;
            }
        }
        return START_WORKING;
    }

    /**
     * Close the nether portal while idle around the building
     */
    protected IAIState closePortal()
    {
        final BlockPos portal = building.getPortalLocation();
        if (portal == null || !WorldUtil.isBlockLoaded(world, portal)) return job.isInNether() ? NETHER_RETURN : IDLE;
        final BlockState block = world.getBlockState(portal);

        if (block.is(Blocks.NETHER_PORTAL))
        {
            if (walkToBlock(portal, 1))
            {
                return getState();
            }

            if (!useFlintAndSteel()) return job.isInNether() ? NETHER_RETURN : IDLE;
            world.setBlockAndUpdate(portal, Blocks.AIR.defaultBlockState());
        }

        if (job.isInNether())
        {
            return NETHER_RETURN;
        }

        currentRecipeStorage = null;
        return INVENTORY_FULL;
    }

    /**
     * Helper to 'use' the flint and steel on portal open and close
     */
    private boolean useFlintAndSteel()
    {
        final ItemStack tool = findTool(ToolType.FLINT_N_STEEL);
        if (tool.isEmpty()) return false;
        tool.hurtAndBreak(1, worker, entity -> {});
        worker.getInventoryCitizen().markDirty();
        return true;
    }

    private ItemStack findItem(@NotNull final Predicate<ItemStack> predicate)
    {
        int slotOfStack = InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(worker.getItemHandlerCitizen(), predicate);
        return slotOfStack < 0 ? ItemStack.EMPTY : worker.getInventoryCitizen().getStackInSlot(slotOfStack);
    }

    private ItemStack findTool(@NotNull final IToolType tool)
    {
        return findItem(stack -> ItemStackUtils.hasToolLevel(stack, tool, 0, building.getMaxToolLevel()));
    }

    private ItemStack findTool(@NotNull final BlockState target, final BlockPos pos)
    {
        int slotOfStack = getMostEfficientTool(target, pos);
        return slotOfStack < 0 ? ItemStack.EMPTY : worker.getInventoryCitizen().getStackInSlot(slotOfStack);
    }

    /**
     * Equip or Un-equip armor etc.
     *
     * @param equipSlot Slot to attempt to modify
     * @param equip     true if equipping, false if clearing
     */
    private void setEquipSlot(EquipmentSlot equipSlot, boolean equip)
    {
        final var bag = worker.getInventoryCitizen();
        if (!equip)
        {
            bag.moveArmorToInventory(equipSlot);
            return;
        }
        final int slot = bestArmorSlot(bag, equipSlot, armorLevel(bag.getArmorInSlot(equipSlot), equipSlot));
        if (slot >= 0) bag.transferArmorToSlot(equipSlot, slot);
    }

    private int armorLevel(final ItemStack stack, final EquipmentSlot slot)
    {
        if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) return -1;
        final int level = building.getBuildingLevel();
        for (final List<GuardGear> tier : itemsNeeded)
        {
            for (final GuardGear gear : tier)
            {
                if (slot == gear.getType() && level >= gear.getMinBuildingLevelRequired() && level <= gear.getMaxBuildingLevelRequired()
                      && gear.test(stack)) return ItemStackUtils.getMiningLevel(stack, gear.getItemNeeded());
            }
        }
        return -1;
    }

    private int bestArmorSlot(final IItemHandler inventory, final EquipmentSlot slot, int bestLevel)
    {
        int best = -1;
        for (int i = 0; i < inventory.getSlots(); ++i)
        {
            final int level = armorLevel(inventory.getStackInSlot(i), slot);
            if (level > bestLevel)
            {
                bestLevel = level;
                best = i;
            }
        }
        return best;
    }

    private void equipArmor(final boolean equip)
    {
        setEquipSlot(EquipmentSlot.HEAD, equip);
        setEquipSlot(EquipmentSlot.CHEST, equip);
        setEquipSlot(EquipmentSlot.LEGS, equip);
        setEquipSlot(EquipmentSlot.FEET, equip);
    }

    private void logAllEquipment(@NotNull final ExpeditionLog expeditionLog, final boolean alreadyEquipped)
    {
        if (!alreadyEquipped)
        {
            equipArmor(true);
        }


        final List<ItemStack> equipment = new ArrayList<>();
        equipment.add(findTool(ToolType.SWORD));

        equipment.add(worker.getInventoryCitizen().getArmorInSlot(EquipmentSlot.HEAD));
        equipment.add(worker.getInventoryCitizen().getArmorInSlot(EquipmentSlot.CHEST));
        equipment.add(worker.getInventoryCitizen().getArmorInSlot(EquipmentSlot.LEGS));
        equipment.add(worker.getInventoryCitizen().getArmorInSlot(EquipmentSlot.FEET));

        equipment.add(findTool(ToolType.PICKAXE));
        equipment.add(findTool(ToolType.AXE));
        equipment.add(findTool(ToolType.SHOVEL));
        final int foodSlot = findFoodSlot();
        equipment.add(foodSlot < 0 ? ItemStack.EMPTY : worker.getInventoryCitizen().getStackInSlot(foodSlot));
        expeditionLog.setEquipment(equipment);

        if (!alreadyEquipped)
        {
            equipArmor(false);
        }
    }

    /**
     * Find one usable serving without copying the food registry during combat.
     */
    private int findFoodSlot()
    {
        final ItemListModule excluded = building.getModuleMatching(ItemListModule.class, m -> m.getId().equals(FOOD_EXCLUSION_LIST));
        final var foods = IColonyManager.getInstance().getCompatibilityManager();
        final int minimum = building.getBuildingLevel() - 1;
        final var inventory = worker.getInventoryCitizen();
        for (int slot = 0; slot < inventory.getSlots(); ++slot)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEdible()) continue;
            final ItemStorage food = new ItemStorage(stack);
            if (foods.isEdible(food, minimum) && !excluded.isItemInList(food)) return slot;
        }
        return -1;
    }

    private List<ItemStack> getEdiblesList()
    {
        final ItemListModule excluded = building.getModuleMatching(ItemListModule.class, m -> m.getId().equals(FOOD_EXCLUSION_LIST));
        final List<ItemStack> result = new ArrayList<>();
        for (final ItemStorage food : IColonyManager.getInstance().getCompatibilityManager().getEdibles(building.getBuildingLevel() - 1))
        {
            if (!excluded.isItemInList(food)) result.add(food.getItemStack());
        }
        return result;
    }

    /**
     * Attempt to eat to restore some saturation
     */
    protected void attemptToEat()
    {
        final int slot = findFoodSlot();
        final ItemStack meal = InventoryUtils.consumeServing(worker.getInventoryCitizen(), slot, worker);
        if (meal.isEmpty()) return;
        final double satIncrease = meal.getItem().getFoodProperties().getNutrition()
          * (1.0 + worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(SATURATION));
        worker.getCitizenData().increaseSaturation(satIncrease / 2.0);
    }

    /**
     * Re-evaluate actual equipment every trip. After a transfer the source stack may
     * be a detached copy. Overlapping level ranges should still create at most one request per slot.
     */
    protected void checkAndRequestArmor()
    {
        final var bag = worker.getInventoryCitizen();
        final var stores = InventoryUtils.getItemHandlersFromProvider(building);
        final int level = building.getBuildingLevel();
        int checked = 0;
        for (final List<GuardGear> tier : itemsNeeded)
        {
            for (final GuardGear gear : tier)
            {
                final EquipmentSlot slot = gear.getType();
                final int mask = 1 << slot.getIndex();
                if ((checked & mask) != 0 || level < gear.getMinBuildingLevelRequired() || level > gear.getMaxBuildingLevelRequired()) continue;
                checked |= mask;

                int bestLevel = armorLevel(bag.getArmorInSlot(slot), slot);
                final int carried = bestArmorSlot(bag, slot, bestLevel);
                if (carried >= 0) bestLevel = armorLevel(bag.getStackInSlot(carried), slot);

                IItemHandler supplier = null;
                int replacement = -1;
                for (final IItemHandler store : stores)
                {
                    if (store == bag) continue;
                    final int candidate = bestArmorSlot(store, slot, bestLevel);
                    if (candidate >= 0)
                    {
                        bestLevel = armorLevel(store.getStackInSlot(candidate), slot);
                        replacement = candidate;
                        supplier = store;
                    }
                }

                if (bestLevel < 0)
                {
                    checkForToolorWeaponASync(gear.getItemNeeded(), gear.getMinArmorLevel(), gear.getMaxArmorLevel());
                }
                else if (supplier != null && InventoryUtils.transferItemStackIntoNextFreeSlotInItemHandler(supplier, replacement, bag) && carried >= 0)
                {
                    InventoryUtils.transferItemStackIntoNextFreeSlotInProvider(bag, carried, building);
                }
            }
        }
    }

    /**
     * Checks the citizens health status and heals the citizen if necessary.
     */
    private float checkHeal(AbstractEntityCitizen citizen)
    {
        ICitizenData citizenData = citizen.getCitizenData();
        double healAmount = 0D;
        if (citizen.getHealth() < citizen.getMaxHealth())
        {
            final double limitDecrease = citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(SATLIMIT);

            if (citizenData.getSaturation() >= FULL_SATURATION + limitDecrease)
            {
                healAmount = 2 * (1.0 + citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(REGENERATION));
            }
            else if (citizenData.getSaturation() < LOW_SATURATION)
            {
                return (float) healAmount;
            }
            else
            {
                healAmount = 1 * (1.0 + citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(REGENERATION));
            }

            final float before = citizen.getHealth();
            citizen.heal((float) healAmount);
            return Math.max(0, citizen.getHealth() - before);
        }

        return (float) healAmount;
    }
}
