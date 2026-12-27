package com.minecolonies.coremod.colony.buildings.modules;

import java.util.ArrayList;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.colony.fields.IField;
import com.minecolonies.coremod.util.CollectorUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Abstract class to list all fields (assigned) to a building.
 */
public abstract class FieldsModule extends AbstractBuildingModule implements IPersistentModule, IBuildingModule
{
    /**
     * NBT tag to store assign manually.
     */
    private static final String TAG_ASSIGN_MANUALLY = "assign";

    /**
     * A map of fields, along with their unix timestamp of when they can next be checked again.
     */
    private final Map<IField, Instant> checkedFields = new HashMap<>();

    /**
     * The field the citizen is currently working on.
     */
    @Nullable
    private IField currentField;

    /**
     * Fields should be assigned manually to the citizen.
     */
    private boolean shouldAssignManually = false;

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        shouldAssignManually = compound.getBoolean(TAG_ASSIGN_MANUALLY);
    }

    @Override
    public void serializeNBT(final CompoundTag compound)
    {
        compound.putBoolean(TAG_ASSIGN_MANUALLY, shouldAssignManually);
    }

    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeBoolean(shouldAssignManually);
        buf.writeInt(getMaxFieldCount());
    }

    /**
     * Getter to obtain the maximum field count.
     *
     * @return an integer stating the maximum field count.
     */
    protected abstract int getMaxFieldCount();

    /**
     * Get the class type which is expected for the fields to have.
     *
     * @return the class type.
     */
    public abstract Class<?> getExpectedFieldType();

    /**
     * Getter of the current field.
     *
     * @return a field object.
     */
    @Nullable
    public IField getCurrentField()
    {
        if (currentField != null && !building.getID().equals(currentField.getBuildingId()))
        {
            currentField = null;
        }
        return currentField;
    }

    /**
     * Retrieves the field to work on for the citizen, as long as the current field has work, it will keep returning that field.
     * Else it will retrieve a random field to work on for the citizen.
     * This method will also automatically claim any fields that are not in use if the building is on automatic assignment mode.
     *
     * @return a field to work on.
     */
    @Nullable
    public IField getFieldToWorkOn()
    {
        if (getCurrentField() != null)
        {
            return currentField;
        }

        Instant now = Instant.now();
        for (IField field : getOwnedFields().stream().collect(CollectorUtils.toShuffledList()))
        {
            if (!checkedFields.containsKey(field) || now.isAfter(checkedFields.get(field)))
            {
                checkedFields.remove(field);
                currentField = field;
                return field;
            }
        }
        return null;
    }

    /**
     * Retrieves the nearest eligible field to a worker's current position.
     * The existing field remains selected until it is explicitly reset, and the
     * checked-field timeout is applied exactly as it is by {@link #getFieldToWorkOn()}.
     *
     * @param referencePosition the position from which field distance is measured
     * @return the nearest eligible field, or {@code null} if every owned field is waiting
     */
    @Nullable
    public IField getFieldToWorkOnNearestTo(@NotNull final BlockPos referencePosition)
    {
        return getFieldToWorkOnNearestTo(referencePosition, getOwnedFields());
    }

    /** Use the snapshot collected by claimAndGetOwnedFields in the same AI decision. */
    @Nullable
    public IField getFieldToWorkOnNearestTo(@NotNull final BlockPos referencePosition, @NotNull final List<IField> owned)
    {
        if (getCurrentField() != null)
        {
            return currentField;
        }

        final Instant now = Instant.now();
        IField nearestField = null;
        long nearestDistance = Long.MAX_VALUE;
        for (final IField field : owned)
        {
            if (!building.getID().equals(field.getBuildingId())) continue;
            final Instant checkedUntil = checkedFields.get(field);
            if (checkedUntil != null && !now.isAfter(checkedUntil))
            {
                continue;
            }

            checkedFields.remove(field);
            final BlockPos fieldPosition = field.getPosition();
            final long deltaX = (long) fieldPosition.getX() - referencePosition.getX();
            final long deltaZ = (long) fieldPosition.getZ() - referencePosition.getZ();
            final long distance = deltaX * deltaX + deltaZ * deltaZ;
            if (distance < nearestDistance)
            {
                nearestField = field;
                nearestDistance = distance;
            }
        }

        currentField = nearestField;
        return nearestField;
    }

    /**
     * Returns list of owned fields.
     *
     * @return a list of field objects.
     */
    @NotNull
    public final List<IField> getOwnedFields()
    {
        return getFields().stream().filter(f -> building.getID().equals(f.getBuildingId())).toList();
    }

    /**
     * Returns list of fields.
     *
     * @return a list of field objects.
     */
    @NotNull
    public abstract List<IField> getFields();

    /**
     * Attempt to automatically claim free fields, if possible and if any fields are available.
     */
    public void claimFields()
    {
        claimAndGetOwnedFields();
    }

    /**
     * Scan the colony once, even when every free field is unsuitable or this
     * building is already full. Keep the colony's order for distance ties.
     */
    @NotNull
    public final List<IField> claimAndGetOwnedFields()
    {
        final List<IField> fields = getFields();
        final BlockPos owner = building.getID();
        final List<IField> owned = new ArrayList<>();
        for (final IField field : fields)
        {
            if (owner.equals(field.getBuildingId())) owned.add(field);
        }

        final int capacity = getMaxFieldCount();
        if (shouldAssignManually || owned.size() >= capacity) return owned;
        final int before = owned.size();
        for (final IField field : fields)
        {
            if (!field.isTaken() && getExpectedFieldType().isInstance(field) && canAssignFieldOverride(field, owned))
            {
                field.setBuilding(owner);
                owned.add(field);
                if (owned.size() == capacity) break;
            }
        }
        if (before != owned.size())
        {
            markDirty();
            owned.clear();
            for (final IField field : fields)
            {
                if (owner.equals(field.getBuildingId())) owned.add(field);
            }
        }
        return owned;
    }

    protected boolean canAssignFieldOverride(final IField field, final List<IField> owned)
    {
        return canAssignFieldOverride(field);
    }

    /**
     * Returns list of free fields.
     *
     * @return a list of field objects.
     */
    public final List<IField> getFreeFields()
    {
        return getFields().stream().filter(field -> !field.isTaken()).toList();
    }

    /**
     * Method called to assign a field to the building.
     *
     * @param field the field to add.
     */
    public void assignField(final IField field)
    {
        if (canAssignField(field))
        {
            field.setBuilding(building.getID());
            markDirty();
        }
    }

    /**
     * Check to see if a new field can be assigned to the worker.
     *
     * @param field the field which is being added.
     * @return true if so.
     */
    public final boolean canAssignField(IField field)
    {
        if (field.isTaken() || !getExpectedFieldType().isInstance(field)) return false;
        final List<IField> owned = getOwnedFields();
        return owned.size() < getMaxFieldCount() && canAssignFieldOverride(field, owned);
    }

    @Override
    public void markDirty()
    {
        super.markDirty();
        building.getColony().getBuildingManager().markFieldsDirty();
    }

    /**
     * Additional checks to see if this field can be assigned to the building.
     *
     * @param field the field which is being added.
     * @return true if so.
     */
    protected abstract boolean canAssignFieldOverride(IField field);

    /**
     * Getter for the assign manually.
     *
     * @return true if he should.
     */
    public final boolean assignManually()
    {
        return shouldAssignManually;
    }

    /**
     * Checks if the building has any fields.
     *
     * @return true if he has none.
     */
    public final boolean hasNoFields()
    {
        return getOwnedFields().isEmpty();
    }

    /**
     * Switches the assign manually of the building.
     *
     * @param assignManually true if assignment should be manual.
     */
    public final void setAssignManually(final boolean assignManually)
    {
        this.shouldAssignManually = assignManually;
    }

    /**
     * Method called to free a field.
     *
     * @param field the field to be freed.
     */
    public void freeField(final IField field)
    {
        if (!building.getID().equals(field.getBuildingId())) return;
        field.resetOwningBuilding();
        checkedFields.remove(field);
        if (Objects.equals(currentField, field)) currentField = null;
        markDirty();
    }

    /**
     * Resets the current field if the worker indicates this field should no longer be worked on.
     */
    public void resetCurrentField()
    {
        if (currentField != null)
        {
            checkedFields.put(currentField, Instant.now().plus(getFieldCheckTimeoutSeconds(), ChronoUnit.SECONDS));
        }
        currentField = null;
    }

    /**
     * Get the timeout for fields to be allowed to be checked again.
     */
    protected abstract int getFieldCheckTimeoutSeconds();
}
