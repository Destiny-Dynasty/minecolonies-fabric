package com.minecolonies.coremod.colony.buildings.workerbuildings;

import com.google.common.collect.ImmutableList;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Disease;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.entity.ai.citizen.healer.Patient;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.Suppression.OVERRIDE_EQUALS;

/**
 * Class of the hospital building.
 */
@SuppressWarnings(OVERRIDE_EQUALS)
public class BuildingHospital extends AbstractBuilding
{
    /**
     * The hospital string.
     */
    private static final String HOSPITAL_DESC = "hospital";

    /**
     * Max building level of the hospital.
     */
    private static final int MAX_BUILDING_LEVEL = 5;

    /**
     * Map from beds to patients, 0 is empty.
     */
    @NotNull
    private final Map<BlockPos, Integer> bedMap = new HashMap<>();

    /**
     * Map of patients of this hospital.
     */
    private final Map<Integer, Patient> patients = new HashMap<>();
    private List<Patient> patientSnapshot;

    /**
     * Instantiates a new hospital building.
     *
     * @param c the colony.
     * @param l the location
     */
    public BuildingHospital(final IColony c, final BlockPos l)
    {
        super(c, l);
    }

    @NotNull
    @Override
    public String getSchematicName()
    {
        return HOSPITAL_DESC;
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return MAX_BUILDING_LEVEL;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        bedMap.clear();
        patients.clear();
        patientSnapshot = null;
        final ListTag bedTagList = compound.getList(TAG_BEDS, Tag.TAG_COMPOUND);
        for (int i = 0; i < bedTagList.size(); ++i)
        {
            final CompoundTag bedCompound = bedTagList.getCompound(i);
            final BlockPos bedPos = BlockPosUtil.read(bedCompound, TAG_POS);
            if (!bedMap.containsKey(bedPos))
            {
                bedMap.put(bedPos, bedCompound.getInt(TAG_ID));
            }
        }

        final ListTag patientTagList = compound.getList(TAG_PATIENTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < patientTagList.size(); ++i)
        {
            final CompoundTag patientCompound = patientTagList.getCompound(i);
            final int patientId = patientCompound.getInt(TAG_ID);
            if (!patients.containsKey(patientId))
            {
                patients.put(patientId, new Patient(patientCompound));
            }
        }
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        if (!bedMap.isEmpty())
        {
            @NotNull final ListTag bedTagList = new ListTag();
            for (@NotNull final Map.Entry<BlockPos, Integer> entry : bedMap.entrySet())
            {
                final CompoundTag bedCompound = new CompoundTag();
                BlockPosUtil.write(bedCompound, NbtTagConstants.TAG_POS, entry.getKey());
                bedCompound.putInt(TAG_ID, entry.getValue());
                bedTagList.add(bedCompound);
            }
            compound.put(TAG_BEDS, bedTagList);
        }

        if (!patients.isEmpty())
        {
            @NotNull final ListTag patientTagList = new ListTag();
            for (@NotNull final Patient patient : patients.values())
            {
                final CompoundTag patientCompound = new CompoundTag();
                patient.write(patientCompound);
                patientTagList.add(patientCompound);
            }
            compound.put(TAG_PATIENTS, patientTagList);
        }

        return compound;
    }

    @Override
    public void registerBlockPosition(@NotNull final BlockState blockState, @NotNull final BlockPos pos, @NotNull final Level world)
    {
        super.registerBlockPosition(blockState, pos, world);

        BlockPos registrationPosition = pos;
        if (blockState.getBlock() instanceof BedBlock)
        {
            if (blockState.getValue(BedBlock.PART) == BedPart.FOOT)
            {
                registrationPosition = registrationPosition.relative(blockState.getValue(BedBlock.FACING));
            }

            if (!bedMap.containsKey(registrationPosition))
            {
                bedMap.put(registrationPosition.immutable(), 0);
            }
        }
    }

    /**
     * Get the list of beds.
     *
     * @return immutable copy
     */
    @NotNull
    public List<BlockPos> getBedList()
    {
        return ImmutableList.copyOf(bedMap.keySet());
    }

    /**
     * Get the list of patient files.
     *
     * @return immutable copy.
     */
    public List<Patient> getPatients()
    {
        if (patientSnapshot == null) patientSnapshot = ImmutableList.copyOf(patients.values());
        return patientSnapshot;
    }

    public boolean hasPatient(final Patient patient)
    {
        return patient != null && patients.get(patient.getId()) == patient;
    }

    /**
     * Remove a patient from the list.
     *
     * @param patient the patient to remove.
     */
    public void removePatientFile(final Patient patient)
    {
        if (patients.remove(patient.getId(), patient))
        {
            patientSnapshot = null;
            markDirty();
        }
    }

    @Override
    public Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> getRequiredItemsAndAmount()
    {
        final Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> map = super.getRequiredItemsAndAmount();
        map.put(this::doesAnyPatientRequireStack, new Tuple<>(10, false));
        return map;
    }

    /**
     * Check if any patient requires this.
     *
     * @param stack the stack to test.
     * @return true if so.
     */
    private boolean doesAnyPatientRequireStack(final ItemStack stack)
    {
        for (final Patient patient : patients.values())
        {
            final ICitizenData data = colony.getCitizenManager().getCivilian(patient.getId());
            if (data != null && data.getEntity().isPresent() && data.getEntity().get().getCitizenDiseaseHandler().isSick())
            {
                final String diseaseName = data.getEntity().get().getCitizenDiseaseHandler().getDisease();
                if (!diseaseName.isEmpty())
                {
                    final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(diseaseName);
                    if (disease == null) continue;
                    for (final ItemStack cure : disease.getCure())
                    {
                        if (ItemStack.isSameItem(cure, stack))
                        {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /**
     * Add a new patient to the list.
     *
     * @param citizenId patient to add.
     */
    public void checkOrCreatePatientFile(final int citizenId)
    {
        if (!patients.containsKey(citizenId))
        {
            patients.put(citizenId, new Patient(citizenId));
            patientSnapshot = null;
            markDirty();
        }
    }

    /** Only an actual sleeper owns a bed. An interrupted walk must not leave a reservation behind. */
    public BlockPos findFreeBed()
    {
        for (final BlockPos pos : bedMap.keySet())
        {
            if (canUseBed(pos)) return pos;
        }
        return null;
    }

    public boolean canUseBed(final BlockPos pos)
    {
        final Level level = colony.getWorld();
        if (bedMap.getOrDefault(pos, -1) != 0 || level == null || !level.hasChunkAt(pos)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD
              || state.getValue(BedBlock.OCCUPIED) || !level.isEmptyBlock(pos.above())) return false;
        final BlockPos feet = pos.relative(state.getValue(BedBlock.FACING).getOpposite());
        if (!level.hasChunkAt(feet)) return false;
        final BlockState foot = level.getBlockState(feet);
        return foot.is(state.getBlock()) && foot.getValue(BedBlock.PART) == BedPart.FOOT
                 && foot.getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && !foot.getValue(BedBlock.OCCUPIED);
    }

    public boolean tryAdmit(final BlockPos pos, final AbstractEntityCitizen citizen)
    {
        if (citizen.getCivilianID() <= 0 || citizen.getCitizenData() == null || citizen.getCitizenData().getColony() != colony
              || citizen.getCitizenSleepHandler().isAsleep() || !canUseBed(pos) || !citizen.getCitizenSleepHandler().trySleep(pos)) return false;
        bedMap.put(pos.immutable(), citizen.getCivilianID());
        setBedOccupation(pos, true);
        markDirty();
        citizen.getCitizenDiseaseHandler().setSleepsAtHospital();
        return true;
    }

    public boolean ownsBed(final BlockPos pos, final int id)
    {
        return id > 0 && bedMap.getOrDefault(pos, 0) == id;
    }

    public void registerPatient(final BlockPos bedPos, final int citizenId)
    {
        final int previous = bedMap.getOrDefault(bedPos, -1);
        if (previous < 0 || citizenId < 0 || previous == citizenId || (citizenId != 0 && (previous != 0 || !canUseBed(bedPos)))) return;
        bedMap.put(bedPos.immutable(), citizenId);
        setBedOccupation(bedPos, citizenId != 0);
        markDirty();
    }

    /** Release only this patient's reservation, even if the nearest hospital has changed. */
    public void discharge(final int id)
    {
        if (id <= 0) return;
        final Patient file = patients.get(id);
        if (file != null) removePatientFile(file);
        for (final Map.Entry<BlockPos, Integer> entry : bedMap.entrySet())
        {
            if (entry.getValue() == id && setBedOccupation(entry.getKey(), false))
            {
                entry.setValue(0);
                markDirty();
            }
        }
    }

    private boolean setBedOccupation(final BlockPos pos, final boolean occupied)
    {
        final Level level = colony.getWorld();
        if (level == null || !level.hasChunkAt(pos)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) return true;
        final BlockPos feet = pos.relative(state.getValue(BedBlock.FACING).getOpposite());
        if (!level.hasChunkAt(feet)) return false;
        if (!occupied)
        {
            for (final var player : level.players())
            {
                if (player.isSleeping() && pos.equals(player.getSleepingPos().orElse(null))) return true;
            }
        }
        if (state.getValue(BedBlock.OCCUPIED) != occupied) level.setBlock(pos, state.setValue(BedBlock.OCCUPIED, occupied), 3);
        final BlockState foot = level.getBlockState(feet);
        if (foot.is(state.getBlock()) && foot.getValue(BedBlock.PART) == BedPart.FOOT
              && foot.getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && foot.getValue(BedBlock.OCCUPIED) != occupied)
        {
            level.setBlock(feet, foot.setValue(BedBlock.OCCUPIED, occupied), 3);
        }
        return true;
    }

    @Override
    public void onWakeUp()
    {
        final Level level = colony.getWorld();
        if (level == null) return;
        final var iterator = bedMap.entrySet().iterator();
        while (iterator.hasNext())
        {
            final var entry = iterator.next();
            final BlockPos pos = entry.getKey();
            if (!level.hasChunkAt(pos)) continue;
            final BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD)
            {
                iterator.remove();
                markDirty();
                continue;
            }
            if (entry.getValue() == 0) continue;
            final ICitizenData data = colony.getCitizenManager().getCivilian(entry.getValue());
            final boolean sleeping = data != null && data.isAsleep() && pos.equals(data.getBedPos());
            if (sleeping)
            {
                if (!state.getValue(BedBlock.OCCUPIED)) setBedOccupation(pos, true);
            }
            else if (setBedOccupation(pos, false))
            {
                entry.setValue(0);
                markDirty();
            }
        }
    }

    @Override
    public boolean canEat(final ItemStack stack)
    {
        for (final Disease disease : IColonyManager.getInstance().getCompatibilityManager().getDiseases())
        {
            for (final ItemStack cure : disease.getCure())
            {
                if (ItemStack.isSameItem(cure, stack))
                {
                    return false;
                }
            }
        }

        return super.canEat(stack);
    }
}
