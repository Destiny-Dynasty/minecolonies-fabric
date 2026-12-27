package com.minecolonies.fabric.gametest;

import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.entity.ai.citizen.guard.EntityAIRanger;
import com.minecolonies.coremod.entity.ai.citizen.guard.RangerCombatAI;
import com.minecolonies.coremod.entity.ai.citizen.guard.EntityAIKnight;
import com.minecolonies.coremod.entity.ai.citizen.guard.KnightCombatAI;
import net.minecraft.world.item.enchantment.Enchantments;
import com.minecolonies.api.research.util.ResearchConstants;
import com.minecolonies.api.util.constant.NbtTagConstants;
import net.minecraft.world.InteractionHand;
import com.minecolonies.coremod.research.GlobalResearchEffect;
import com.minecolonies.api.inventory.InventoryCitizen;
import net.minecraft.nbt.CompoundTag;
import com.minecolonies.coremod.colony.managers.ReproductionManager;
import com.minecolonies.coremod.colony.buildings.modules.WorkAtHomeBuildingModule;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardTaskSetting;
import net.minecraft.server.level.ServerPlayer;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.ShipBasedRaiderUtils;
import java.util.Set;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateStateMachine;
import com.minecolonies.api.entity.combat.CombatAIStates;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.modules.GuardBuildingModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingGuardTower;
import com.minecolonies.coremod.colony.jobs.JobDruid;
import com.minecolonies.coremod.entity.DruidPotionEntity;
import com.minecolonies.coremod.entity.ai.citizen.guard.DruidCombatAI;
import com.minecolonies.coremod.entity.ai.citizen.guard.EntityAIDruid;
import com.minecolonies.coremod.entity.ai.combat.AttackMoveAI;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenHappinessHandler;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;

import java.util.List;

public final class MineColoniesCombatGameTests implements FabricGameTest
{
    private static final class ContactCitizen extends EntityCitizen
    {
        int pushes;

        ContactCitizen(final ServerLevel level)
        {
            super(ModEntities.CITIZEN, level);
        }

        @Override
        protected void doPush(final Entity other)
        {
            ++pushes;
        }

        Vec3 clip(final Vec3 delta)
        {
            return collide(delta);
        }

        boolean inFluid()
        {
            return updateInWaterStateAndDoFluidPushing();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void colonyEntitiesStayInTheirDimension(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null && nether != level, "Missing destination level");
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (final Entity mob : new Entity[] {new ContactCitizen(level), ModEntities.BARBARIAN.create(level)})
        {
            helper.assertTrue(mob != null && !mob.canChangeDimensions(), "Colony entity can use portals");
            helper.assertTrue(mob.changeDimension(nether) == null && !mob.isRemoved(), "Portal detached a colony entity");
            helper.assertTrue(!mob.teleportTo(nether, 0.5, 80, 0.5, Set.of(), 0, 0) && !mob.isRemoved(), "Cross-level teleport duplicated an entity");
            helper.assertTrue(mob.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0, 0)
                  && mob.blockPosition().equals(pos), "Same-level recovery teleport was blocked");
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void floorChangesInvalidateRestingSupport(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ContactCitizen mob = new ContactCitizen(level);
        final BlockPos floor = helper.absolutePos(new BlockPos(2, 2, 2));
        final Vec3 at = Vec3.atBottomCenterOf(floor.above());
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        mob.setPos(at);
        mob.setOnGround(true);
        final Vec3 gravity = new Vec3(0, -0.0784, 0);
        for (int i = 0; i < 4; ++i) mob.move(MoverType.SELF, gravity);
        helper.assertTrue(mob.isSupportedBy(floor) && mob.onGround() && mob.getY() == at.y, "Lost stationary support");
        level.setBlockAndUpdate(floor, Blocks.STONE_SLAB.defaultBlockState());
        mob.move(MoverType.SELF, new Vec3(0, -0.8, 0));
        helper.assertTrue(mob.isSupportedBy(floor) && mob.getY() == at.y - 0.5, "Ignored a replacement slab");
        level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
        mob.move(MoverType.SELF, gravity);
        helper.assertTrue(!mob.onGround() && mob.getY() < at.y - 0.5 && !mob.isSupportedBy(floor), "Floated over a removed floor");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void walkingAgreesWithVanillaCollisionShapes(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ContactCitizen mob = new ContactCitizen(level);
        mob.setMaxUpStep(0);
        final BlockPos floor = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos ahead = floor.east();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        final Vec3 origin = Vec3.atBottomCenterOf(floor.above());
        for (final var ground : List.of(Blocks.STONE, Blocks.STONE_SLAB, Blocks.AIR, Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL))
        {
            level.setBlockAndUpdate(ahead, ground.defaultBlockState());
            for (final var obstacle : List.of(Blocks.AIR, Blocks.STONE, Blocks.STONE_SLAB, Blocks.OAK_FENCE_GATE, Blocks.SNOW))
            {
                level.setBlockAndUpdate(ahead.above(), obstacle.defaultBlockState());
                for (final double start : new double[] {0.0, 0.16, 0.19})
                {
                    mob.setPos(origin.add(start, 0, 0));
                    mob.setOnGround(true);
                    for (final double dx : new double[] {0.01, 0.18, 0.35, 0.5})
                    {
                        final Vec3 delta = new Vec3(dx, -0.0784, -0.04);
                        final var box = mob.getBoundingBox();
                        final Vec3 expected = Entity.collideBoundingBox(mob, delta, box, level, level.getEntityCollisions(mob, box.expandTowards(delta)));
                        final Vec3 actual = mob.clip(delta);
                        helper.assertTrue(actual.distanceToSqr(expected) < 1.0E-16,
                          "Walk through " + ground + "/" + obstacle + " moved " + actual + ", expected " + expected);
                    }
                }
            }
        }
        level.setBlockAndUpdate(ahead.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(ahead, Blocks.STONE.defaultBlockState());
        mob.setPos(origin);
        mob.setOnGround(true);
        for (int i = 0; i < 4; ++i) mob.move(MoverType.SELF, new Vec3(0.24, -0.0784, 0));
        helper.assertTrue(mob.onGround() && mob.isSupportedBy(ahead) && mob.getY() == origin.y, "Did not switch supporting block");
        level.setBlockAndUpdate(ahead, Blocks.AIR.defaultBlockState());
        mob.move(MoverType.SELF, new Vec3(0.1, -0.0784, 0));
        helper.assertTrue(!mob.onGround() && mob.getY() < origin.y, "Missed the gap after switching supporting block");

        // Each corner of a chunk can require four distinct sections, including at negative coordinates.
        for (final int dx : new int[] {-1, 1})
        {
            for (final int dz : new int[] {-1, 1})
            {
                final BlockPos edge = new BlockPos(-32 - (dx > 0 ? 1 : 0), floor.getY() + 16, -32 - (dz > 0 ? 1 : 0));
                final BlockPos across = edge.offset(dx, 0, dz);
                level.setBlockAndUpdate(edge, Blocks.STONE.defaultBlockState());
                for (final var obstacle : List.of(Blocks.AIR, Blocks.STONE, Blocks.OAK_FENCE, Blocks.SNOW))
                {
                    level.setBlockAndUpdate(across.above(), obstacle.defaultBlockState());
                    mob.setPos(Vec3.atBottomCenterOf(edge.above()));
                    mob.setOnGround(true);
                    final Vec3 delta = new Vec3(dx * 0.46, -0.0784, dz * 0.46);
                    final var box = mob.getBoundingBox();
                    final Vec3 expected = Entity.collideBoundingBox(mob, delta, box, level, level.getEntityCollisions(mob, box.expandTowards(delta)));
                    helper.assertTrue(mob.clip(delta).distanceToSqr(expected) < 1.0E-16, "Missed chunk edge obstacle " + obstacle);
                }
                level.removeBlock(across.above(), false);
                level.removeBlock(edge, false);
            }
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void waterAtRestIsDetectedAndClearedImmediately(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ContactCitizen mob = new ContactCitizen(level);
        final BlockPos feet = helper.absolutePos(new BlockPos(2, 2, 2));
        mob.setPos(Vec3.atBottomCenterOf(feet));
        mob.tickCount = mob.randomVariance + 1;
        helper.assertTrue(!mob.inFluid(), "Started in water");
        level.setBlockAndUpdate(feet, Blocks.WATER.defaultBlockState());
        helper.assertTrue(mob.inFluid() && mob.isInWater() && mob.isInWaterRainOrBubble(), "Missed water between periodic updates");
        level.setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
        helper.assertTrue(!mob.inFluid() && !mob.isInWater(), "Water flag persisted on dry ground");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void staleCollisionCandidatesCannotPushAtADistance(final GameTestHelper helper)
    {
        final ContactCitizen mob = new ContactCitizen(helper.getLevel());
        final Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        mob.setPos(target.position());
        mob.tickCount = mob.randomVariance;
        mob.pushEntities();
        helper.assertTrue(mob.pushes == 1, "Missing initial collision or included self");
        ++mob.tickCount;
        target.setPos(mob.position().add(2.0, 0, 0));
        mob.pushEntities();
        target.setPos(mob.position());
        target.discard();
        mob.pushEntities();
        helper.assertTrue(mob.pushes == 1, "Pushed a distant or removed entity");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_team")
    public void teamMembershipSurvivesNamesAndScoreboardReload(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        final var board = level.getScoreboard();
        final IColony[] colonies = new IColony[2];
        final EntityCitizen[] citizens = new EntityCitizen[2];
        for (int i = 0; i < colonies.length; ++i)
        {
            final BlockPos position = at.east(i * 3);
            level.setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
            final IColony colony = IColonyManager.getInstance().createColony(level, position, helper.makeMockServerPlayerInLevel(),
              "Team " + i, Constants.DEFAULT_STYLE);
            colonies[i] = colony;
            final var roster = colony.getCitizenManager();
            final var data = roster.createAndRegisterCivilianData();
            data.setName("Test Citizen");
            final String oldKey = data.getName() + " (" + data.getId() + ")";
            board.addPlayerToTeam(oldKey, colony.getTeam());
            final EntityCitizen citizen = (EntityCitizen) ModEntities.CITIZEN.create(level);
            citizen.setPos(Vec3.atBottomCenterOf(position));
            helper.assertTrue(level.addFreshEntity(citizen), "Cannot add team test citizen");
            citizen.getCitizenColonyHandler().registerWithColony(colony.getID(), data.getId());
            helper.assertTrue(data.getEntity().orElse(null) == citizen, "Citizen did not register with the colony");
            citizens[i] = citizen;
            helper.assertTrue(citizen.getTeam() == colony.getTeam() && board.getPlayersTeam(oldKey) == null
              && !colony.getTeam().isAllowFriendlyFire(), "Missing team or retained old membership");
            roster.registerCivilian(citizen);
        }

        final EntityCitizen a = citizens[0];
        final EntityCitizen b = citizens[1];
        helper.assertTrue(!a.isAlliedTo(b) && a.getTeam() == colonies[0].getTeam() && b.getTeam() == colonies[1].getTeam(),
          "Equal names or local IDs merged different colonies");
        final String stable = a.getScoreboardName();
        a.getCitizenData().setName("Renamed");
        a.setCustomName(Component.literal("Renamed"));
        helper.assertTrue(stable.equals(a.getScoreboardName()) && a.getTeam() == colonies[0].getTeam(), "Rename orphaned scoreboard membership");

        colonies[0].setColonyColor(ChatFormatting.DARK_GREEN);
        final var saved = colonies[0].getColonyTag().copy();
        board.removePlayerTeam(colonies[0].getTeam());
        helper.assertTrue(a.getTeam() == null, "Citizen cached a deleted team");
        final Colony restored = Colony.loadColony(saved, level);
        helper.assertTrue(restored != null && restored.getTeam().getColor() == ChatFormatting.DARK_GREEN, "Reload lost the team color");
        colonies[0].getCitizenManager().registerCivilian(a);
        helper.assertTrue(a.getTeam() == restored.getTeam(), "Re-registration missed the new team");

        saved.putInt(NbtTagConstants.TAG_TEAM_COLOR, Integer.MAX_VALUE);
        final Colony recovered = Colony.loadColony(saved, level);
        helper.assertTrue(recovered != null && recovered.getTeamColonyColor() == ChatFormatting.WHITE, "Bad team color prevented colony load");
        a.discard();
        helper.assertTrue(board.getPlayersTeam(stable) == null && b.getTeam() == colonies[1].getTeam(), "Removal changed another colony");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_roster")
    public void rosterSnapshotsFollowAdmissionsAndReusedIds(final GameTestHelper helper)
    {
        final IColony colony = IColonyManager.getInstance().createColony(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 2)),
          helper.makeMockServerPlayerInLevel(), "Roster test", Constants.DEFAULT_STYLE);
        final var roster = colony.getCitizenManager();
        helper.assertTrue(roster.getRandomCitizen() == null && colony.getOverallHappiness() == 5.5
          && Double.isFinite(CitizenHappinessHandler.getSocialModifier(colony)), "Empty colony had invalid statistics");
        final ICitizenData first = roster.createAndRegisterCivilianData();
        final List<ICitizenData> original = roster.getCitizenSnapshot();
        helper.assertTrue(original == roster.getCitizenSnapshot(), "Unchanged roster copied on read");
        roster.getCitizens().clear();
        helper.assertTrue(original.size() == 1 && roster.getCitizenSnapshot().size() == 1, "Public copy mutated membership");
        final ICitizenData second = roster.createAndRegisterCivilianData();
        helper.assertTrue(original.size() == 1 && roster.getCitizenSnapshot().size() == 2, "Admission changed an existing snapshot");
        roster.removeCivilian(first);
        final ICitizenData replacement = roster.createAndRegisterCivilianData();
        helper.assertTrue(replacement.getId() == first.getId() && second.getId() != first.getId(), "Vacant ID was skipped");
        roster.removeCivilian(first);
        helper.assertTrue(roster.getCivilian(replacement.getId()) == replacement && roster.getCitizenSnapshot().size() == 2,
          "A stale removal evicted the new holder of an ID");
        helper.assertTrue(Double.isFinite(colony.getOverallHappiness())
          && Double.isFinite(new CitizenHappinessHandler().getHappiness(colony, replacement)), "Happiness became non-finite");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void rejectsAnInvalidFirstThreatAndReleasesLostTargets(final GameTestHelper helper)
    {
        final ServerLevel world = helper.getLevel();
        final EntityCitizen guard = (EntityCitizen) ModEntities.CITIZEN.create(world);
        final LivingEntity neutral = EntityType.COW.create(world);
        final Zombie enemy = EntityType.ZOMBIE.create(world);
        final class TestAI extends AttackMoveAI<EntityCitizen>
        {
            private int kills;

            private TestAI()
            {
                super(guard, new TickRateStateMachine<IAIState>(CombatAIStates.NO_TARGET, ignored -> {}));
            }

            @Override
            protected void onTargetDied(final LivingEntity victim)
            {
                kills++;
            }

            LivingEntity select()
            {
                checkForTarget();
                return target;
            }
        }
        final TestAI combat = new TestAI();
        guard.getThreatTable().addThreat(neutral, 80);
        guard.getThreatTable().addThreat(enemy, 10);
        combat.select();
        helper.assertTrue(combat.select() == enemy, "An invalid initial report blocked a valid threat");
        guard.getThreatTable().resetTable();
        helper.assertTrue(combat.select() == null, "Lost target was retained by the AI");
        guard.getThreatTable().addThreat(enemy, 10);
        helper.assertTrue(combat.select() == enemy, "Could not reacquire a target");
        enemy.discard();
        helper.assertTrue(combat.select() == null && combat.kills == 0, "Unloading an enemy granted kill credit");
        helper.succeed();
    }

    private static BuildingGuardTower createGuardTower(final GameTestHelper helper, final ServerPlayer owner)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack loading interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos hall = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos post = hall.east(7);
        for (final BlockPos floor : BlockPos.betweenClosed(hall.below().north().west(), post.below().south(3).east(4)))
        {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(hall, ModBlocks.blockHutTownHall.defaultBlockState());
        level.setBlockAndUpdate(post, ModBlocks.blockHutGuardTower.defaultBlockState());
        final IColony colony = IColonyManager.getInstance().createColony(level, hall, owner,
          "Tower test", Constants.DEFAULT_STYLE);
        final TileEntityColonyBuilding townHall = (TileEntityColonyBuilding) level.getBlockEntity(hall);
        townHall.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHall.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony.getBuildingManager().addNewBuilding(townHall, level);
        final TileEntityColonyBuilding tower = (TileEntityColonyBuilding) level.getBlockEntity(post);
        tower.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        tower.setBlueprintPath("military/guardtower1.blueprint");
        final BuildingGuardTower guards = (BuildingGuardTower) colony.getBuildingManager().addNewBuilding(tower, level);
        return guards;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_promotion")
    public void promotionMovesWorkAndHousingOnceAndRespectsHiringModes(final GameTestHelper helper)
    {
        final BuildingGuardTower tower = createGuardTower(helper, helper.makeMockServerPlayerInLevel());
        final var colony = tower.getColony();
        final var roster = colony.getCitizenManager();
        tower.setBuildingLevel(1);
        tower.onUpgradeComplete(1);
        final var roles = tower.getModuleSnapshot(GuardBuildingModule.class);
        final var archer = tower.getModuleMatching(GuardBuildingModule.class, role -> role.getJobEntry() == ModJobs.archer.get());
        for (final var role : roles) role.setHiringMode(HiringMode.LOCKED);
        final var trainees = tower.getSetting(AbstractBuildingGuards.HIRE_TRAINEE);
        if (!trainees.getValue()) trainees.trigger();

        final var school = ModBuildings.archery.get().produceBuilding(tower.getID().east(8), colony);
        school.setBuildingLevel(1);
        final var trainer = school.getFirstModuleOccurance(WorkAtHomeBuildingModule.class);
        final var trainee = roster.createAndRegisterCivilianData();
        helper.assertTrue(trainer.assignCitizen(trainee) && trainee.getHomeBuilding() == school, "Trainee housing was not attached");
        final var before = trainer.getAssignmentSnapshot();
        final var other = roster.createAndRegisterCivilianData();
        helper.assertTrue(roster.getJoblessCitizen() == other && roster.getEmployedCount() == 1, "Incorrect initial workforce");
        for (final var role : roles) role.onColonyTick(colony);
        helper.assertTrue(trainee.getWorkBuilding() == school && tower.getAssignedCitizenSnapshot().isEmpty(), "Locked role stole a worker");

        archer.setHiringMode(HiringMode.AUTO);
        for (final var role : roles) role.onColonyTick(colony);
        helper.assertTrue(archer.hasAssignedCitizen(trainee) && trainee.getWorkBuilding() == tower && trainee.getHomeBuilding() == tower
            && trainee.getJob().getJobRegistryEntry() == ModJobs.archer.get(), "A trainee lost housing, job or priority on promotion");
        helper.assertTrue(!trainer.hasAssignedCitizen() && before.size() == 1 && trainer.getAssignmentSnapshot().isEmpty()
            && roster.getEmployedCount() == 1 && roster.getJoblessCitizen() == other, "Promotion duplicated a job or invalidated an active traversal");
        final var previous = trainee.getJob();
        helper.assertTrue(!archer.assignCitizen(other) && trainee.getJob() == previous, "Tower capacity was exceeded");
        trainee.setJob(null);
        helper.assertTrue(roster.getEmployedCount() == 0 && !archer.hasAssignedCitizen() && trainee.getHomeBuilding() == null,
          "Firing left the tower occupied");
        other.setIsChild(true);
        trainee.setIsChild(true);
        helper.assertTrue(roster.getJoblessCitizen() == null, "Child offered to a worker module");
        other.setIsChild(false);
        helper.assertTrue(roster.getJoblessCitizen() == other, "Mature citizen was not made available");
        for (final var role : roles) role.onColonyTick(colony);
        helper.assertTrue(archer.hasAssignedCitizen(other) && roster.getEmployedCount() == 1, "An empty tower did not hire an adult");
        roster.removeCivilian(other);
        helper.assertTrue(roster.getEmployedCount() == 0 && roster.getJoblessCitizen() == null && !archer.hasAssignedCitizen(),
          "Departed citizen still employed");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_birth_timer")
    public void birthTimerSurvivesReloadAndRejectsInvalidData(final GameTestHelper helper)
    {
        final var colony = createGuardTower(helper, helper.makeMockServerPlayerInLevel()).getColony();
        final var manager = (ReproductionManager) colony.getReproductionManager();
        final var tag = new CompoundTag();
        tag.putInt("nextBirthAttemptTicks", 2080);
        manager.read(tag);
        manager.onColonyTick(colony);
        manager.write(tag);
        helper.assertTrue(tag.getInt("nextBirthAttemptTicks") == 1580, "The remaining birth interval was reset");
        tag.putInt("nextBirthAttemptTicks", Integer.MAX_VALUE);
        manager.read(tag);
        manager.read(new CompoundTag());
        manager.write(tag);
        helper.assertTrue(tag.getInt("nextBirthAttemptTicks") == 1580, "Invalid legacy timer prevented new attempts");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_growth")
    public void childRestoresGrowthAndLeavesItsChildActivities(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BuildingGuardTower tower = createGuardTower(helper, helper.makeMockServerPlayerInLevel());
        final var roster = tower.getColony().getCitizenManager();
        final CitizenData child = (CitizenData) roster.createAndRegisterCivilianData();
        child.setIsChild(true);
        child.setChildGrowthTicks(72000);
        final var saved = child.serializeNBT();
        child.setChildGrowthTicks(0);
        child.deserializeNBT(saved);
        helper.assertTrue(child.isChild() && child.getChildGrowthTicks() == 72000, "Reload lost growth progress");
        roster.spawnOrCreateCivilian(child, level, tower.getID().above(), true);
        final var live = (EntityCitizen) child.getEntity().orElseThrow();
        helper.assertTrue(live.isBaby() && live.getEntityData().get(EntityCitizen.DATA_IS_CHILD), "Respawn lost the child model");
        for (int i = 0; i < 550 && live.isBaby(); ++i) live.getCitizenAI().tick();
        helper.assertTrue(!live.isBaby() && !child.isChild() && !live.getEntityData().get(EntityCitizen.DATA_IS_CHILD)
            && !child.serializeNBT().contains("childGrowthTicks"), "A mature citizen retained child state");
        child.setIsChild(true);
        for (int i = 0; i < 550; ++i) live.getCitizenAI().tick();
        helper.assertTrue(live.isBaby() && child.getChildGrowthTicks() < 4000, "A retired transition aged the same citizen twice");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_follow_scroll")
    public void temporaryFollowSurvivesReloadAndRespectsNewOrders(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final BuildingGuardTower guards = createGuardTower(helper, owner);
        final GuardBuildingModule module = guards.getModuleMatching(GuardBuildingModule.class, job -> job.getJobEntry() == ModJobs.druid.get());
        final ICitizenData data = guards.getColony().getCitizenManager().spawnOrCreateCitizen(null, level, guards.getID().above());
        helper.assertTrue(module != null && module.assignCitizen(data), "Could not assign a guard");
        final var guard = data.getEntity().orElseThrow();
        final long now = level.getGameTime();
        guards.beginTemporaryFollow(owner, Set.of(guard.getUUID()), now + 100);
        helper.assertTrue(!guards.checkTemporaryFollow() && GuardTaskSetting.FOLLOW.equals(guards.getTask()), "Scroll expired early");
        final var saved = guards.serializeNBT();
        helper.assertTrue(saved.getLong("scrollFollowUntil") == now + 100 && saved.getList("scrollGuards", 11).size() == 1,
          "Scroll lost the deployed guard or its deadline");
        guards.setPlayerToFollow(owner);
        helper.assertTrue(!guards.checkTemporaryFollow() && !guards.serializeNBT().contains("scrollFollowUntil") && GuardTaskSetting.FOLLOW.equals(guards.getTask()),
          "A manual order kept the old timer");
        saved.putLong("scrollFollowUntil", now);
        guards.deserializeNBT(saved);
        helper.assertTrue(guards.checkTemporaryFollow() && !guards.checkTemporaryFollow() && GuardTaskSetting.PATROL.equals(guards.getTask()),
          "A restored deployment did not finish exactly once");
        helper.assertTrue(data.getEntity().orElse(null) == guard && guard.isAlive() && guard.blockPosition().closerThan(guards.getID(), 12),
          "An available home tower replaced or lost its guard");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_knight_hands")
    public void knightKeepsBothHandsIndependentAcrossCombatAndReload(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BuildingGuardTower guards = createGuardTower(helper, helper.makeMockServerPlayerInLevel());
        guards.setBuildingLevel(1);
        final IColony colony = guards.getColony();
        final var module = guards.getModuleMatching(GuardBuildingModule.class, role -> role.getJobEntry() == ModJobs.knight.get());
        final var data = colony.getCitizenManager().spawnOrCreateCitizen(null, level, guards.getID().above());
        helper.assertTrue(module != null && module.assignCitizen(data), "Knight was not hired");
        final EntityCitizen knight = (EntityCitizen) data.getEntity().orElseThrow();
        data.setSaturation(10);
        knight.setHealth(4);
        helper.assertTrue(!knight.getCitizenDiseaseHandler().isHurt(), "Low health alone sent a guard to hospital");
        knight.setHealth(knight.getMaxHealth());
        final class Combat extends KnightCombatAI
        {
            Combat()
            {
                super(knight, new TickRateStateMachine<IAIState>(CombatAIStates.NO_TARGET, ignored -> {}), (EntityAIKnight) data.getJob().getWorkerAI());
            }

            void defend(final Zombie enemy)
            {
                target = enemy;
                nextAttackTime = level.getGameTime() + 30;
                attackProtect();
            }

            void loseTarget() { clearTarget(); }
        }

        final Combat ai = new Combat();
        final Zombie enemy = EntityType.ZOMBIE.create(level);
        final var bag = data.getInventory();
        for (int slot = 0; slot < bag.getSlots(); ++slot) bag.setStackInSlot(slot, ItemStack.EMPTY);
        bag.setStackInSlot(0, new ItemStack(Items.SHIELD));
        bag.setStackInSlot(9, new ItemStack(Items.STONE_SWORD));
        helper.assertTrue(ai.canAttack() && knight.getMainHandItem() == bag.getStackInSlot(9), "Knight did not equip his sword");
        ai.defend(enemy);
        helper.assertTrue(!knight.isBlocking() && bag.getHeldItem(InteractionHand.OFF_HAND).isEmpty(), "Unresearched shield or a mirrored sword");
        colony.getResearchManager().getResearchEffects().applyEffect(new GlobalResearchEffect(ResearchConstants.SHIELD_USAGE, 1, 1));
        ai.defend(enemy);
        final ItemStack shield = bag.getStackInSlot(0);
        final var patterns = shield.getOrCreateTagElement("BlockEntityTag").get(NbtTagConstants.TAG_BANNER_PATTERNS);
        helper.assertTrue(knight.isBlocking() && knight.getOffhandItem() == shield && patterns != colony.getColonyFlag()
          && colony.getColonyFlag().equals(patterns), "Shield did not get a separate copy of the flag");
        bag.setStackInSlot(3, new ItemStack(Items.WOODEN_SWORD));
        helper.assertTrue(ai.canAttack() && knight.getMainHandItem() == bag.getStackInSlot(3)
          && bag.getHeldItem(InteractionHand.OFF_HAND) == shield && knight.isBlocking(), "Reselecting a weapon discarded the shield");
        final CompoundTag saved = new CompoundTag();
        bag.write(saved);
        final InventoryCitizen restored = new InventoryCitizen("reload", false);
        restored.read(saved);
        helper.assertTrue(restored.getHeldItemSlot(InteractionHand.OFF_HAND) == 0 && restored.getHeldItemSlot(InteractionHand.MAIN_HAND) == 3,
          "Hand assignment did not survive a save");
        saved.putInt(NbtTagConstants.TAG_OFFHAND_HELD_ITEM_SLOT, 3);
        restored.read(saved);
        helper.assertTrue(restored.getHeldItem(InteractionHand.OFF_HAND).isEmpty() && restored.getHeldItem(InteractionHand.MAIN_HAND).is(Items.WOODEN_SWORD),
          "Legacy save assigned the same sword twice");
        saved.remove(NbtTagConstants.TAG_HELD_ITEM_SLOT);
        saved.remove(NbtTagConstants.TAG_OFFHAND_HELD_ITEM_SLOT);
        restored.read(saved);
        helper.assertTrue(restored.getHeldItem(InteractionHand.OFF_HAND).isEmpty() && restored.getHeldItem(InteractionHand.MAIN_HAND).isEmpty(),
          "Missing held slots were read as slot zero");
        ai.loseTarget();
        helper.assertTrue(!knight.isBlocking(), "Lost target but kept blocking");
        ai.defend(enemy);
        bag.extractItem(0, 1, true);
        helper.assertTrue(knight.isBlocking(), "Simulated transfer lowered the shield");
        helper.assertTrue(bag.extractItem(0, 1, false) == shield && knight.getOffhandItem().isEmpty() && !knight.isBlocking(),
          "Shield remained active after extraction");
        bag.getStackInSlot(3).enchant(Enchantments.SHARPNESS, 5);
        helper.assertTrue(ai.canAttack() && knight.getMainHandItem() == bag.getStackInSlot(9), "In-place enchantment bypassed tower level");
        bag.setStackInSlot(9, new ItemStack(Items.DIRT));
        helper.assertTrue(!ai.canAttack() && knight.getMainHandItem().isEmpty(), "Knight used an unavailable weapon");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_ranger_hands")
    public void rangerRechecksBowAndStopsDrawingOnDisarm(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final var post = createGuardTower(helper, helper.makeMockServerPlayerInLevel());
        post.setBuildingLevel(1);
        final var module = post.getModuleMatching(GuardBuildingModule.class, role -> role.getJobEntry() == ModJobs.archer.get());
        final var data = post.getColony().getCitizenManager().spawnOrCreateCitizen(null, level, post.getID().above());
        helper.assertTrue(module != null && module.assignCitizen(data), "Archer was not hired");
        final EntityCitizen ranger = (EntityCitizen) data.getEntity().orElseThrow();
        final class Combat extends RangerCombatAI
        {
            Combat()
            {
                super(ranger, new TickRateStateMachine<IAIState>(CombatAIStates.NO_TARGET, ignored -> {}), (EntityAIRanger) data.getJob().getWorkerAI());
                target = EntityType.ZOMBIE.create(level);
                nextAttackTime = level.getGameTime() + 30;
            }

            void loseTarget() { clearTarget(); }
        }

        final var bag = data.getInventory();
        for (int slot = 0; slot < bag.getSlots(); ++slot) bag.setStackInSlot(slot, ItemStack.EMPTY);
        final var ai = new Combat();
        bag.setStackInSlot(23, new ItemStack(Items.BOW));
        helper.assertTrue(ai.canAttack() && ranger.getUseItem() == bag.getStackInSlot(23), "Ranger did not draw the available bow");
        ai.loseTarget();
        helper.assertTrue(!ranger.isUsingItem(), "Ranger kept drawing after losing the enemy");
        helper.assertTrue(ai.canAttack(), "Ranger lost an equipped bow");
        bag.extractItem(23, 1, false);
        helper.assertTrue(!ranger.isUsingItem() && ranger.getMainHandItem().isEmpty() && !ai.canAttack(), "Ranger drew an extracted bow");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_druid_splash")
    public void druidSplashSeparatesAlliesAndEnemiesOnVanillaImpact(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BuildingGuardTower guards = createGuardTower(helper, helper.makeMockServerPlayerInLevel());
        final IColony colony = guards.getColony();
        final BlockPos post = guards.getID();
        final GuardBuildingModule module = guards.getModuleMatching(GuardBuildingModule.class, job -> job.getJobEntry() == ModJobs.druid.get());
        final ICitizenData data = colony.getCitizenManager().spawnOrCreateCitizen(null, level, post.above());
        helper.assertTrue(module != null && module.assignCitizen(data) && data.getJob() instanceof JobDruid, "Druid was not hired");
        final EntityCitizen druid = (EntityCitizen) data.getEntity().orElseThrow();
        final EntityCitizen ally = (EntityCitizen) colony.getCitizenManager().spawnOrCreateCitizen(null, level, post.south()).getEntity().orElseThrow();
        final Zombie enemy = EntityType.ZOMBIE.create(level);
        druid.setPos(post.getX() + 0.5, post.getY(), post.getZ() + 1.5);
        ally.setPos(druid.position().add(1, 0, 0));
        ally.setHealth(ally.getMaxHealth() * 0.2f);
        enemy.setPos(druid.position().add(2, 0, 0));
        enemy.setNoAi(true);
        helper.assertTrue(level.addFreshEntity(enemy), "Could not add the nearby monster");

        final class ExposedDruidAI extends DruidCombatAI
        {
            private ExposedDruidAI()
            {
                super(druid, new TickRateStateMachine<IAIState>(CombatAIStates.NO_TARGET, ignored -> {}), (EntityAIDruid) data.getJob().getWorkerAI());
            }

            LivingEntity prioritize()
            {
                addTargetThreat(enemy);
                addTargetThreat(ally);
                return checkForTarget() ? target : null;
            }
        }
        helper.assertTrue(new ExposedDruidAI().prioritize() == ally, "Druid did not prioritize the critically injured ally");

        // Enter through ThrownPotion.onHit. Calling the subclass's applySplash directly
        // would mask a missing Fabric hook for the private vanilla method.
        final ItemStack splash = PotionUtils.setCustomEffects(new ItemStack(Items.SPLASH_POTION), List.of(
          new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200), new MobEffectInstance(MobEffects.WEAKNESS, 200)));
        new DruidPotionEntity(ModEntities.DRUID_POTION, level)
        {
            void impact()
            {
                setOwner(druid);
                setItem(splash);
                setPos(ally.position());
                onHit(new EntityHitResult(ally));
            }
        }.impact();
        helper.assertTrue(ally.hasEffect(MobEffects.DAMAGE_BOOST) && !ally.hasEffect(MobEffects.WEAKNESS), "Ally received a harmful effect");
        helper.assertTrue(enemy.hasEffect(MobEffects.WEAKNESS) && !enemy.hasEffect(MobEffects.DAMAGE_BOOST), "Enemy received a benefit");
        helper.assertTrue(!druid.hasEffect(MobEffects.WEAKNESS), "Druid debuffed itself");
        new ThrownPotion(EntityType.POTION, level)
        {
            void impact()
            {
                setItem(splash);
                setPos(ally.position());
                onHit(new EntityHitResult(ally));
            }
        }.impact();
        helper.assertTrue(ally.hasEffect(MobEffects.WEAKNESS) && enemy.hasEffect(MobEffects.DAMAGE_BOOST), "Vanilla splash was filtered");
        enemy.discard();
        helper.succeed();
    }
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_movement")
    public void raidersTakeUsefulWaypointsInEitherDirection(final GameTestHelper helper)
    {
        final BlockPos start = new BlockPos(-35, 5, 8);
        final BlockPos target = start.east(60);
        final BlockPos next = start.east(18);
        final BlockPos later = start.east(36);
        helper.assertTrue(ShipBasedRaiderUtils.chooseWaypointFor(List.of(next), start, target).equals(next),
          "Ignored the only waypoint");
        helper.assertTrue(ShipBasedRaiderUtils.chooseWaypointFor(List.of(next, later), start, target).equals(next)
          && ShipBasedRaiderUtils.chooseWaypointFor(List.of(later, next), start, target).equals(next),
          "A reversed route picked a different waypoint");
        helper.assertTrue(ShipBasedRaiderUtils.chooseWaypointFor(List.of(next, later), next.west(1), target).equals(later)
          && ShipBasedRaiderUtils.chooseWaypointFor(List.of(start, next), later, target).equals(target),
          "A raider returned to a point it already passed");
        helper.succeed();
    }

}
