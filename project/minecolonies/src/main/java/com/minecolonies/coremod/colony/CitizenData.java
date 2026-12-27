package com.minecolonies.coremod.colony;

import net.minecraft.world.entity.Pose;
import com.minecolonies.coremod.colony.buildings.modules.BedHandlingModule;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenSleepHandler;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.colony.CitizenNameFile;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsJob;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.interactionhandling.IInteractionResponseHandler;
import com.minecolonies.api.colony.jobs.IJob;
import com.minecolonies.api.colony.jobs.registry.IJobDataManager;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.entity.citizen.AbstractCivilianEntity;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.entity.citizen.citizenhandlers.ICitizenSkillHandler;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.quests.IQuestDeliveryObjective;
import com.minecolonies.api.quests.IQuestInstance;
import com.minecolonies.api.quests.IQuestManager;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.constant.Suppression;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.coremod.colony.interactionhandling.QuestDeliveryInteraction;
import com.minecolonies.coremod.colony.interactionhandling.QuestDialogueInteraction;
import com.minecolonies.coremod.colony.interactionhandling.ServerCitizenInteraction;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenHappinessHandler;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenMournHandler;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenSkillHandler;
import com.minecolonies.coremod.util.AttributeModifierUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.*;

import static com.minecolonies.api.entity.citizen.AbstractEntityCitizen.*;
import static com.minecolonies.api.research.util.ResearchConstants.HEALTH_BOOST;
import static com.minecolonies.api.research.util.ResearchConstants.WALKING;
import static com.minecolonies.api.util.ItemStackUtils.CAN_EAT;
import static com.minecolonies.api.util.constant.BuildingConstants.TAG_ACTIVE;
import static com.minecolonies.api.util.constant.CitizenConstants.*;
import static com.minecolonies.api.util.constant.ColonyConstants.UPDATE_SUBSCRIBERS_INTERVAL;
import static com.minecolonies.api.util.constant.Constants.TAG_STRING;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * Extra data for Citizens.
 */
@SuppressWarnings({Suppression.BIG_CLASS, "PMD.ExcessiveClassLength"})
public class CitizenData implements ICitizenData
{
    /**
     * The max health.
     */
    public static final float MAX_HEALTH = 20.0F;

    /**
     * Max levels of an attribute a citizen may initially have.
     */
    private static final int LETTERS_IN_THE_ALPHABET = 26;

    /**
     * Minimum saturation of a citizen.
     */
    private static final int MIN_SATURATION = 0;

    /**
     * Possible texture suffixes.
     */
    public static final List<String> SUFFIXES = Arrays.asList("_b", "_d", "_a", "_w");

    /**
     * Number of sound profiles.
     */
    private static final int NUM_SOUND_PROFILES = 4;

    /**
     * The unique citizen id.
     */
    private final int id;

    /**
     * The colony the citizen belongs to.
     */
    private final IColony colony;

    /**
     * Inventory of the citizen.
     */
    protected InventoryCitizen inventory;

    /**
     * The name of the citizen.
     */
    private String name;

    /**
     * Boolean gender, true = female, false = male.
     */
    private boolean female;

    /**
     * Whether the citizen is still a child
     */
    private boolean isChild = false;
    private int childGrowthTicks;

    /**
     * Boolean paused, true = paused, false = working.
     */
    private boolean paused;

    /**
     * If restart is scheduled.
     */
    private boolean restartScheduled;

    /**
     * Report end message to:
     */
    private ServerPlayer originPlayerRestart;

    /**
     * The id of the citizens texture.
     */
    private int textureId;

    /**
     * If the citizen is asleep right now.
     */
    private boolean isAsleep;

    /**
     * The citizens current bedBos.
     */
    private BlockPos bedPos = BlockPos.ZERO;

    /**
     * The home building of the citizen.
     */
    @Nullable
    private IBuilding homeBuilding;

    /**
     * The job of the citizen.
     */
    private IJob<?> job;

    /**
     * If the citizen is dirty (Has to be updated on client side).
     */
    private int dirty = Integer.MAX_VALUE;

    /**
     * Its entitity.
     */
    @NotNull
    private WeakReference<AbstractEntityCitizen> entity = new WeakReference<>(null);

    // A recalled citizen can have an older entity in a chunk which has not loaded again yet.
    private static final String ENTITY_UUID = "residentEntity";
    @Nullable private UUID residentEntity;

    public boolean acceptsEntity(final UUID uuid)
    {
        return residentEntity == null || residentEntity.equals(uuid);
    }

    /** Only the manager may authorize a new incarnation after successfully adding it to the level. */
    public void authorizeSpawn(final UUID uuid)
    {
        residentEntity = uuid;
    }

    /**
     * The citizens saturation at the current moment.
     */
    private double saturation;

    /**
     * Variable indicating if a citizen just ate.
     */
    private boolean justAte;

    /**
     * The last position of the citizen.
     */
    private BlockPos lastPosition = new BlockPos(0, 0, 0);

    /**
     * The citizen happiness handler.
     */
    private final CitizenHappinessHandler citizenHappinessHandler;

    /**
     * The citizen happiness handler.
     */
    private final CitizenMournHandler citizenMournHandler;

    /**
     * The citizen skill handler.
     */
    private final CitizenSkillHandler citizenSkillHandler;

    /**
     * The citizen chat options on the server side.
     */
    protected final Map<Component, IInteractionResponseHandler> citizenChatOptions = new HashMap<>();

    /**
     * If idle at job.
     */
    private boolean idle;

    /**
     * The texture suffix.
     */
    private String textureSuffix;

    /**
     * The status icon to display
     */
    private VisibleCitizenStatus status;

    /**
     * The citizen data random.
     */
    private Random random = new Random();

    /**
     * Chance to complain for having no guard nearby
     */
    private static final int NO_GUARD_COMPLAIN_CHANCE = 10;

    /**
     * Consumed position to determine the next position to respawn at.
     */
    private BlockPos nextRespawnPos = null;

    /**
     * Parents of the citizen.
     */
    private Tuple<String, String> parents = new Tuple<>("", "");

    /**
     * Alive children of the citizen
     */
    private Set<Integer> children = new HashSet<>();

    /**
     * Alive siblings of the citizen.
     */
    private Set<Integer> siblings = new HashSet<>();

    /**
     * Alive partner of the citizen.
     */
    private Integer partner = 0;

    // Numeric roster slots are reused. Only residents referenced by a grave need a persistent identity.
    private static final String FAMILY_ID = "familyIdentity";
    private static final String GRAVE_RELATIVES = "graveRelatives";
    @Nullable private UUID familyId;

    /**
     * If the job is currently active.
     */
    private boolean isWorking = false;

    /**
     * The inactivity timer in seconds.
     */
    private int inactivityTimer = DISABLED;

    /**
     * The list of available quests the citizen can give out.
     */
    private final List<ResourceLocation> availableQuests = new ArrayList<>();

    /**
     * The list of participating quests the citizen can give out.
     */
    private final List<ResourceLocation> participatingQuests = new ArrayList<>();

    /**
     * Tracking quests the citizen was the quest giver in.
     */
    private final List<ResourceLocation> finishedQuests = new ArrayList<>();

    /**
     * Tracking quests the citizen participated in.
     */
    private final List<ResourceLocation> finishedQuestParticipation = new ArrayList<>();

    /**
     * The sound profile index.
     */
    private int soundProfile;

    /**
     * Create a CitizenData given an ID. Used as a super-constructor or during loading.
     *
     * @param id     ID of the Citizen.
     * @param colony Colony the Citizen belongs to.
     */
    public CitizenData(final int id, final IColony colony)
    {
        this.id = id;
        this.colony = colony;
        inventory = new InventoryCitizen("Minecolonies Inventory", true, this);
        this.citizenHappinessHandler = new CitizenHappinessHandler(this);
        this.citizenMournHandler = new CitizenMournHandler(this);
        this.citizenSkillHandler = new CitizenSkillHandler();
    }

    @Override
    public void onResponseTriggered(@NotNull final Component key, final int responseId, final Player player)
    {
        final IInteractionResponseHandler option = citizenChatOptions.get(key);
        if (option != null)
        {
            option.onServerResponseTriggered(responseId, player, this);
            markDirty(0);
        }
    }

    /**
     * Return the entity instance of the citizen data. Respawn the citizen if needed.
     *
     * @return {@link AbstractEntityCitizen} of the citizen data.
     */
    @Override
    @NotNull
    public Optional<AbstractEntityCitizen> getEntity()
    {
        final AbstractEntityCitizen citizen = entity.get();
        return Optional.ofNullable(citizen);
    }

    @Override
    public int getSoundProfile()
    {
        return soundProfile;
    }

    @Override
    public void setEntity(@Nullable final AbstractCivilianEntity citizen)
    {
        if (entity.get() != null)
        {
            entity.clear();
        }

        if (citizen != null)
        {
            residentEntity = citizen.getUUID();
            entity = new WeakReference<>((AbstractEntityCitizen) citizen);
            citizen.setCivilianData(this);
        }
    }

    @Override
    public void markDirty(final int time)
    {
        dirty = Math.min(dirty, time);
        if (isDirty())
        {
            colony.getCitizenManager().markDirty();
        }
    }

    /** Malformed or one-part name packs need not provide a surname. */
    private static String namePart(final Random rand, final List<String> names, final String fallback)
    {
        if (names == null || names.isEmpty()) return fallback;
        final int start = rand.nextInt(names.size());
        for (int offset = 0; offset < names.size(); ++offset)
        {
            final String part = names.get((start + offset) % names.size());
            if (part != null && !part.isBlank()) return part.strip();
        }
        return fallback;
    }

    /**
     * Returns a random capital letter from the alphabet.
     *
     * @param rand Random object.
     * @return Random capital letter.
     */
    private static char getRandomLetter(@NotNull final Random rand)
    {
        return (char) (rand.nextInt(LETTERS_IN_THE_ALPHABET) + 'A');
    }

    @Override
    public int hashCode()
    {
        return id;
    }

    @SuppressWarnings(Suppression.TOO_MANY_RETURNS)
    @Override
    public boolean equals(final Object o)
    {
        if (this == o)
        {
            return true;
        }
        if (o == null || getClass() != o.getClass())
        {
            return false;
        }

        final CitizenData data = (CitizenData) o;

        if (id != data.id)
        {
            return false;
        }

        return colony != null ? (data.colony != null && colony.getID() == data.colony.getID()) : (data.colony == null);
    }

    @Override
    public IColony getColony()
    {
        return colony;
    }

    @Override
    public int getId()
    {
        return id;
    }

    @Override
    public void initForNewCivilian()
    {
        //Assign the gender before name
        female = random.nextBoolean();
        textureSuffix = SUFFIXES.get(random.nextInt(SUFFIXES.size()));
        soundProfile = random.nextInt(NUM_SOUND_PROFILES);
        paused = false;
        name = generateName(random, female, getColony(), getColony().getCitizenNameFile());
        textureId = random.nextInt(255);

        saturation = MAX_SATURATION;
        final int levelCap = (int) colony.getOverallHappiness();

        citizenSkillHandler.init(levelCap);

        markDirty(0);
    }

    /**
     * Initializes the entities values from citizen data.
     */
    @Override
    public void initEntityValues()
    {
        if (!getEntity().isPresent())
        {
            return;
        }

        final AbstractEntityCitizen citizen = getEntity().get();

        citizen.setCitizenId(getId());
        citizen.getCitizenColonyHandler().setColonyId(getColony().getID());

        citizen.setIsChild(isChild());
        citizen.setCustomName(Component.literal(getName()));

        citizen.getAttribute(Attributes.MAX_HEALTH).setBaseValue(BASE_MAX_HEALTH);

        citizen.setFemale(isFemale());
        citizen.setTextureId(getTextureId());

        citizen.getEntityData().set(DATA_COLONY_ID, colony.getID());
        citizen.getEntityData().set(DATA_CITIZEN_ID, citizen.getCivilianID());
        citizen.getEntityData().set(DATA_IS_FEMALE, citizen.isFemale() ? 1 : 0);
        citizen.getEntityData().set(DATA_TEXTURE, citizen.getTextureId());
        citizen.getEntityData().set(DATA_TEXTURE_SUFFIX, getTextureSuffix());
        citizen.getEntityData().set(DATA_IS_ASLEEP, isAsleep());
        citizen.getEntityData().set(DATA_IS_CHILD, isChild());
        citizen.getEntityData().set(DATA_BED_POS, getBedPos());
        citizen.getEntityData().set(DATA_JOB, getJob() == null ? "" : getJob().getJobRegistryEntry().getKey().toString());
        citizen.getEntityData().set(DATA_STYLE, colony.getTextureStyleId());

        if (isAsleep() && !BlockPos.ZERO.equals(bedPos) && bedPos.distSqr(citizen.blockPosition()) <= 9)
        {
            citizen.setSleepingPos(bedPos);
            citizen.setPose(Pose.SLEEPING);
        }
        else if (isAsleep() || citizen.getSleepingPos().isPresent() || citizen.getPose() == Pose.SLEEPING)
        {
            citizen.getCitizenSleepHandler().onWakeUp();
        }

        citizen.getCitizenExperienceHandler().updateLevel();

        setLastPosition(citizen.blockPosition());

        citizen.getCitizenJobHandler().onJobChanged(citizen.getCitizenJobHandler().getColonyJob());

        applyResearchEffects();

        applyItemModifiers(citizen);

        markDirty(0);
    }

    /**
     * Upon loading/registering an entity we also apply item modifiers to it
     *
     * @param citizen
     */
    private void applyItemModifiers(AbstractEntityCitizen citizen)
    {
        for (final EquipmentSlot slot : EquipmentSlot.values())
        {
            final ItemStack stack;
            if (slot.isArmor())
            {
                stack = citizen.getInventoryCitizen().getArmorInSlot(slot);
            }
            else
            {
                stack = citizen.getItemBySlot(slot);
            }

            if (!ItemStackUtils.isEmpty(stack))
            {
                citizen.getAttributes().addTransientAttributeModifiers(stack.getAttributeModifiers(slot));
            }
        }
    }

    /**
     * Generates a random name from a set of names.
     *
     * @param rand   Random object.
     * @param female the gender
     * @param colony the colony.
     * @return Name of the citizen.
     */
    public static String generateName(@NotNull final Random rand, final boolean female, final IColony colony, final CitizenNameFile file)
    {
        return uniqueName(rand, female, colony, file, null, null, null);
    }

    @Override
    public void generateName(@NotNull final Random rand, final String firstParentName, final String secondParentName, final CitizenNameFile file)
    {
        this.name = uniqueName(rand, female, colony, file, firstParentName, secondParentName, this);
    }

    private static String uniqueName(final Random rand, final boolean female, final IColony colony, final CitizenNameFile file,
      final String firstParent, final String secondParent, final ICitizenData self)
    {
        final boolean eastern = file.order == CitizenNameFile.NameOrder.EASTERN;
        final String firstFamily = surname(firstParent, file.parts, eastern);
        final String secondFamily = surname(secondParent, file.parts, eastern);
        final List<ICitizenData> residents = colony.getCitizenManager().getCitizenSnapshot();
        final List<String> names = female ? file.femalefirstNames : file.maleFirstNames;
        String candidate = composeName(rand, names, file, firstFamily, secondFamily, eastern);
        for (final ICitizenData other : residents)
        {
            if (other == self || !candidate.equals(other.getName())) continue;

            final Set<String> used = new HashSet<>();
            for (final ICitizenData resident : residents)
            {
                if (resident != self) used.add(resident.getName());
            }
            // A custom pack may have fewer possible names than citizens, even with two parents.
            for (int retry = 0; retry < 16; ++retry)
            {
                candidate = composeName(rand, names, file, firstFamily, secondFamily, eastern);
                if (!used.contains(candidate)) return candidate;
            }
            int suffix = 2;
            while (used.contains(candidate + " " + suffix)) ++suffix;
            return candidate + " " + suffix;
        }
        return candidate;
    }

    private static String surname(final String parent, final int parts, final boolean eastern)
    {
        if (parent == null || parent.isBlank() || parts <= 1) return "";
        final String full = parent.strip();
        final int split = !eastern && parts == 3 ? full.lastIndexOf(' ') : full.indexOf(' ');
        if (split < 0) return "";
        return eastern ? full.substring(0, split) : full.substring(split + 1).strip();
    }

    private static String composeName(final Random rand, final List<String> names, final CitizenNameFile file,
      final String firstFamily, final String secondFamily, final boolean eastern)
    {
        final String given = namePart(rand, names, "Alex");
        if (file.parts <= 1) return given;
        final boolean first = (!firstFamily.isEmpty() || !secondFamily.isEmpty()) && rand.nextBoolean();
        final String selected = first ? firstFamily : secondFamily;
        final String inherited = first ? secondFamily : firstFamily;
        final String family = selected.isEmpty() ? namePart(rand, file.surnames, inherited) : selected;
        if (family.isEmpty()) return given;
        if (eastern) return family + " " + given;
        if (file.parts != 3) return given + " " + family;
        final String initial = inherited.isEmpty() ? String.valueOf(getRandomLetter(rand))
          : inherited.substring(0, inherited.offsetByCodePoints(0, 1));
        return given + " " + initial + ". " + family;
    }

    @Override
    public boolean isRelatedTo(final ICitizenData data)
    {
        return siblings.contains(data.getId()) || children.contains(data.getId()) || partner == data.getId() || parents.getA().equals(data.getName()) || parents.getB()
          .equals(data.getName());
    }

    @Override
    public boolean doesLiveWith(final ICitizenData data)
    {
        return data.getHomeBuilding() != null && getHomeBuilding() != null && data.getHomeBuilding().getPosition().equals(getHomeBuilding().getPosition());
    }

    @Override
    public String getName()
    {
        return name;
    }

    @Override
    public boolean isFemale()
    {
        return female;
    }

    @Override
    public void setGenderAndGenerateName(final boolean isFemale)
    {
        this.female = isFemale;
        this.name = generateName(random, isFemale, getColony(), getColony().getCitizenNameFile());
        markDirty(0);
    }

    @Override
    public void setGender(final boolean isFemale)
    {
        this.female = isFemale;
    }

    @Override
    public void setPaused(final boolean p)
    {
        this.paused = p;
        markDirty(40);
    }

    @Override
    public boolean isPaused()
    {
        return paused;
    }

    @Override
    public int getTextureId()
    {
        return textureId;
    }

    @Override
    public boolean isDirty()
    {
        return dirty <= 0;
    }

    @Override
    public void clearDirty()
    {
        if (isDirty())
        {
            dirty = Integer.MAX_VALUE;
        }

        // Integer.MAX_VALUE means no pending update, not a century-long timer.
        if (dirty > 0 && dirty != Integer.MAX_VALUE)
        {
            dirty -= UPDATE_SUBSCRIBERS_INTERVAL;
            if (isDirty())
            {
                colony.getCitizenManager().markDirty();
            }
        }
    }

    @Override
    public void onRemoveBuilding(final IBuilding building)
    {
        if (homeBuilding != null && homeBuilding.getID().equals(building.getID()))
        {
            setHomeBuilding(null);
        }
    }

    @Override
    @Nullable
    public IBuilding getHomeBuilding()
    {
        return homeBuilding;
    }

    @Override
    public void setHomeBuilding(@Nullable final IBuilding building)
    {
        if (homeBuilding != null && building != null && !homeBuilding.equals(building) && homeBuilding.hasModule(LivingBuildingModule.class))
        {
            homeBuilding.getFirstModuleOccurance(LivingBuildingModule.class).removeCitizen(this);
        }

        if (homeBuilding != null && homeBuilding != building && isAsleep()
              && homeBuilding.hasModule(BedHandlingModule.class)
              && homeBuilding.getFirstModuleOccurance(BedHandlingModule.class).containsBed(bedPos))
        {
            final var live = getEntity().orElse(null);
            if (live != null) live.getCitizenSleepHandler().onWakeUp();
            else
            {
                CitizenSleepHandler.setBedOccupation(colony.getWorld(), bedPos, false);
                setAsleep(false);
            }
        }
        homeBuilding = building;
        markDirty(0);

        if (getEntity().isPresent() && getEntity().get().getCitizenJobHandler().getColonyJob() == null)
        {
            getEntity().get().getCitizenJobHandler().setModelDependingOnJob(null);
        }

        if (!isAsleep()) setBedPos(BlockPos.ZERO);
    }

    @Override
    @Nullable
    public IBuilding getWorkBuilding()
    {
        if (job == null)
        {
            return null;
        }
        return job.getWorkBuilding();
    }

    @Override
    public void updateEntityIfNecessary()
    {
        final var world = colony.getWorld();
        if (world == null) return;
        final Entity current = entity.get();
        if (current != null && current.isAlive()) return;

        colony.getCitizenManager().spawnOrCreateCivilian(this, world, nextRespawnPos != null ? nextRespawnPos : lastPosition, true);
        final Entity spawned = entity.get();
        if (spawned != null && spawned != current && spawned.isAlive()) nextRespawnPos = null;
    }

    @Override
    public IJob<?> getJob()
    {
        return job;
    }

    @Override
    public void setJob(final IJob<?> job)
    {
        final AbstractEntityCitizen current = entity.get();
        if (this.job == job && (job == null || current == null || job.getWorkerAI() != null)) return;
        if (this.job != null && this.job != job)
        {
            final IJob<?> previous = this.job;
            final var previousAI = previous.getWorkerAI();
            this.job = null;
            if (current != null) current.getCitizenJobHandler().setWorkAI(null);
            if (previousAI != null) previousAI.onRemoval();
            previous.onRemoval();
        }
        this.job = job;
        if (colony != null) colony.getCitizenManager().onEmploymentChanged(this);
        if (current != null) current.getCitizenJobHandler().onJobChanged(job);
        markDirty(0);
    }

    @Override
    @Nullable
    public <J extends IJob<?>> J getJob(@NotNull final Class<J> type)
    {
        if (type.isInstance(job))
        {
            return type.cast(job);
        }

        return null;
    }

    @Override
    public void serializeViewNetworkData(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeUtf(name);
        buf.writeBoolean(female);

        final AbstractEntityCitizen resident = entity.get();
        buf.writeInt(resident == null ? -1 : resident.getId());

        buf.writeBoolean(paused);

        buf.writeBoolean(isChild);

        buf.writeBoolean(homeBuilding != null);
        if (homeBuilding != null)
        {
            buf.writeBlockPos(homeBuilding.getID());
        }

        final IBuilding workplace = getWorkBuilding();
        buf.writeBoolean(workplace != null);
        if (workplace != null)
        {
            buf.writeBlockPos(workplace.getID());
        }

        buf.writeDouble(getSaturation());
        buf.writeDouble(citizenHappinessHandler.getHappiness(getColony(), this));

        buf.writeNbt(citizenSkillHandler.write());

        buf.writeUtf((job != null) ? job.getJobRegistryEntry().getTranslationKey() : "");

        buf.writeInt(colony.getID());

        final CompoundTag compound = new CompoundTag();
        inventory.write(compound);
        buf.writeNbt(compound);
        buf.writeBlockPos(lastPosition);

        // Keep the fixed-width count on the wire. Evaluate visibility only once per option.
        final int countAt = buf.writerIndex();
        buf.writeInt(0);
        if (!citizenChatOptions.isEmpty())
        {
            final var world = colony.getWorld();
            if (world != null)
            {
                int count = 0;
                for (final IInteractionResponseHandler option : citizenChatOptions.values())
                {
                    if (option.isVisible(world))
                    {
                        buf.writeNbt(option.serializeNBT());
                        count++;
                    }
                }
                buf.setInt(countAt, count);
            }
        }

        final CompoundTag happinessCompound = new CompoundTag();
        citizenHappinessHandler.write(happinessCompound);
        buf.writeNbt(happinessCompound);

        buf.writeInt(status != null ? status.getId() : -1);

        buf.writeBoolean(job != null);
        if (job != null)
        {
            job.serializeToView(buf);
        }

        buf.writeInt(partner);
        buf.writeInt(siblings.size());
        for (int sibling : siblings)
        {
            buf.writeInt(sibling);
        }
        buf.writeInt(children.size());
        for (int child : children)
        {
            buf.writeInt(child);
        }
        buf.writeUtf(parents.getA());
        buf.writeUtf(parents.getB());

        buf.writeInt(availableQuests.size());
        for (final ResourceLocation av : availableQuests)
        {
            buf.writeResourceLocation(av);
        }

        buf.writeInt(participatingQuests.size());
        for (final ResourceLocation av : participatingQuests)
        {
            buf.writeResourceLocation(av);
        }
    }

    @Override
    public void increaseSaturation(final double extraSaturation)
    {
        this.saturation = Math.min(MAX_SATURATION, this.saturation + Math.abs(extraSaturation));
    }

    @Override
    public void decreaseSaturation(final double extraSaturation)
    {
        if (colony != null && colony.isActive())
        {
            this.saturation = Math.max(MIN_SATURATION, this.saturation - Math.abs(extraSaturation * MineColonies.getConfig().getServer().foodModifier.get()));
            this.justAte = false;
        }
    }

    @Override
    public void setName(final String name)
    {
        this.name = name;
    }

    @Override
    public void setLastPosition(final BlockPos lastPosition)
    {
        this.lastPosition = lastPosition;
    }

    @Override
    public BlockPos getLastPosition()
    {
        return lastPosition;
    }

    @Override
    public double getSaturation()
    {
        return this.saturation;
    }

    @Override
    public void setSaturation(final double saturation)
    {
        this.saturation = saturation;
    }

    @Override
    public InventoryCitizen getInventory()
    {
        return inventory;
    }

    @Override
    public boolean isAsleep()
    {
        return isAsleep;
    }

    @Override
    public BlockPos getBedPos()
    {
        return bedPos;
    }

    @Override
    public void setAsleep(final boolean asleep)
    {
        isAsleep = asleep;
    }

    @Override
    public void setBedPos(final BlockPos bedPos)
    {
        this.bedPos = bedPos;
    }

    @Override
    public CitizenHappinessHandler getCitizenHappinessHandler()
    {
        return citizenHappinessHandler;
    }

    @Override
    public CitizenMournHandler getCitizenMournHandler()
    {
        return citizenMournHandler;
    }

    @Override
    public ICitizenSkillHandler getCitizenSkillHandler()
    {
        return citizenSkillHandler;
    }

    @Override
    public void scheduleRestart(final ServerPlayer player)
    {
        originPlayerRestart = player;
        restartScheduled = true;
    }

    @Override
    public boolean shouldRestart()
    {
        return restartScheduled;
    }

    @Override
    public void restartDone()
    {
        restartScheduled = false;
        MessageUtils.format(MESSAGE_CITIZEN_RESTARTED, getName()).sendTo(originPlayerRestart);
    }

    @Override
    public void setIsChild(final boolean isChild)
    {
        if (this.isChild == isChild) return;
        this.isChild = isChild;
        if (colony != null) colony.getCitizenManager().onEmploymentChanged(this);
        if (!isChild) childGrowthTicks = 0;
        final var citizen = entity.get();
        if (citizen != null) citizen.setIsChild(isChild);
        markDirty(0);
        if (colony != null) colony.updateHasChilds();
    }

    public int getChildGrowthTicks()
    {
        return childGrowthTicks;
    }

    public void setChildGrowthTicks(final int ticks)
    {
        if (isChild) childGrowthTicks = Math.max(0, ticks);
    }

    @Override
    public boolean isChild()
    {
        return isChild;
    }

    @Override
    public boolean justAte()
    {
        return this.justAte;
    }

    @Override
    public void setJustAte(final boolean justAte)
    {
        this.justAte = justAte;
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag nbtTagCompound = new CompoundTag();

        nbtTagCompound.putInt(TAG_ID, id);
        if (familyId != null) nbtTagCompound.putUUID(FAMILY_ID, familyId);
        if (residentEntity != null) nbtTagCompound.putUUID(ENTITY_UUID, residentEntity);
        nbtTagCompound.putString(TAG_NAME, name);
        nbtTagCompound.putString(TAG_SUFFIX, textureSuffix);
        nbtTagCompound.putInt(TAG_SOUND_PROFILE, soundProfile);

        nbtTagCompound.putBoolean(TAG_FEMALE, female);
        nbtTagCompound.putBoolean(TAG_PAUSED, paused);
        nbtTagCompound.putBoolean(TAG_CHILD, isChild);
        if (isChild && childGrowthTicks > 0) nbtTagCompound.putInt("childGrowthTicks", childGrowthTicks);
        nbtTagCompound.putInt(TAG_TEXTURE, textureId);

        nbtTagCompound.put(TAG_NEW_SKILLS, citizenSkillHandler.write());

        BlockPosUtil.write(nbtTagCompound, TAG_POS, getEntity().isPresent() ? getEntity().get().blockPosition() : lastPosition);
        if (nextRespawnPos != null)
        {
            BlockPosUtil.write(nbtTagCompound, TAG_RESPAWN_POS, nextRespawnPos);
        }
        nbtTagCompound.putDouble(TAG_SATURATION, saturation);

        if (job != null)
        {
            @NotNull final Tag jobCompound = job.serializeNBT();
            nbtTagCompound.put("job", jobCompound);
        }

        citizenHappinessHandler.write(nbtTagCompound);
        citizenMournHandler.write(nbtTagCompound);

        inventory.write(nbtTagCompound);

        BlockPosUtil.write(nbtTagCompound, TAG_BEDS, bedPos);
        nbtTagCompound.putBoolean(TAG_ASLEEP, isAsleep);
        nbtTagCompound.putBoolean(TAG_JUST_ATE, justAte);

        @NotNull final ListTag chatTagList = new ListTag();
        for (@NotNull final IInteractionResponseHandler entry : citizenChatOptions.values())
        {
            @NotNull final CompoundTag chatOptionCompound = new CompoundTag();
            chatOptionCompound.put(TAG_CHAT_OPTION, entry.serializeNBT());
            chatTagList.add(chatOptionCompound);
        }

        nbtTagCompound.put(TAG_CHAT_OPTIONS, chatTagList);
        nbtTagCompound.putBoolean(TAG_IDLE, idle);

        nbtTagCompound.putString(TAG_PARENT_A, parents.getA());
        nbtTagCompound.putString(TAG_PARENT_B, parents.getB());

        @NotNull final ListTag siblingsNBT = new ListTag();
        for (final int sibling : siblings)
        {
            siblingsNBT.add(IntTag.valueOf(sibling));
        }
        nbtTagCompound.put(TAG_SIBLINGS, siblingsNBT);

        @NotNull final ListTag childrenNBT = new ListTag();
        for (final int child : children)
        {
            childrenNBT.add(IntTag.valueOf(child));
        }
        nbtTagCompound.put(TAG_CHILDREN, childrenNBT);
        nbtTagCompound.putInt(TAG_PARTNER, partner);
        nbtTagCompound.putBoolean(TAG_ACTIVE, this.isWorking);


        @NotNull final ListTag avQuestNBT = new ListTag();
        for (final ResourceLocation quest : availableQuests)
        {
            avQuestNBT.add(StringTag.valueOf(quest.toString()));
        }
        nbtTagCompound.put(TAG_AV_QUESTS, avQuestNBT);

        @NotNull final ListTag partQuestNBT = new ListTag();
        for (final ResourceLocation quest : participatingQuests)
        {
            partQuestNBT.add(StringTag.valueOf(quest.toString()));
        }
        nbtTagCompound.put(TAG_PART_QUESTS, partQuestNBT);

        @NotNull final ListTag finishedQuestNBT = new ListTag();
        for (final ResourceLocation quest : finishedQuests)
        {
            finishedQuestNBT.add(StringTag.valueOf(quest.toString()));
        }
        nbtTagCompound.put(TAG_FINISHED_AV_QUESTS, finishedQuestNBT);

        @NotNull final ListTag finishedPartQuestNBT = new ListTag();
        for (final ResourceLocation quest : finishedQuestParticipation)
        {
            finishedPartQuestNBT.add(StringTag.valueOf(quest.toString()));
        }
        nbtTagCompound.put(TAG_FINISHED_PART_QUESTS, finishedPartQuestNBT);


        return nbtTagCompound;
    }

    @Override
    public void deserializeNBT(final CompoundTag nbtTagCompound)
    {
        name = nbtTagCompound.getString(TAG_NAME);
        familyId = nbtTagCompound.hasUUID(FAMILY_ID) ? nbtTagCompound.getUUID(FAMILY_ID) : null;
        residentEntity = nbtTagCompound.hasUUID(ENTITY_UUID) ? nbtTagCompound.getUUID(ENTITY_UUID) : null;
        female = nbtTagCompound.getBoolean(TAG_FEMALE);
        paused = nbtTagCompound.getBoolean(TAG_PAUSED);
        isChild = nbtTagCompound.getBoolean(TAG_CHILD);
        childGrowthTicks = isChild ? Math.max(0, nbtTagCompound.getInt("childGrowthTicks")) : 0;
        textureId = nbtTagCompound.getInt(TAG_TEXTURE);

        if (nbtTagCompound.contains(TAG_SUFFIX))
        {
            textureSuffix = nbtTagCompound.getString(TAG_SUFFIX);
        }
        else
        {
            textureSuffix = SUFFIXES.get(random.nextInt(SUFFIXES.size()));
        }

        if (nbtTagCompound.contains(TAG_SOUND_PROFILE))
        {
            soundProfile = nbtTagCompound.getInt(TAG_SOUND_PROFILE);
        }
        else
        {
            soundProfile = random.nextInt(NUM_SOUND_PROFILES);
        }

        lastPosition = BlockPosUtil.read(nbtTagCompound, TAG_POS);

        nextRespawnPos = null;
        if (nbtTagCompound.contains(TAG_RESPAWN_POS))
        {
            nextRespawnPos = BlockPosUtil.read(nbtTagCompound, TAG_RESPAWN_POS);
        }

        citizenSkillHandler.read(nbtTagCompound.getCompound(TAG_NEW_SKILLS));

        saturation = nbtTagCompound.getDouble(TAG_SATURATION);

        if (nbtTagCompound.contains("job"))
        {
            setJob(IJobDataManager.getInstance().createFrom(this, nbtTagCompound.getCompound("job")));
        }

        if (nbtTagCompound.contains(TAG_INVENTORY))
        {
            this.inventory.read(nbtTagCompound);
        }

        if (name.isEmpty())
        {
            name = generateName(random, isFemale(), getColony(), getColony().getCitizenNameFile());
        }

        if (nbtTagCompound.contains(TAG_ASLEEP))
        {
            bedPos = BlockPosUtil.read(nbtTagCompound, TAG_BEDS);
            isAsleep = nbtTagCompound.getBoolean(TAG_ASLEEP);
        }

        if (nbtTagCompound.contains(TAG_JUST_ATE))
        {
            justAte = nbtTagCompound.getBoolean(TAG_JUST_ATE);
        }

        // A reload replaces the snapshot, including closed interactions and completed quests.
        citizenChatOptions.clear();
        if (nbtTagCompound.contains(TAG_CHAT_OPTIONS))
        {
            final ListTag handlerTagList = nbtTagCompound.getList(TAG_CHAT_OPTIONS, Tag.TAG_COMPOUND);
            for (int i = 0; i < handlerTagList.size(); ++i)
            {
                try
                {
                    final ServerCitizenInteraction handler =
                      (ServerCitizenInteraction) MinecoloniesAPIProxy.getInstance()
                        .getInteractionResponseHandlerDataManager()
                        .createFrom(this, handlerTagList.getCompound(i).getCompound(TAG_CHAT_OPTION));
                    if (handler != null) citizenChatOptions.put(handler.getId(), handler);
                }
                catch (final Exception ex)
                {
                    Log.getLogger().warn("Failed to load Interaction for a quest. Did the quest vanish?", ex);
                }
            }
        }

        this.citizenHappinessHandler.read(nbtTagCompound);
        this.citizenMournHandler.read(nbtTagCompound);

        if (nbtTagCompound.contains(TAG_LEVEL_MAP) && !nbtTagCompound.contains(TAG_NEW_SKILLS))
        {
            citizenSkillHandler.init((int) citizenHappinessHandler.getHappiness(getColony(), this));
            final Map<String, Integer> levels = new HashMap<>();
            final ListTag levelTagList = nbtTagCompound.getList(TAG_LEVEL_MAP, Tag.TAG_COMPOUND);
            for (int i = 0; i < levelTagList.size(); ++i)
            {
                final CompoundTag levelExperienceAtJob = levelTagList.getCompound(i);
                final String jobName = levelExperienceAtJob.getString(TAG_NAME);
                final int level = Math.min(levelExperienceAtJob.getInt(TAG_LEVEL), MAX_CITIZEN_LEVEL);
                levels.put(jobName, level);
            }

            for (final Map.Entry<String, Integer> entry : levels.entrySet())
            {
                final Skill primary = Skill.values()[random.nextInt(Skill.values().length)];
                final Skill secondary = Skill.values()[random.nextInt(Skill.values().length)];

                citizenSkillHandler.incrementLevel(primary, entry.getValue() / 2);
                citizenSkillHandler.incrementLevel(secondary, entry.getValue() / 4);
            }
        }

        this.idle = nbtTagCompound.getBoolean(TAG_IDLE);

        final String parentA = nbtTagCompound.getString(TAG_PARENT_A);
        final String parentB = nbtTagCompound.getString(TAG_PARENT_B);

        this.parents = new Tuple<>(parentA, parentB);
        siblings.clear();
        children.clear();
        @NotNull final ListTag siblingsNBT = nbtTagCompound.getList(TAG_SIBLINGS, Tag.TAG_INT);
        for (int i = 0; i < siblingsNBT.size(); i++)
        {
            siblings.add(siblingsNBT.getInt(i));
        }

        @NotNull final ListTag childrenNBT = nbtTagCompound.getList(TAG_CHILDREN, Tag.TAG_INT);
        for (int i = 0; i < childrenNBT.size(); i++)
        {
            children.add(childrenNBT.getInt(i));
        }

        partner = nbtTagCompound.getInt(TAG_PARTNER);
        this.isWorking = nbtTagCompound.getBoolean(TAG_ACTIVE);

        availableQuests.clear();
        participatingQuests.clear();
        finishedQuests.clear();
        finishedQuestParticipation.clear();
        @NotNull final ListTag availQuestNbt = nbtTagCompound.getList(TAG_AV_QUESTS, TAG_STRING);
        for (int i = 0; i < availQuestNbt.size(); i++)
        {
            final ResourceLocation questId = new ResourceLocation(availQuestNbt.getString(i));
            if (!availableQuests.contains(questId)) availableQuests.add(questId);
        }

        @NotNull final ListTag partQuestsNbt = nbtTagCompound.getList(TAG_PART_QUESTS, TAG_STRING);
        for (int i = 0; i < partQuestsNbt.size(); i++)
        {
            final ResourceLocation questId = new ResourceLocation(partQuestsNbt.getString(i));
            if (!participatingQuests.contains(questId)) participatingQuests.add(questId);
        }

        @NotNull final ListTag finQuestNbt = nbtTagCompound.getList(TAG_FINISHED_AV_QUESTS, TAG_STRING);
        for (int i = 0; i < finQuestNbt.size(); i++)
        {
            finishedQuests.add(new ResourceLocation(finQuestNbt.getString(i)));
        }

        @NotNull final ListTag finPartQuestsNbt = nbtTagCompound.getList(TAG_FINISHED_PART_QUESTS, TAG_STRING);
        for (int i = 0; i < finPartQuestsNbt.size(); i++)
        {
            finishedQuestParticipation.add(new ResourceLocation(finPartQuestsNbt.getString(i)));
        }
    }

    @Override
    public void onBuildingLoad()
    {
        if (job == null)
        {
            return;
        }

        if (job.getBuildingPos() == null)
        {
            setJob(null);
            return;
        }

        if (job.getBuildingPos() != null && job.getWorkBuilding() == null)
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(job.getBuildingPos());

            if (building != null)
            {
                for (final IAssignsJob module : building.getModuleSnapshot(IAssignsJob.class))
                {
                    if (module.getJobEntry().equals(job.getJobRegistryEntry()) && module.assignCitizen(this))
                    {
                        break;
                    }
                }
            }

            if (building == null || job.getWorkBuilding() == null)
            {
                setJob(null);
            }
        }
    }

    @Override
    public void update()
    {
        final AbstractEntityCitizen resident = entity.get();
        if (resident == null || !resident.isAlive())
        {
            return;
        }

        if (!isWorking && job != null && inactivityTimer != DISABLED && ++inactivityTimer >= job.getInactivityLimit())
        {
            job.triggerActivityChangeAction(this.isWorking);
            inactivityTimer = DISABLED;
        }

        if (citizenChatOptions.isEmpty()) return;

        List<IInteractionResponseHandler> toRemove = null;
        for (final IInteractionResponseHandler handler : citizenChatOptions.values())
        {
            try
            {
                if (handler.isValid(this)) continue;
            }
            catch (final Exception e)
            {
                Log.getLogger().warn("Error during validation of handler: " + handler.getInquiry(), e);
            }
            if (toRemove == null) toRemove = new ArrayList<>();
            toRemove.add(handler);
        }

        if (toRemove == null) return;
        markDirty(20 * 10);
        for (final IInteractionResponseHandler handler : toRemove)
        {
            citizenChatOptions.remove(handler.getId());
            for (final Component comp : handler.getPossibleResponses())
            {
                final IInteractionResponseHandler child = citizenChatOptions.get(handler.getResponseResult(comp));
                if (child != null) child.removeParent(handler.getId());
            }
        }
    }

    @Override
    public boolean hasInteraction(@NotNull final Component key)
    {
        return citizenChatOptions.containsKey(key);
    }

    @Override
    public void triggerInteraction(@NotNull final IInteractionResponseHandler handler)
    {
        if (!this.citizenChatOptions.containsKey(handler.getId()))
        {
            this.citizenChatOptions.put(handler.getId(), handler);
            for (final IInteractionResponseHandler childHandler : handler.genChildInteractions())
            {
                this.citizenChatOptions.put(childHandler.getId(), (ServerCitizenInteraction) childHandler);
            }
            markDirty(20 * 5);
        }
    }

    @Override
    public boolean isIdleAtJob()
    {
        return this.idle;
    }

    @Override
    public void setIdleAtJob(final boolean idle)
    {
        this.idle = idle;
    }

    @Override
    public String getTextureSuffix()
    {
        return this.textureSuffix;
    }

    @Override
    public void setSuffix(final String suffix)
    {
        this.textureSuffix = suffix;
    }

    // --------------------------- Request Handling --------------------------- //

    @Override
    public <R extends IRequestable> IToken<?> createRequest(@NotNull final R requested)
    {
        return getWorkBuilding().createRequest(this, requested, false);
    }

    @Override
    public <R extends IRequestable> IToken<?> createRequestAsync(@NotNull final R requested)
    {
        return getWorkBuilding().createRequest(this, requested, true);
    }

    @Override
    public void onRequestCancelled(@NotNull final IToken<?> token)
    {
        if (isRequestAsync(token))
        {
            job.getAsyncRequests().remove(token);
        }
    }

    @Override
    public boolean isRequestAsync(@NotNull final IToken<?> token)
    {
        if (job != null)
        {
            return job.getAsyncRequests().contains(token);
        }
        return false;
    }

    @Override
    public VisibleCitizenStatus getStatus()
    {
        return status;
    }

    @Override
    public void setVisibleStatus(final VisibleCitizenStatus status)
    {
        if (this.status != status)
        {
            markDirty(20);
        }
        this.status = status;
    }

    /**
     * Loads this citizen data from nbt
     *
     * @param colony colony to load for
     * @param nbt    nbt compound to read from
     * @return new CitizenData
     */
    public static CitizenData loadFromNBT(final IColony colony, final CompoundTag nbt)
    {
        final CitizenData data = new CitizenData(nbt.getInt(TAG_ID), colony);
        data.deserializeNBT(nbt);
        return data;
    }

    @Override
    public Random getRandom()
    {
        return random;
    }

    @Override
    public void applyResearchEffects()
    {
        if (getEntity().isPresent())
        {
            final AbstractEntityCitizen citizen = getEntity().get();

            // Applies entity related research effects.
            citizen.getNavigation().getPathingOptions().setCanUseRails(((EntityCitizen) citizen).canPathOnRails());
            citizen.getNavigation().getPathingOptions().setCanClimbVines(((EntityCitizen) citizen).canClimbVines());

            final AttributeModifier speedModifier = new AttributeModifier(RESEARCH_BONUS_MULTIPLIER,
              colony.getResearchManager().getResearchEffects().getEffectStrength(WALKING),
              AttributeModifier.Operation.MULTIPLY_TOTAL);
            AttributeModifierUtils.addModifier(citizen, speedModifier, Attributes.MOVEMENT_SPEED);

            final AttributeModifier healthModLevel =
              new AttributeModifier(HEALTH_BOOST.toString(),
                colony.getResearchManager().getResearchEffects().getEffectStrength(HEALTH_BOOST),
                AttributeModifier.Operation.ADDITION);
            AttributeModifierUtils.addHealthModifier(citizen, healthModLevel);
        }
    }

    @Override
    public void onGoSleep()
    {
        if (random.nextInt(NO_GUARD_COMPLAIN_CHANCE) != 0)
        {
            return;
        }

        // A worker may fall asleep after its hut was removed but before job reconciliation.
        final IBuilding workplace = getWorkBuilding();
        if (workplace != null && !workplace.isGuardBuildingNear() && !WorldUtil.isPeaceful(colony.getWorld()))
        {
            triggerInteraction(new StandardInteraction(Component.translatable(CITIZEN_NOT_GUARD_NEAR_WORK),
              Component.translatable(CITIZEN_NOT_GUARD_NEAR_WORK),
              ChatPriority.CHITCHAT));
        }

        if (homeBuilding != null && !homeBuilding.isGuardBuildingNear() && !WorldUtil.isPeaceful(colony.getWorld()))
        {
            triggerInteraction(new StandardInteraction(Component.translatable(CITIZEN_NOT_GUARD_NEAR_HOME),
              Component.translatable(CITIZEN_NOT_GUARD_NEAR_HOME),
              ChatPriority.CHITCHAT));
        }

        final int level = workplace == null ? 0 : workplace.getBuildingLevel();
        decreaseSaturation(level == 0 ? 1 : Math.scalb(SATURATION_DECREASE_FACTOR, level + 1));
    }

    @Override
    public void setNextRespawnPosition(final BlockPos pos)
    {
        nextRespawnPos = pos;
    }

    @Override
    public boolean needsBetterFood()
    {
        if (this.getWorkBuilding() == null)
        {
            return false;
        }
        else
        {
            int slotBadFood = InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(inventory,
              stack -> CAN_EAT.test(stack) && !this.getWorkBuilding().canEat(stack));
            int slotGoodFood = InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(inventory,
              stack -> CAN_EAT.test(stack) && this.getWorkBuilding().canEat(stack));
            return slotBadFood != -1 && slotGoodFood == -1;
        }
    }

    @Override
    public boolean isWorking()
    {
        return isWorking;
    }

    /** Called once, after the full roster was read and before unused IDs can be reassigned. */
    public void validateFamily()
    {
        final var manager = colony.getCitizenManager();
        if (partner != 0 && (partner == id || manager.getCivilian(partner) == null)) partner = 0;
        if (!children.isEmpty()) children.removeIf(child -> child == id || manager.getCivilian(child) == null);
        if (!siblings.isEmpty()) siblings.removeIf(sibling -> sibling == id || manager.getCivilian(sibling) == null);
    }

    /** Record family links before the old roster slot is released, independently of chunk loading. */
    public CompoundTag serializeForGrave()
    {
        final CompoundTag relatives = new CompoundTag();
        for (final ICitizenData member : colony.getCitizenManager().getCitizenSnapshot())
        {
            if (member == this || !(member instanceof CitizenData relative)) continue;
            if (!isRelatedTo(relative) && !relative.children.contains(id)) continue;
            if (relative.familyId == null) relative.familyId = UUID.randomUUID();
            relatives.putUUID(Integer.toString(relative.id), relative.familyId);
            if (relative.children.contains(id))
            {
                relatives.putUUID(relative.name.equals(parents.getA()) ? TAG_PARENT_A : TAG_PARENT_B, relative.familyId);
            }
        }
        final CompoundTag saved = serializeNBT();
        saved.put(GRAVE_RELATIVES, relatives);
        return saved;
    }

    /** Restore reciprocal links only with the same person, even if either slot has changed. */
    public void restoreFamily(final CompoundTag grave)
    {
        if (!grave.contains(GRAVE_RELATIVES, Tag.TAG_COMPOUND))
        {
            // Old graves have names for parents but only a recyclable slot number for a spouse.
            // Reconnect children and siblings only where surviving family records corroborate it.
            restoreLegacyFamily();
            return;
        }
        final CompoundTag relatives = grave.getCompound(GRAVE_RELATIVES);
        final Map<UUID, CitizenData> alive = new HashMap<>();
        for (final ICitizenData member : colony.getCitizenManager().getCitizenSnapshot())
        {
            if (member instanceof CitizenData relative && relative != this && relative.familyId != null)
            {
                alive.put(relative.familyId, relative);
            }
        }

        final CitizenData spouse = findRelative(relatives, Integer.toString(partner), alive);
        partner = 0;
        if (spouse != null && spouse.getPartner() == null)
        {
            spouse.setPartner(id);
            partner = spouse.id;
        }
        children = restoreMembers(children, relatives, alive, false);
        siblings = restoreMembers(siblings, relatives, alive, true);
        final CitizenData first = findRelative(relatives, TAG_PARENT_A, alive);
        final CitizenData second = findRelative(relatives, TAG_PARENT_B, alive);
        if (first != null) first.addChildren(id);
        if (second != null) second.addChildren(id);
        parents = new Tuple<>(first == null ? parents.getA() : first.name, second == null ? parents.getB() : second.name);
    }

    private boolean namesParent(final String candidate)
    {
        return !candidate.isEmpty() && (candidate.equals(parents.getA()) || candidate.equals(parents.getB()));
    }

    private void restoreLegacyFamily()
    {
        final var roster = colony.getCitizenManager();
        partner = 0;
        children.removeIf(child -> !(roster.getCivilian(child) instanceof CitizenData relative) || !relative.namesParent(name));
        siblings.removeIf(sibling -> !(roster.getCivilian(sibling) instanceof CitizenData relative)
          || (!relative.namesParent(parents.getA()) && !relative.namesParent(parents.getB())));
        for (final int sibling : siblings) roster.getCivilian(sibling).addSiblings(id);
        for (final ICitizenData member : roster.getCitizenSnapshot())
        {
            if (namesParent(member.getName())) member.addChildren(id);
        }
    }

    private Set<Integer> restoreMembers(final Set<Integer> saved, final CompoundTag relatives,
      final Map<UUID, CitizenData> alive, final boolean sibling)
    {
        final Set<Integer> result = new HashSet<>();
        for (final int old : saved)
        {
            final CitizenData relative = findRelative(relatives, Integer.toString(old), alive);
            if (relative != null)
            {
                result.add(relative.id);
                if (sibling) relative.addSiblings(id);
            }
        }
        return result;
    }

    @Nullable
    private static CitizenData findRelative(final CompoundTag references, final String key, final Map<UUID, CitizenData> alive)
    {
        return references.hasUUID(key) ? alive.get(references.getUUID(key)) : null;
    }

    @Override
    public void onResurrect()
    {
        residentEntity = null;
        isAsleep = false;
        bedPos = BlockPos.ZERO;
        this.homeBuilding = null;
        setJob(null);
    }

    @Override
    public void setWorking(final boolean isWorking)
    {
        if (isWorking && !this.isWorking)
        {
            if (job != null)
            {
                this.isWorking = isWorking;
                job.triggerActivityChangeAction(isWorking);
            }
            inactivityTimer = DISABLED;
        }
        else if (!isWorking && this.isWorking)
        {
            inactivityTimer = 0;
            this.isWorking = isWorking;
        }
    }

    @Nullable
    @Override
    public ICitizenData getPartner()
    {
        return colony.getCitizenManager().getCivilian(partner);
    }

    @Override
    public List<Integer> getChildren()
    {
        return new ArrayList<>(children);
    }

    @Override
    public List<Integer> getSiblings()
    {
        return new ArrayList<>(siblings);
    }

    @Override
    public Tuple<String, String> getParents()
    {
        return parents;
    }

    @Override
    public void addSiblings(final Integer... siblings)
    {
        if (Collections.addAll(this.siblings, siblings)) markDirty(0);
    }

    @Override
    public void addChildren(final Integer... children)
    {
        if (Collections.addAll(this.children, children)) markDirty(0);
    }

    @Override
    public void setPartner(final int id)
    {
        if (id != this.id && partner != id)
        {
            this.partner = id;
            markDirty(0);
        }
    }

    @Override
    public void onDeath(final Integer id)
    {
        final boolean child = children.remove(id);
        final boolean sibling = siblings.remove(id);
        if (partner.equals(id)) setPartner(0);
        else if (child || sibling) markDirty(0);
    }

    @Override
    public void setParents(final String firstParent, final String secondParent)
    {
        this.parents = new Tuple<>(firstParent, secondParent);
    }

    @Override
    public void setIdleDays(final int days)
    {

    }

    @Override
    public void assignQuest(final IQuestInstance quest)
    {
        if (!availableQuests.contains(quest.getId())) availableQuests.add(quest.getId());
    }

    @Override
    public void openDialogue(final IQuestInstance quest, final int index)
    {
        final Component comp = Component.literal(quest.getId().toString());
        if (IQuestManager.getObjective(quest.getId(), index) instanceof IQuestDeliveryObjective)
        {
            citizenChatOptions.put(comp, new QuestDeliveryInteraction(comp, ChatPriority.CHITCHAT, quest.getId(), index, this));
        }
        else
        {
            citizenChatOptions.put(comp, new QuestDialogueInteraction(comp, ChatPriority.CHITCHAT, quest.getId(), index, this));
        }
        this.markDirty(0);
    }

    @Override
    public void addQuestParticipation(final IQuestInstance quest)
    {
        if (!participatingQuests.contains(quest.getId())) participatingQuests.add(quest.getId());
    }

    @Override
    public void onQuestDeletion(final ResourceLocation questId)
    {
        citizenChatOptions.remove(Component.literal(questId.toString()));
        markDirty(0);
        this.availableQuests.remove(questId);
        this.participatingQuests.remove(questId);
    }

    @Override
    public boolean isParticipantOfQuest(final ResourceLocation questId)
    {
        return this.availableQuests.contains(questId) || this.participatingQuests.contains(questId);
    }

    @Override
    public void onQuestCompletion(final ResourceLocation questId)
    {
        citizenChatOptions.remove(Component.literal(questId.toString()));
        markDirty(0);
        if (this.availableQuests.contains(questId))
        {
            this.availableQuests.remove(questId);
            this.finishedQuests.add(questId);
        }
        else if (this.participatingQuests.contains(questId))
        {
            this.participatingQuests.remove(questId);
            this.finishedQuestParticipation.add(questId);
        }
    }

    @Override
    public void onInteractionClosed(final Component key, final ServerPlayer sender)
    {
        final IInteractionResponseHandler chatOption = citizenChatOptions.get(key);
        if (chatOption != null)
        {
            chatOption.onClosed(sender);
        }
    }
}
