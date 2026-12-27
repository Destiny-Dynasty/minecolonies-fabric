package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.colony.VisitorData;
import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.coremod.entity.ai.citizen.healer.Patient;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import com.minecolonies.api.util.constant.CitizenConstants;
import com.minecolonies.coremod.entity.ai.citizen.healer.EntityAIWorkHealer;
import com.minecolonies.api.util.Disease;
import com.minecolonies.coremod.colony.jobs.JobHealer;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingHospital;
import net.minecraft.world.entity.ExperienceOrb;
import com.minecolonies.coremod.util.ExperienceUtils;
import com.minecolonies.coremod.colony.jobs.JobChickenHerder;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingTownHall;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.tileentities.TileEntityGrave;
import net.minecraft.world.entity.EquipmentSlot;
import com.minecolonies.coremod.placementhandlers.main.SuppliesHandler;
import com.minecolonies.coremod.placementhandlers.main.SupplyBlueprint;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.api.entity.pathfinding.PathingStuckHandler;
import com.minecolonies.coremod.colony.requestsystem.resolvers.BuildingRequestResolver;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.api.inventory.container.ContainerBuildingInventory;
import net.minecraft.world.item.SuspiciousStewItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.MushroomCow;
import com.minecolonies.coremod.colony.jobs.JobShepherd;
import com.minecolonies.coremod.colony.jobs.JobCowboy;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCowboy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.animal.Bee;
import com.minecolonies.api.util.constant.BuildingConstants;
import com.minecolonies.coremod.entity.ai.citizen.beekeeper.EntityAIWorkBeekeeper;
import com.minecolonies.coremod.colony.jobs.JobBeekeeper;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBeekeeper;
import net.minecraft.world.level.block.LiquidBlock;
import com.minecolonies.coremod.colony.jobs.JobConcreteMixer;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingConcreteMixer;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.GameType;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.coremod.colony.requestsystem.requests.StandardRequests;
import com.minecolonies.coremod.colony.requestsystem.resolvers.WarehouseConcreteRequestResolver;
import com.mojang.authlib.GameProfile;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.advancements.open_gui_window.OpenGuiWindowCriterionInstance;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IVisitorData;
import com.minecolonies.api.colony.IVisitorViewData;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.colonyEvents.EventStatus;
import com.minecolonies.api.colony.colonyEvents.IColonyRaidEvent;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.modules.IMinimumStockModule;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.managers.interfaces.IRaiderManager;
import com.minecolonies.api.colony.permissions.Explosions;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateConstants;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.combat.threat.ThreatTableEntry;
import com.minecolonies.api.entity.mobs.AbstractEntityRaiderMob;
import com.minecolonies.api.entity.pathfinding.IPathJob;
import com.minecolonies.api.entity.pathfinding.PathFindingStatus;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.inventory.ModContainers;
import com.minecolonies.api.network.IMessage;
import com.minecolonies.api.network.PacketUtils;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.colony.requestsystem.requestable.Tool;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.research.IGlobalResearch;
import com.minecolonies.api.research.IGlobalResearchTree;
import com.minecolonies.api.research.ILocalResearch;
import com.minecolonies.api.research.util.ResearchState;
import com.minecolonies.api.research.util.ResearchConstants;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.api.util.constant.WindowConstants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.ColonyView;
import com.minecolonies.coremod.colony.crafting.CustomRecipeManagerMessage;
import com.minecolonies.coremod.colony.buildings.DefaultBuildingInstance;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.mobs.EntityMercenary;
import com.minecolonies.coremod.entity.ai.citizen.farmer.EntityAIWorkFarmer;
import com.minecolonies.coremod.entity.ai.citizen.crusher.EntityAIWorkCrusher;
import com.minecolonies.coremod.entity.ai.citizen.smelter.EntityAIWorkSmelter;
import com.minecolonies.coremod.entity.ai.citizen.cook.EntityAIWorkCook;
import com.minecolonies.coremod.entity.ai.citizen.cook.EntityAIWorkCookAssistant;
import com.minecolonies.coremod.entity.ai.citizen.baker.EntityAIWorkBaker;
import com.minecolonies.coremod.entity.ai.citizen.miner.EntityAIStructureMiner;
import com.minecolonies.coremod.entity.ai.citizen.builder.EntityAIStructureBuilder;
import com.minecolonies.coremod.entity.ai.citizen.guard.EntityAIKnight;
import com.minecolonies.coremod.entity.ai.citizen.deliveryman.EntityAIWorkDeliveryman;
import com.minecolonies.coremod.entity.ai.citizen.lumberjack.EntityAIWorkLumberjack;
import com.minecolonies.coremod.entity.ai.citizen.lumberjack.Tree;
import com.minecolonies.coremod.entity.ai.citizen.research.EntityAIWorkResearcher;
import com.minecolonies.coremod.entity.ai.citizen.stonemason.EntityAIWorkStonemason;
import com.minecolonies.coremod.entity.ai.citizen.stonesmeltery.EntityAIWorkStoneSmeltery;
import com.minecolonies.coremod.entity.citizen.VisitorCitizen;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.entity.CustomArrowEntity;
import com.minecolonies.coremod.entity.NewBobberEntity;
import com.minecolonies.coremod.entity.SpearEntity;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import com.minecolonies.coremod.colony.workorders.WorkOrderBuilding;
import com.minecolonies.coremod.colony.workorders.WorkOrderDecoration;
import com.minecolonies.coremod.colony.workorders.WorkOrderPlantationField;
import com.minecolonies.coremod.colony.buildings.modules.CourierAssignmentModule;
import com.minecolonies.coremod.colony.buildings.modules.DeliverymanAssignmentModule;
import com.minecolonies.coremod.colony.buildings.modules.BuildingModules;
import com.minecolonies.coremod.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.BedHandlingModule;
import com.minecolonies.coremod.colony.buildings.modules.EntityListModule;
import com.minecolonies.coremod.colony.buildings.modules.GuardBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.ItemListModule;
import com.minecolonies.coremod.colony.buildings.modules.FurnaceUserModule;
import com.minecolonies.coremod.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.coremod.colony.buildings.modules.QuarryModule;
import com.minecolonies.coremod.colony.buildings.modules.WarehouseModule;
import com.minecolonies.coremod.colony.buildings.modules.EnchanterStationsModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCrusher;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingDeliveryman;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingFarmer;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingGuardTower;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingEnchanter;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingLumberjack;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingStonemason;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingSmeltery;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCook;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBaker;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingStoneSmeltery;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.coremod.colony.buildings.workerbuildings.PostBox;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingUniversity;
import com.minecolonies.coremod.colony.jobs.JobBuilder;
import com.minecolonies.coremod.colony.jobs.JobCrusher;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import com.minecolonies.coremod.colony.jobs.JobFarmer;
import com.minecolonies.coremod.colony.jobs.JobKnight;
import com.minecolonies.coremod.colony.jobs.JobMiner;
import com.minecolonies.coremod.colony.jobs.JobLumberjack;
import com.minecolonies.coremod.colony.jobs.JobResearch;
import com.minecolonies.coremod.colony.jobs.JobStonemason;
import com.minecolonies.coremod.colony.jobs.JobSmelter;
import com.minecolonies.coremod.colony.jobs.JobCook;
import com.minecolonies.coremod.colony.jobs.JobCookAssistant;
import com.minecolonies.coremod.colony.jobs.JobBaker;
import com.minecolonies.coremod.colony.jobs.JobStoneSmeltery;
import com.minecolonies.coremod.colony.buildings.modules.settings.BoolSetting;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.coremod.colony.managers.RaidManager;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.barbarianEvent.BarbarianRaidEvent;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.barbarianEvent.Horde;
import com.minecolonies.coremod.colony.fields.FarmField;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.EntityState;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.ai.statemachine.AIOneTimeEventTarget;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateStateMachine;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.combat.CombatAIStates;
import com.minecolonies.coremod.colony.requestsystem.resolvers.DeliveryRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.resolvers.PickupRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.resolvers.PrivateWorkerCraftingRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.resolvers.PublicWorkerCraftingProductionResolver;
import com.minecolonies.coremod.colony.requestsystem.resolvers.WarehouseRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.locations.EntityLocation;
import com.minecolonies.coremod.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.coremod.colony.workorders.WorkOrderMiner;
import com.minecolonies.coremod.items.ItemBannerRallyGuards;
import com.minecolonies.coremod.items.ItemSupplyCampDeployer;
import com.minecolonies.coremod.items.ItemSupplyChestDeployer;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.EntityUtils;
import com.minecolonies.coremod.util.ChunkDataHelper;
import com.minecolonies.coremod.util.WorkerUtil;
import com.minecolonies.coremod.entity.ai.citizen.miner.MinerLevel;
import com.minecolonies.coremod.entity.ai.util.BuildingStructureHandler;
import com.minecolonies.coremod.tileentities.TileEntityWareHouse;
import com.minecolonies.coremod.network.NetworkChannel;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.coremod.network.messages.PermissionsMessage;
import com.minecolonies.coremod.network.messages.client.BlockParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.CircleParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.CompostParticleMessage;
import com.minecolonies.coremod.network.messages.client.CreateColonyMessage;
import com.minecolonies.coremod.network.messages.client.GlobalQuestSyncMessage;
import com.minecolonies.coremod.network.messages.client.UpdateClientWithCompatibilityMessage;
import com.minecolonies.coremod.network.messages.client.ItemParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.LocalizedParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.OpenDecoBuildWindowMessage;
import com.minecolonies.coremod.network.messages.client.OpenPlantationFieldBuildWindowMessage;
import com.minecolonies.coremod.network.messages.client.OpenSuggestionWindowMessage;
import com.minecolonies.coremod.network.messages.client.OpenTownHallWindowMessage;
import com.minecolonies.coremod.network.messages.client.PlayAudioMessage;
import com.minecolonies.coremod.network.messages.client.SaveStructureNBTMessage;
import com.minecolonies.coremod.network.messages.client.ServerUUIDMessage;
import com.minecolonies.coremod.network.messages.client.SleepingParticleMessage;
import com.minecolonies.coremod.network.messages.client.StreamParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.SyncPathMessage;
import com.minecolonies.coremod.network.messages.client.SyncPathReachedMessage;
import com.minecolonies.coremod.network.messages.client.StopMusicMessage;
import com.minecolonies.coremod.network.messages.client.UpdateChunkCapabilityMessage;
import com.minecolonies.coremod.network.messages.client.UpdateChunkRangeCapabilityMessage;
import com.minecolonies.coremod.network.messages.client.VanillaParticleMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyListMessage;
import com.minecolonies.coremod.research.GlobalResearchTreeMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewBuildingViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewCitizenViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.OpenCitizenWindowMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewFieldsUpdateMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewRemoveBuildingMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewRemoveCitizenMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewRemoveMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewRemoveWorkOrderMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyVisitorViewDataMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewResearchManagerViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewWorkOrderMessage;
import com.minecolonies.coremod.network.messages.client.colony.PlayMusicAtPosMessage;
import com.minecolonies.coremod.network.messages.client.colony.PlaySoundForCitizenMessage;
import com.minecolonies.coremod.network.messages.splitting.SplitPacketMessage;
import com.minecolonies.coremod.network.messages.server.DecorationBuildRequestMessage;
import com.minecolonies.coremod.network.messages.server.DirectPlaceMessage;
import com.minecolonies.coremod.network.messages.server.ClickGuiButtonTriggerMessage;
import com.minecolonies.coremod.network.messages.server.OpenGuiWindowTriggerMessage;
import com.minecolonies.coremod.network.messages.server.PlantationFieldBuildRequestMessage;
import com.minecolonies.coremod.network.messages.server.OpenTownHallWindowRequestMessage;
import com.minecolonies.coremod.network.messages.server.ReactivateBuildingMessage;
import com.minecolonies.coremod.network.messages.server.RemoveFromRallyingListMessage;
import com.minecolonies.coremod.network.messages.server.ResourceScrollSaveWarehouseSnapshotMessage;
import com.minecolonies.coremod.network.messages.server.SwitchBuildingWithToolMessage;
import com.minecolonies.coremod.network.messages.server.ToggleBannerRallyGuardsMessage;
import com.minecolonies.coremod.network.messages.server.TransferRecipeCraftingTeachingMessage;
import com.minecolonies.coremod.network.messages.server.colony.ColonyFlagChangeMessage;
import com.minecolonies.coremod.network.messages.server.colony.ColonyNameStyleMessage;
import com.minecolonies.coremod.network.messages.server.colony.ColonyStructureStyleMessage;
import com.minecolonies.coremod.network.messages.server.colony.ColonyTextureStyleMessage;
import com.minecolonies.coremod.network.messages.server.colony.ChangeFreeToInteractBlockMessage;
import com.minecolonies.coremod.network.messages.server.colony.ColonyDeleteOwnMessage;
import com.minecolonies.coremod.network.messages.server.colony.HireSpiesMessage;
import com.minecolonies.coremod.network.messages.server.colony.OpenInventoryMessage;
import com.minecolonies.coremod.network.messages.server.colony.TeamColonyColorChangeMessage;
import com.minecolonies.coremod.network.messages.server.colony.TeleportToColonyMessage;
import com.minecolonies.coremod.network.messages.server.colony.HireMercenaryMessage;
import com.minecolonies.coremod.network.messages.server.colony.InteractionClose;
import com.minecolonies.coremod.network.messages.server.colony.InteractionResponse;
import com.minecolonies.coremod.network.messages.server.colony.TownHallRenameMessage;
import com.minecolonies.coremod.network.messages.server.colony.ToggleHousingMessage;
import com.minecolonies.coremod.network.messages.server.colony.ToggleHelpMessage;
import com.minecolonies.coremod.network.messages.server.colony.ToggleJobMessage;
import com.minecolonies.coremod.network.messages.server.colony.WorkOrderChangeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.HutRenameMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.BuildRequestMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.BuildPickUpMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.BuildingSetStyleMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.ChangeDeliveryPriorityMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.CourierHiringModeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.GiveToolMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.ForcePickupMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.HireFireMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.OpenCraftingGUIMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.AssignFilterableEntityMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.AssignFilterableItemMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.MarkBuildingDirtyMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.QuarryHiringModeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.RecallCitizenHutMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.ResetFilterableItemMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.TransferItemsRequestMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.AddMinimumStockToBuildingModuleMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.RemoveMinimumStockFromBuildingModuleMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.TriggerSettingMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.home.AssignUnassignMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.worker.BuildingHiringModeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.worker.AddRemoveRecipeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.worker.ChangeRecipePriorityMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.builder.BuilderSelectWorkOrderMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.fields.FarmFieldPlotResizeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.fields.FarmFieldRegistrationMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.fields.FarmFieldUpdateSeedMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.fields.AssignFieldMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.fields.AssignmentModeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.guard.GuardSetMinePosMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.miner.MinerSetLevelMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.miner.MinerRepairLevelMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.university.TryResearchMessage;
import com.minecolonies.coremod.network.messages.server.colony.ToggleMoveInMessage;
import com.minecolonies.coremod.network.messages.server.colony.UpdateRequestStateMessage;
import com.minecolonies.coremod.network.messages.server.colony.citizen.AdjustSkillCitizenMessage;
import com.minecolonies.coremod.network.messages.server.colony.citizen.PauseCitizenMessage;
import com.minecolonies.coremod.network.messages.server.colony.citizen.RecallSingleCitizenMessage;
import com.minecolonies.coremod.network.messages.server.colony.citizen.RestartCitizenMessage;
import com.minecolonies.coremod.network.messages.server.colony.citizen.TransferItemsToCitizenRequestMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.worker.RecallCitizenMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.worker.ToggleRecipeMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.enchanter.EnchanterWorkerSetMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.postbox.PostBoxRequestMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.warehouse.SortWarehouseMessage;
import com.minecolonies.coremod.network.messages.server.colony.building.warehouse.UpgradeWarehouseMessage;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.placement.handlers.placement.PlacementError;
import com.ldtteam.structurize.util.PlacementSettings;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.common.extensions.IForgeMenuType;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.EventPriority;
import com.minecolonies.fabric.event.ForgeEventFactory;
import com.minecolonies.fabric.event.SubscribeEvent;
import com.minecolonies.fabric.event.entity.item.ItemTossEvent;
import com.minecolonies.fabric.event.entity.ProjectileImpactEvent;
import com.minecolonies.fabric.event.entity.EntityTravelToDimensionEvent;
import com.minecolonies.fabric.event.entity.living.LivingConversionEvent;
import com.minecolonies.fabric.event.entity.living.MobSpawnEvent;
import com.minecolonies.fabric.event.entity.player.ArrowNockEvent;
import com.minecolonies.fabric.event.entity.player.ArrowLooseEvent;
import com.minecolonies.fabric.event.entity.player.EntityItemPickupEvent;
import com.minecolonies.fabric.event.entity.player.ItemFishedEvent;
import com.minecolonies.fabric.event.level.BlockEvent;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import com.minecolonies.api.inventory.container.ContainerCraftingFurnace;
import com.minecolonies.api.inventory.container.ContainerCrafting;
import com.minecolonies.api.inventory.container.ContainerCitizenInventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.ClientMessageBridge;
import com.minecolonies.fabric.network.NetworkEvent;
import io.netty.buffer.Unpooled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Focused server-side fixtures for the Fabric port.
 *
 * <p>The entrypoint is opt-in through Fabric API's GameTest runner. Normal
 * client and dedicated-server launches do not execute these methods.</p>
 */
public final class MineColoniesGameTests implements FabricGameTest
{
    private static final Logger LOGGER = LoggerFactory.getLogger(MineColoniesGameTests.class);
    private static final String TEST_BATCH = "minecolonies_fabric_port";
    private static final String RESEARCHER_LONG_RANGE_TEST_BATCH = "minecolonies_fabric_researcher_long_range_port";
    private static final String FARMER_TEST_BATCH = "minecolonies_fabric_farmer_port";
    private static final String FARMER_PLANT_TEST_BATCH = "minecolonies_fabric_farmer_plant_port";
    private static final String FARMER_HOE_TEST_BATCH = "minecolonies_fabric_farmer_hoe_port";
    private static final String FARMER_NAVIGATION_TEST_BATCH = "minecolonies_fabric_farmer_navigation_port";
    private static final String LUMBERJACK_TEST_BATCH = "minecolonies_fabric_lumberjack_port";
    private static final String MINER_TEST_BATCH = "minecolonies_fabric_miner_port";
    private static final String MINER_SHAFT_TEST_BATCH = "minecolonies_fabric_miner_shaft_port";
    private static final String ENTITY_TEST_BATCH = "minecolonies_fabric_entity_port";
    private static final String BUILDER_TEST_BATCH = "minecolonies_fabric_builder_port";
    private static final String BUILDER_E2E_TEST_BATCH = "minecolonies_fabric_builder_e2e_port";
    private static final String HOUSING_TEST_BATCH = "minecolonies_fabric_housing_port";
    private static final String SLEEP_TEST_BATCH = "minecolonies_fabric_sleep_port";
    private static final String GUARD_TEST_BATCH = "minecolonies_fabric_guard_port";
    private static final String CRUSHER_TEST_BATCH = "minecolonies_fabric_crusher_port";
    private static final String STONEMASON_TEST_BATCH = "minecolonies_fabric_stonemason_port";
    private static final String STONE_SMELTERY_TEST_BATCH = "minecolonies_fabric_stone_smeltery_port";
    private static final String SMELTERY_TEST_BATCH = "minecolonies_fabric_smeltery_port";
    private static final String COOK_TEST_BATCH = "minecolonies_fabric_cook_port";
    private static final String BAKER_TEST_BATCH = "minecolonies_fabric_baker_port";
    private static final String COOK_ASSISTANT_TEST_BATCH = "minecolonies_fabric_cook_assistant_port";

    public MineColoniesGameTests()
    {
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_fabric_remainders")
    public void craftedHutsReturnOneUnmodifiedBuildTool(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final var player = helper.makeMockServerPlayerInLevel();
        final var tool = com.ldtteam.structurize.items.ModItems.buildTool.get();
        int recipes = 0;
        for (final var recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING))
        {
            if (!(recipe instanceof ShapedRecipe shaped) || !"minecolonies".equals(shaped.getId().getNamespace())) continue;
            final var inputs = shaped.getIngredients();
            final var grid = new TransientCraftingContainer(new OpeningDataMenu(0, 0), 3, 3);
            int slot = -1;
            for (int i = 0; i < inputs.size(); ++i)
            {
                final var options = inputs.get(i).getItems();
                if (options.length == 0) continue;
                final int cell = i % shaped.getWidth() + (i / shaped.getWidth()) * 3;
                if (options[0].is(tool)) slot = cell;
                grid.setItem(cell, options[0].copyWithCount(1));
            }
            if (slot < 0) continue;
            ++recipes;
            final ItemStack input = grid.getItem(slot);
            input.getOrCreateTag().putString("fixture", shaped.getId().toString());
            final ItemStack original = input.copy();
            helper.assertTrue(shaped.matches(grid, level), "Cannot craft " + shaped.getId());
            final ItemStack output = shaped.assemble(grid, level.registryAccess());
            final ItemStack leftover = shaped.getRemainingItems(grid).get(slot);
            helper.assertTrue(!output.isEmpty() && leftover != input && leftover.getTag() != input.getTag()
              && ItemStack.matches(leftover, original) && ItemStack.matches(input, original), "Bad tool remainder for " + shaped.getId());
            new ResultSlot(player, grid, new ResultContainer(), 0, 0, 0).onTake(player, output);
            helper.assertTrue(ItemStack.matches(grid.getItem(slot), original) && player.getInventory().countItem(tool) == 0,
              "Crafting dropped or duplicated the tool for " + shaped.getId());
        }
        helper.assertTrue(recipes == 63, "Unexpected number of build tool recipes: " + recipes);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void coreRegistriesAreAvailable(final GameTestHelper helper)
    {
        helper.assertTrue(ModBlocks.blockHutTownHall != null, "Town Hall block was not initialized");
        helper.assertTrue(IColonyManager.getInstance() != null, "Colony manager API is unavailable");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void citizenAITickOffsetsAreStableAndDistributed(final GameTestHelper helper)
    {
        final long firstCitizenSeed = (17L << 32) | 42L;
        final int[] firstSchedule = getInitialAITicks(firstCitizenSeed);
        final int[] repeatedSchedule = getInitialAITicks(firstCitizenSeed);
        final int[] secondCitizenSchedule = getInitialAITicks((17L << 32) | 43L);

        helper.assertTrue(Arrays.equals(firstSchedule, repeatedSchedule),
          "The same citizen identity did not produce a repeatable AI transition schedule");
        helper.assertTrue(!Arrays.equals(firstSchedule, secondCitizenSchedule),
          "Different citizen identities received the same initial AI transition schedule");

        int distinctPhases = 0;
        for (int i = 0; i < firstSchedule.length; i++)
        {
            boolean seenEarlier = false;
            for (int j = 0; j < i; j++)
            {
                if (firstSchedule[i] == firstSchedule[j])
                {
                    seenEarlier = true;
                    break;
                }
            }
            if (!seenEarlier)
            {
                distinctPhases++;
            }
        }
        helper.assertTrue(distinctPhases >= 3,
          "Transitions from one citizen were not spread across multiple update ticks");

        final int[] longRateSchedule = getInitialAITicks(firstCitizenSeed, 100, 64, 100);
        for (final int firstRunTick : longRateSchedule)
        {
            helper.assertTrue(firstRunTick > 0 && firstRunTick <= TickRateConstants.MAX_TICKRATE_VARIANT,
              "A long-rate transition exceeded the legacy initial jitter bound: " + firstRunTick);
        }
        helper.succeed();
    }

    private static int[] getInitialAITicks(final long seed)
    {
        return getInitialAITicks(seed, 20, 8, 20);
    }

    private static int[] getInitialAITicks(
      final long seed,
      final int transitionRate,
      final int transitionCount,
      final int simulationTicks)
    {
        final TickRateStateMachine<IAIState> stateMachine = new TickRateStateMachine<>(AIWorkerState.IDLE, ignored -> {});
        stateMachine.setInitialTickOffsetSeed(seed);
        final int[] firstRunTicks = new int[transitionCount];
        Arrays.fill(firstRunTicks, -1);
        final int[] currentTick = {0};
        for (int i = 0; i < firstRunTicks.length; i++)
        {
            final int transitionIndex = i;
            stateMachine.addTransition(new TickingTransition<>(AIWorkerState.IDLE, () ->
            {
                if (firstRunTicks[transitionIndex] == -1)
                {
                    firstRunTicks[transitionIndex] = currentTick[0];
                }
                return false;
            }, () -> null, transitionRate));
        }

        for (int tick = 1; tick <= simulationTicks; tick++)
        {
            currentTick[0] = tick;
            stateMachine.tick();
        }
        return firstRunTicks;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void deliverymanRouteScoreBalancesPriorityDistanceAndBatching(final GameTestHelper helper)
    {
        final double nearNormalPriority = JobDeliveryman.getPriorityWeightedRouteScore(15, 10, 1);
        final double fartherUrgent = JobDeliveryman.getPriorityWeightedRouteScore(18, 15, 1);
        final double fartherNormalPriority = JobDeliveryman.getPriorityWeightedRouteScore(18, 10, 1);
        final double singleDelivery = JobDeliveryman.getPriorityWeightedRouteScore(30, 10, 1);
        final double groupedDeliveries = JobDeliveryman.getPriorityWeightedRouteScore(30, 10, 4);

        helper.assertTrue(fartherUrgent < nearNormalPriority,
          "A small route detour should be allowed for the higher-priority request");
        helper.assertTrue(nearNormalPriority < fartherNormalPriority,
          "A nearer request should score better when priorities match");
        helper.assertTrue(groupedDeliveries < singleDelivery,
          "A destination serving multiple requests should score better than an isolated request");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void placingBlocksKeepsUnrelatedMobNavigationActive(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos target = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
        final int[] requests = {0};
        final Cow cow = new Cow(EntityType.COW, level)
        {
            @Override
            protected PathNavigation createNavigation(final Level world)
            {
                return new GroundPathNavigation(this, world)
                {
                    @Override
                    public boolean shouldRecomputePath(final BlockPos changed)
                    {
                        return target.equals(changed);
                    }

                    @Override
                    public void recomputePath()
                    {
                        ++requests[0];
                    }
                };
            }
        };
        cow.moveTo(target.getX() + 2.5, target.getY(), target.getZ() + 0.5);
        helper.assertTrue(level.addFreshEntity(cow), "Could not add a navigation observer");
        try
        {
            helper.assertTrue(WorldUtil.setBlockState(level, target, Blocks.STONE.defaultBlockState(), 2)
              && requests[0] == 1, "A collision change bypassed another mob's path update");
            helper.assertTrue(WorldUtil.setBlockState(level, target, Blocks.DIRT.defaultBlockState())
              && requests[0] == 1, "Changing only the material recomputed an unaffected path");
            helper.assertTrue(WorldUtil.removeBlock(level, target, false) && requests[0] == 2,
              "Block removal lost the navigation observer");
        }
        finally
        {
            cow.discard();
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void placingStructureBlockWithUpdateFlagDoesNotCrash(final GameTestHelper helper)
    {
        final BlockPos position = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.assertTrue(WorldUtil.setBlockState(helper.getLevel(), position, Blocks.STONE.defaultBlockState(), 2),
          "Structure block placement with neighbor updates failed");
        helper.assertTrue(helper.getLevel().getBlockState(position).is(Blocks.STONE),
          "Structure block placement did not update the target state");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = ENTITY_TEST_BATCH, timeoutTicks = 200)
    public void customEntityTypesInstantiateAndReload(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        int customEntityCount = 0;

        for (final EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE)
        {
            final ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
            if (!Constants.MOD_ID.equals(id.getNamespace()))
            {
                continue;
            }

            final Entity entity = entityType.create(level);
            helper.assertTrue(entity != null, "Could not instantiate custom entity type " + id);
            helper.assertTrue(entityType.clientTrackingRange() * 16 == Constants.ENTITY_TRACKING_RANGE, "Tracking units changed for " + id);
            final boolean slowUpdate = switch (id.getPath())
            {
                case "fishhook", "firearrow", "mcnormalarrow", "druidpotion", "spear" -> true;
                default -> false;
            };
            helper.assertTrue(entityType.updateInterval() == (slowUpdate ? Constants.ENTITY_UPDATE_FREQUENCY_FISHHOOK : Constants.ENTITY_UPDATE_FREQUENCY)
                && entityType.canSerialize() && entityType.canSummon(), "Unexpected persistence or update policy for " + id);
            entity.setPos(helper.absolutePos(new BlockPos(1 + customEntityCount, 1, 1)).getCenter());

            final CompoundTag serialized = entity.saveWithoutId(new CompoundTag());
            helper.assertTrue(serialized.contains("Pos"), "Custom entity did not serialize its position: " + id);
            helper.assertTrue(entity.getType() == entityType, "Entity type mismatch after construction: " + id);
            final Entity reloaded = entityType.create(level);
            helper.assertTrue(reloaded != null, "Could not create NBT reload instance for " + id);
            reloaded.load(serialized);
            if (entity instanceof CustomArrowEntity || entity instanceof SpearEntity)
            {
                helper.assertTrue(reloaded.isRemoved(),
                  "Non-persistent projectile did not discard during NBT reload: " + id);
            }
            else
            {
                helper.assertTrue(reloaded.blockPosition().equals(entity.blockPosition()),
                  "Custom entity changed position during NBT reload: " + id);
            }
            entity.discard();
            reloaded.discard();
            customEntityCount++;
        }

        helper.assertTrue(customEntityCount == 25,
          "Expected 25 MineColonies entity types, found " + customEntityCount);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void structurizePreviewPacketIsDedicatedServerSafe(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery interrupted");
        final FriendlyByteBuf payload = new FriendlyByteBuf(Unpooled.buffer());
        final FriendlyByteBuf forwarded = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            final BlockPos position = helper.absolutePos(new BlockPos(2, 1, 2));
            payload.writeBlockPos(position);
            payload.writeUtf(Constants.DEFAULT_STYLE);
            payload.writeUtf("fundamentals/townhall1.blueprint");
            payload.writeInt(Rotation.CLOCKWISE_90.ordinal());
            payload.writeInt(Mirror.FRONT_BACK.ordinal());
            // This exact constructor crashed on dedicated servers when the
            // preview class retained methods referring to ClientLevel.
            final var key = new com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData(
              new FriendlyByteBuf(payload.duplicate()));
            helper.assertTrue(key.hasSharedSelection() && !key.hasBlueprintSelection(),
              "Server preview decoding submitted a local file read for a move packet");
            final var message = new com.ldtteam.structurize.network.messages.SyncPreviewCacheToServer(payload);
            helper.assertTrue(!payload.isReadable(), "Preview decoder left unread data");
            message.toBytes(forwarded);
            helper.assertTrue(position.equals(forwarded.readBlockPos()), "Preview position changed");
            helper.assertTrue(Constants.DEFAULT_STYLE.equals(forwarded.readUtf()), "Preview pack changed");
            helper.assertTrue("fundamentals/townhall1.blueprint".equals(forwarded.readUtf()), "Preview path changed");
            helper.assertTrue(forwarded.readInt() == Rotation.CLOCKWISE_90.ordinal(), "Preview rotation changed");
            helper.assertTrue(forwarded.readInt() == Mirror.FRONT_BACK.ordinal(), "Preview mirror changed");
            message.onExecute(new com.ldtteam.structurize.network.NetworkEvent.Context(
              helper.makeMockServerPlayerInLevel(), com.ldtteam.structurize.network.LogicalSide.CLIENT), true);
            helper.succeed();
        }
        finally
        {
            payload.release();
            forwarded.release();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 100)
    public void previewReflectionSurvivesSingleBitBuildingStorage(final GameTestHelper helper)
    {
        final BlockPos offset = new BlockPos(3, 1, -7);
        for (final Rotation rotation : Rotation.values())
        {
            for (final Mirror mirror : Mirror.values())
            {
                final var placed = com.ldtteam.structurize.util.PlacementSettings.forPlacement(mirror, rotation);
                helper.assertTrue(placed.mirror == (mirror == Mirror.NONE ? Mirror.NONE : Mirror.FRONT_BACK),
                  "The saved mirror bit cannot represent this placement");
                final BlockPos preview = Blueprint.transformedBlockPos(offset, mirror, rotation);
                final BlockPos actual = Blueprint.transformedBlockPos(offset, placed.mirror, placed.rotation);
                helper.assertTrue(preview.equals(actual), "Footprint mismatch for " + rotation + "/" + mirror);
                for (final Direction facing : Direction.Plane.HORIZONTAL)
                {
                    final BlockState state = Blocks.FURNACE.defaultBlockState().setValue(
                      net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, facing);
                    helper.assertTrue(state.mirror(mirror).rotate(rotation) == state.mirror(placed.mirror).rotate(placed.rotation),
                      "Facing changed after storing " + rotation + "/" + mirror + "/" + facing);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 100)
    public void supplyStylesIncludeNetherAndRejectUnrelatedPlans(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Supply pack discovery interrupted");
        final var camp = SupplyBlueprint.resolve(null, "supplycamp");
        final var ship = SupplyBlueprint.resolve(null, "supplyship");
        final var lava = SupplyBlueprint.resolve(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE), "nethership");
        helper.assertTrue(camp != null && SupplyBlueprint.requiredItem(camp.path()) == ModItems.supplyCamp,
          "No default supply camp");
        helper.assertTrue(ship != null && SupplyBlueprint.requiredItem(ship.path()) == ModItems.supplyChest,
          "No default supply ship");
        helper.assertTrue(lava != null && SupplyBlueprint.requiredItem(lava.path()) == ModItems.supplyChest
          && StructurePacks.getBlueprint(lava.pack().getName(), lava.path()) != null,
          "Missing Nether supply ship or required deployer");
        helper.assertTrue(SupplyBlueprint.requiredItem("decorations\\supplies\\nethership.blueprint") == ModItems.supplyChest,
          "A pack-provided Nether ship did not require the ship deployer");
        helper.assertTrue(SupplyBlueprint.requiredItem("other/supplycamp.blueprint") == null,
          "An unrelated folder was accepted for supply placement");
        final var player = helper.makeMockServerPlayerInLevel();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 4));
        final String path = "fundamentals/builder1.blueprint";
        final Blueprint unrelated = StructurePacks.getBlueprint(Constants.DEFAULT_STYLE, path);
        helper.assertTrue(unrelated != null, "Missing control blueprint");
        new SuppliesHandler().handle(unrelated, Constants.DEFAULT_STYLE, path, false, helper.getLevel(), player,
          helper.absolutePos(new BlockPos(1, 1, 1)), new com.ldtteam.structurize.util.PlacementSettings());
        helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND)
          && player.getInventory().getItem(0).getCount() == 4, "Unexpected plan consumed an unrelated stack");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void domumPlacementPreservesBlueprintOrientation(final GameTestHelper helper)
    {
        final var roof = BuiltInRegistries.BLOCK.get(new ResourceLocation("domum_ornamentum", "shingle"));
        helper.assertTrue(roof instanceof com.ldtteam.domumornamentum.block.decorative.ShingleBlock,
          "Shingle block is not registered");
        final var handler = new com.minecolonies.coremod.placementhandlers.DoBlockPlacementHandler();
        int index = 0;
        for (final Rotation rotation : Rotation.values())
        {
            for (final Mirror mirror : Mirror.values())
            {
                for (final Direction facing : Direction.Plane.HORIZONTAL)
                {
                    final BlockState expected = roof.defaultBlockState()
                      .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, facing)
                      .mirror(mirror).rotate(rotation);
                    final BlockPos pos = helper.absolutePos(new BlockPos(2 + (index % 4) * 3, 2, 2 + (index / 4) * 3));
                    final var entity = new com.ldtteam.domumornamentum.entity.block.MateriallyTexturedBlockEntity(pos, expected);
                    handler.handle(helper.getLevel(), pos, expected, entity.saveWithFullMetadata(), false, pos,
                      new com.ldtteam.structurize.util.PlacementSettings(mirror, rotation));
                    helper.assertTrue(helper.getLevel().getBlockState(pos).equals(expected),
                      "DO placement rotated an already transformed blueprint state: " + rotation + "/" + mirror
                        + ", expected " + expected + ", actual " + helper.getLevel().getBlockState(pos));
                    helper.assertTrue(helper.getLevel().getBlockEntity(pos) instanceof
                      com.ldtteam.domumornamentum.entity.block.MateriallyTexturedBlockEntity,
                      "DO placement lost its material block entity");
                    index++;
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void eventBusHonorsPriorityAndInheritedListeners(final GameTestHelper helper)
    {
        final StringBuilder invocationOrder = new StringBuilder();
        final PriorityProbe probe = new PriorityProbe(invocationOrder);
        MinecraftForge.EVENT_BUS.register(probe);
        try
        {
            helper.assertTrue(!MinecraftForge.EVENT_BUS.post(new PriorityProbeEvent()),
              "Priority probe event was unexpectedly canceled");
            helper.assertTrue("highest|inherited-high|normal|low|lowest".contentEquals(invocationOrder),
              "Unexpected event listener order: " + invocationOrder);
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(probe);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void dimensionTravelHooksPostAndHonorCancellation(final GameTestHelper helper)
    {
        final ServerLevel source = helper.getLevel();
        final ServerLevel destination = source.getServer().getLevel(
          source.dimension() == Level.OVERWORLD ? Level.NETHER : Level.OVERWORLD);
        helper.assertTrue(destination != null && destination != source,
          "Dimension-travel fixture could not resolve a second server world");

        final AtomicReference<Entity> expectedEntity = new AtomicReference<>();
        final AtomicReference<EntityTravelToDimensionEvent> observedEvent = new AtomicReference<>();
        final AtomicInteger observedEventCount = new AtomicInteger();
        final Object cancellationProbe = new Object()
        {
            @SubscribeEvent(priority = EventPriority.HIGHEST)
            public void cancelExpectedTravel(final EntityTravelToDimensionEvent event)
            {
                if (event.getEntity() == expectedEntity.get())
                {
                    observedEvent.set(event);
                    observedEventCount.incrementAndGet();
                    event.setCanceled(true);
                }
            }
        };
        MinecraftForge.EVENT_BUS.register(cancellationProbe);
        try
        {
            final Entity pig = EntityType.PIG.create(source);
            helper.assertTrue(pig != null, "Dimension-travel fixture could not create a pig");
            pig.setPos(helper.absolutePos(new BlockPos(2, 1, 2)).getCenter());
            expectedEntity.set(pig);
            observedEventCount.set(0);
            final Entity entityResult = pig.changeDimension(destination);
            final EntityTravelToDimensionEvent entityEvent = observedEvent.getAndSet(null);
            helper.assertTrue(observedEventCount.get() == 1 && entityEvent != null && entityEvent.getEntity() == pig
                  && entityEvent.getDimension() == destination.dimension(),
              "Entity#changeDimension did not post exactly one pre-travel event with its destination");
            helper.assertTrue(entityResult == null && pig.level() == source && !pig.isRemoved(),
              "Canceled non-player dimension travel still changed the entity");

            final ServerPlayer player = helper.makeMockServerPlayerInLevel();
            expectedEntity.set(player);
            observedEventCount.set(0);
            final Entity playerResult = player.changeDimension(destination);
            final EntityTravelToDimensionEvent playerEvent = observedEvent.getAndSet(null);
            helper.assertTrue(observedEventCount.get() == 1 && playerEvent != null && playerEvent.getEntity() == player
                  && playerEvent.getDimension() == destination.dimension(),
              "ServerPlayer#changeDimension did not post exactly one pre-travel event");
            helper.assertTrue(playerResult == null && player.level() == source,
              "Canceled ServerPlayer#changeDimension still changed the player's world");

            expectedEntity.set(player);
            observedEventCount.set(0);
            final boolean teleportResult = player.teleportTo(destination, 8.5, 80.0, 8.5,
              Set.of(), player.getYRot(), player.getXRot());
            final EntityTravelToDimensionEvent teleportEvent = observedEvent.getAndSet(null);
            helper.assertTrue(observedEventCount.get() == 1 && teleportEvent != null && teleportEvent.getEntity() == player
                  && teleportEvent.getDimension() == destination.dimension(),
              "Cross-dimension ServerPlayer#teleportTo did not post exactly one pre-travel event");
            helper.assertTrue(!teleportResult && player.level() == source,
              "Canceled cross-dimension ServerPlayer#teleportTo still changed the player's world");
            pig.discard();
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(cancellationProbe);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void researchDatapackBuildsUsableGlobalTree(final GameTestHelper helper)
    {
        final IGlobalResearchTree tree = IGlobalResearchTree.getInstance();
        final ResourceLocation civilian = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation combat = new ResourceLocation(Constants.MOD_ID, "combat");
        final ResourceLocation technology = new ResourceLocation(Constants.MOD_ID, "technology");
        final ResourceLocation unlockable = new ResourceLocation(Constants.MOD_ID, "unlockable");

        helper.assertTrue(tree.getBranches().contains(civilian), "Civilian research branch was not loaded");
        helper.assertTrue(tree.getBranches().contains(combat), "Combat research branch was not loaded");
        helper.assertTrue(tree.getBranches().contains(technology), "Technology research branch was not loaded");
        helper.assertTrue(tree.getBranches().contains(unlockable), "Unlockable research branch was not loaded");
        helper.assertTrue(tree.getBranchData(civilian) != null, "Civilian branch metadata was not loaded");
        helper.assertTrue(tree.hasResearch(civilian, new ResourceLocation(Constants.MOD_ID, "civilian/academic")),
          "Civilian research entries were not parsed");
        helper.assertTrue(tree.hasResearch(combat, new ResourceLocation(Constants.MOD_ID, "combat/accuracy")),
          "Combat research entries were not parsed");
        helper.assertTrue(tree.hasResearch(technology, new ResourceLocation(Constants.MOD_ID, "technology/woodwork")),
          "Technology research entries were not parsed");
        helper.assertTrue(tree.hasResearch(unlockable, new ResourceLocation(Constants.MOD_ID, "unlockable/diamondmesh")),
          "Unlockable research entries were not parsed");
        helper.assertTrue(tree.hasResearchEffect(ResearchConstants.CITIZEN_CAP),
          "Default citizen-cap research effect was not registered");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void researchSelectionConsumesCostAndCompletes(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final Player player = makeNonCreativeResearchPlayer(level, townHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(!player.isCreative(), "Research fixture player unexpectedly remained creative");
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Research GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Research fixture colony was not created");

        final IGlobalResearchTree tree = IGlobalResearchTree.getInstance();
        final ResourceLocation branch = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation researchId = new ResourceLocation(Constants.MOD_ID, "civilian/ambition");
        final IGlobalResearch research = tree.getResearch(branch, researchId);
        helper.assertTrue(research != null, "Research fixture entry was not loaded");
        helper.assertTrue(research.canResearch(1, colony.getResearchManager().getResearchTree()),
          "Level-one research was not eligible for a fresh colony");
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1,
          "Research fixture did not start with exactly one diamond");

        colony.getResearchManager().getResearchTree().attemptBeginResearch(player, colony, research);
        final ILocalResearch localResearch = colony.getResearchManager().getResearchTree().getResearch(branch, researchId);
        helper.assertTrue(localResearch != null, "Research selection did not create local research state");
        helper.assertTrue(localResearch.getState() == ResearchState.IN_PROGRESS,
          "Selected research did not enter the in-progress state");
        helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0,
          "Research selection did not consume its diamond cost");
        helper.assertTrue(colony.getResearchManager().getResearchTree().getResearchInProgress().size() == 1,
          "Selected research was not registered as in progress");

        final int requiredProgress = tree.getBranchData(branch).getBaseTime(research.getDepth());
        helper.assertTrue(requiredProgress > 0, "Research branch returned an invalid progress requirement");
        for (int progress = 0; progress < requiredProgress; progress++)
        {
            final boolean completed = localResearch.research(
              colony.getResearchManager().getResearchEffects(), colony.getResearchManager().getResearchTree());
            helper.assertTrue(completed == (progress + 1 == requiredProgress),
              "Research completion signal did not match its configured progress requirement");
        }

        helper.assertTrue(localResearch.getState() == ResearchState.FINISHED,
          "Research did not reach the finished state");
        helper.assertTrue(colony.getResearchManager().getResearchTree().getResearchInProgress().isEmpty(),
          "Finished research remained in the in-progress list");
        helper.assertTrue(colony.getResearchManager().getResearchTree().hasCompletedResearch(researchId),
          "Finished research was not recorded as completed");
        helper.assertTrue(colony.getResearchManager().getResearchEffects().getEffectStrength(
          new ResourceLocation(Constants.MOD_ID, "effects/blockhutmysticalsite")) > 0,
          "Finished research did not apply its configured effect");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void universityWorkerTickCompletesResearch(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeUniversity = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos universityPos = helper.absolutePos(relativeUniversity);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeUniversity, ModBlocks.blockHutUniversity);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric University GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "University fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "University fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding registeredTownHall = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(registeredTownHall != null && colony.hasTownHall(),
          "University fixture Town Hall was not registered");

        final BlockEntity blockEntity = level.getBlockEntity(universityPos);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "University fixture did not create a colony-building block entity");
        final TileEntityColonyBuilding universityHut = (TileEntityColonyBuilding) blockEntity;
        universityHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        universityHut.setBlueprintPath("education/university2.blueprint");
        universityHut.setSchematicName("university2");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(universityHut, level);
        helper.assertTrue(registered instanceof BuildingUniversity,
          "University hut registered the wrong building implementation: " + registered);
        final BuildingUniversity university = (BuildingUniversity) registered;
        helper.assertTrue(university.getBuildingLevel() >= 2,
          "University fixture did not resolve its level-two blueprint");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, universityPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "University fixture could not create a live researcher citizen");
        final WorkerBuildingModule researcherModule = university.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.researcher.get());
        helper.assertTrue(researcherModule != null, "University researcher module was not registered");
        helper.assertTrue(researcherModule.assignCitizen(citizen),
          "University researcher module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobResearch,
          "University assignment did not create the researcher job");
        final ICitizenData secondResearcher = colony.getCitizenManager().spawnOrCreateCitizen(null, level, universityPos.above(2));
        helper.assertTrue(secondResearcher != null && secondResearcher.getEntity().isPresent(),
          "University fixture could not create its second live researcher");
        helper.assertTrue(researcherModule.assignCitizen(secondResearcher),
          "Level-two University researcher module rejected its second citizen");
        helper.assertTrue(secondResearcher.getJob() instanceof JobResearch,
          "Second University assignment did not create the researcher job");
        final int researcherCount = researcherModule.getAssignedCitizen().size();
        helper.assertTrue(researcherCount == 2,
          "Level-two University did not retain both assigned researchers: " + researcherCount);

        final Player player = makeNonCreativeResearchPlayer(level, townHall);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        final IGlobalResearchTree tree = IGlobalResearchTree.getInstance();
        final ResourceLocation branch = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation researchId = new ResourceLocation(Constants.MOD_ID, "civilian/ambition");
        final IGlobalResearch research = tree.getResearch(branch, researchId);
        helper.assertTrue(research != null && research.canResearch(1, colony.getResearchManager().getResearchTree()),
          "University research fixture was not eligible to start");
        colony.getResearchManager().getResearchTree().attemptBeginResearch(player, colony, research);
        final ResourceLocation parallelResearchId = new ResourceLocation(Constants.MOD_ID, "civilian/stamina");
        final IGlobalResearch parallelResearch = tree.getResearch(branch, parallelResearchId);
        helper.assertTrue(parallelResearch != null
            && parallelResearch.canResearch(1, colony.getResearchManager().getResearchTree()),
          "University fixture's second root research was not eligible to start in parallel");
        player.getInventory().setItem(1, new ItemStack(Items.CARROT));
        colony.getResearchManager().getResearchTree().attemptBeginResearch(player, colony, parallelResearch);

        final ILocalResearch localResearch = colony.getResearchManager().getResearchTree().getResearch(branch, researchId);
        helper.assertTrue(localResearch != null && localResearch.getState() == ResearchState.IN_PROGRESS,
          "University research fixture did not enter the in-progress state");
        final ILocalResearch localParallelResearch = colony.getResearchManager().getResearchTree()
          .getResearch(branch, parallelResearchId);
        helper.assertTrue(localParallelResearch != null && localParallelResearch.getState() == ResearchState.IN_PROGRESS,
          "University fixture did not retain both parallel root researches");
        final int requiredProgress = tree.getBranchData(branch).getBaseTime(research.getDepth());
        final int parallelRequiredProgress = tree.getBranchData(branch).getBaseTime(parallelResearch.getDepth());
        helper.assertTrue(requiredProgress > 1 && requiredProgress == parallelRequiredProgress,
          "University parallel-research fixture did not resolve matching multi-tick requirements");
        for (int progress = 0; progress < requiredProgress; progress++)
        {
            university.onColonyTick(colony);
            final int expectedProgress = progress + 1;
            helper.assertTrue(localResearch.getProgress() == expectedProgress
                || localResearch.getState() == ResearchState.FINISHED,
              "University tick did not advance its first parallel research: expected=" + expectedProgress
                + "; actual=" + localResearch.getProgress());
            helper.assertTrue(localParallelResearch.getProgress() == expectedProgress
                || localParallelResearch.getState() == ResearchState.FINISHED,
              "University tick did not advance its second parallel research: expected=" + expectedProgress
                + "; actual=" + localParallelResearch.getProgress());
        }
        helper.assertTrue(localResearch.getState() == ResearchState.FINISHED,
          "University worker tick did not complete the first parallel research");
        helper.assertTrue(localParallelResearch.getState() == ResearchState.FINISHED,
          "University worker tick did not complete the second parallel research");
        helper.assertTrue(colony.getResearchManager().getResearchTree().getResearchInProgress().isEmpty(),
          "University worker tick left a completed parallel research in progress");
        helper.assertTrue(colony.getResearchManager().getResearchTree().hasCompletedResearch(researchId),
          "University worker tick did not record the first completed research");
        helper.assertTrue(colony.getResearchManager().getResearchTree().hasCompletedResearch(parallelResearchId),
          "University worker tick did not record the second completed research");
        helper.assertTrue(colony.getResearchManager().getResearchEffects().getEffectStrength(
          new ResourceLocation(Constants.MOD_ID, "effects/blockhutmysticalsite")) > 0,
          "University worker tick did not apply the research effect");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = RESEARCHER_LONG_RANGE_TEST_BATCH, timeoutTicks = 1500)
    public void researcherAIStudiesAtLongRangeRegisteredBookshelf(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeUniversity = new BlockPos(10, 1, 2);
        final BlockPos relativeBookshelf = new BlockPos(13, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos universityPos = helper.absolutePos(relativeUniversity);
        final BlockPos bookshelfPos = helper.absolutePos(relativeBookshelf);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeUniversity, ModBlocks.blockHutUniversity);
        helper.setBlock(relativeBookshelf, Blocks.BOOKSHELF);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Researcher AI GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Researcher AI fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Researcher AI fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Researcher AI fixture Town Hall was not registered");

        final BlockEntity universityEntity = level.getBlockEntity(universityPos);
        helper.assertTrue(universityEntity instanceof TileEntityColonyBuilding,
          "Researcher AI fixture did not create a University block entity");
        final TileEntityColonyBuilding universityHut = (TileEntityColonyBuilding) universityEntity;
        universityHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        universityHut.setBlueprintPath("education/university1.blueprint");
        universityHut.setSchematicName("university1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(universityHut, level);
        helper.assertTrue(registered instanceof BuildingUniversity,
          "Researcher AI fixture registered the wrong University implementation: " + registered);
        final BuildingUniversity university = (BuildingUniversity) registered;
        helper.assertTrue(university.getBuildingLevel() >= 1,
          "Researcher AI fixture did not resolve its level-one blueprint");
        university.registerBlockPosition(Blocks.BOOKSHELF, bookshelfPos, level);
        helper.assertTrue(bookshelfPos.equals(university.getRandomBookShelf()),
          "Researcher AI fixture did not retain its registered bookshelf");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, universityPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Researcher AI fixture could not create a live researcher citizen");
        final WorkerBuildingModule researcherModule = university.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.researcher.get());
        helper.assertTrue(researcherModule != null, "Researcher AI module was not registered");
        helper.assertTrue(researcherModule.assignCitizen(citizen),
          "Researcher AI module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobResearch,
          "Researcher AI assignment did not create the researcher job");

        final Player player = makeNonCreativeResearchPlayer(level, townHall);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        final IGlobalResearchTree tree = IGlobalResearchTree.getInstance();
        final ResourceLocation branch = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation researchId = new ResourceLocation(Constants.MOD_ID, "civilian/ambition");
        final IGlobalResearch research = tree.getResearch(branch, researchId);
        helper.assertTrue(research != null && research.canResearch(1, colony.getResearchManager().getResearchTree()),
          "Researcher AI fixture was not eligible to start research");
        colony.getResearchManager().getResearchTree().attemptBeginResearch(player, colony, research);

        final ILocalResearch localResearch = colony.getResearchManager().getResearchTree().getResearch(branch, researchId);
        helper.assertTrue(localResearch != null && localResearch.getState() == ResearchState.IN_PROGRESS,
          "Researcher AI fixture did not enter the in-progress state");
        final AbstractEntityCitizen researcherCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final JobResearch job = citizen.getJob(JobResearch.class);
        final EntityAIWorkResearcher researcherAI = job.getWorkerAI();
        helper.assertTrue(researcherAI != null, "Researcher assignment did not create the worker AI");
        final int knowledgeLevel = 5;
        final int manaLevel = 10;
        // Fix the skills so this fixture checks the offline-mana formula rather than random citizen defaults.
        citizen.getCitizenSkillHandler().incrementLevel(Skill.Knowledge,
          knowledgeLevel - citizen.getCitizenSkillHandler().getLevel(Skill.Knowledge));
        citizen.getCitizenSkillHandler().incrementLevel(Skill.Mana,
          manaLevel - citizen.getCitizenSkillHandler().getLevel(Skill.Mana));
        final int tickratesPerSecond = TickRateConstants.MAX_TICKRATE / Constants.TICKS_SECOND;
        final int manaBeforeOfflineProcessing = job.getCurrentMana();
        job.processOfflineTime(10000L);
        final long expectedKnowledgeScaledMana = Math.min(
          10000L / 100L * knowledgeLevel + (long) manaBeforeOfflineProcessing * tickratesPerSecond,
          (4L * 60L * 60L / 100L) * manaLevel) / tickratesPerSecond;
        helper.assertTrue(job.getCurrentMana() == expectedKnowledgeScaledMana,
          "Researcher offline mana did not scale with Knowledge: expected=" + expectedKnowledgeScaledMana
            + "; actual=" + job.getCurrentMana() + "; knowledge=" + knowledgeLevel);

        final int manaBeforeCapCheck = job.getCurrentMana();
        job.processOfflineTime(1000000L);
        final long expectedManaCap = Math.min(
          1000000L / 100L * knowledgeLevel + (long) manaBeforeCapCheck * tickratesPerSecond,
          (4L * 60L * 60L / 100L) * manaLevel) / tickratesPerSecond;
        helper.assertTrue(job.getCurrentMana() == expectedManaCap,
          "Researcher offline mana exceeded its Mana-skill storage cap: expected=" + expectedManaCap
            + "; actual=" + job.getCurrentMana() + "; mana=" + manaLevel);
        helper.assertTrue(job.getCurrentMana() > 0, "Researcher fixture could not accumulate study mana");
        final int manaBefore = job.getCurrentMana();
        final int progressBefore = localResearch.getProgress();

        for (int x = 17; x <= 48; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        researcherCitizen.setPos(bookshelfPos.getX() + 24.0D, bookshelfPos.getY(), bookshelfPos.getZ() + 0.5D);
        researcherAI.resetAI();
        researcherAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.STUDY));

        final int startingX = researcherCitizen.blockPosition().getX();
        helper.assertTrue(researcherCitizen.blockPosition().distSqr(bookshelfPos) > 400,
          "Researcher AI fixture did not cross the long-range proxy navigation threshold");
        final int[] researcherTicks = {0};
        helper.onEachTick(() ->
        {
            researcherTicks[0]++;
            if (job.getCurrentMana() < manaBefore)
            {
                final boolean researchAdvanced = localResearch.getProgress() > progressBefore
                  || localResearch.getState() == ResearchState.FINISHED;
                final BlockPos researcherPos = researcherCitizen.blockPosition();
                final boolean movedTowardBookshelf = researcherPos.getX() < startingX;
                final boolean reachedBookshelf = researcherPos.distSqr(bookshelfPos) <= 25;
                clearResearcherLongRangeCorridor(helper);
                helper.assertTrue(researchAdvanced,
                  "Researcher AI consumed mana without advancing research: state=" + researcherAI.getState()
                    + "; progress=" + localResearch.getProgress()
                    + "; citizen=" + researcherPos);
                helper.assertTrue(movedTowardBookshelf,
                  "Researcher AI consumed mana without traveling toward the distant bookshelf: startX=" + startingX
                    + "; citizen=" + researcherPos);
                helper.assertTrue(reachedBookshelf,
                  "Researcher AI consumed mana outside the registered bookshelf range: bookshelf="
                    + bookshelfPos + "; citizen=" + researcherPos);
                helper.succeed();
            }
            else if (researcherTicks[0] >= 1400)
            {
                final String failure = "Researcher AI did not study at the registered bookshelf: state="
                  + researcherAI.getState()
                  + "; mana=" + job.getCurrentMana()
                  + "; progress=" + localResearch.getProgress()
                  + "; target=" + university.getRandomBookShelf()
                  + "; citizen=" + researcherCitizen.blockPosition()
                  + "; navigationDone=" + researcherCitizen.getNavigation().isDone();
                clearResearcherLongRangeCorridor(helper);
                helper.assertTrue(false,
                  failure);
            }
        });
    }

    private static void clearResearcherLongRangeCorridor(final GameTestHelper helper)
    {
        for (int x = 17; x <= 48; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.AIR);
            }
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void createColonyMessageCreatesAndSerializesColony(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        helper.assertTrue(StructurePacks.hasPack(Constants.DEFAULT_STYLE),
          "Default structure pack was not discovered: " + Constants.DEFAULT_STYLE);
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final BlockState state = level.getBlockState(townHall);
        helper.assertTrue(state.getBlock() == ModBlocks.blockHutTownHall,
          "Town Hall block state was not installed: " + state);
        helper.assertTrue(state.hasBlockEntity(), "Town Hall block state does not expose a block entity");
        helper.assertTrue(MinecoloniesTileEntities.BUILDING.get().isValid(state),
          "Colony-building block entity type does not accept the Town Hall state");

        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "Town Hall placement did not create a colony-building block entity");

        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final IColony created = manager.createColony(
          level, townHall, player, "Fabric GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(created != null, "Colony manager did not create a colony");

        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        created.getBuildingManager().addNewBuilding(hut, level);

        final IColony colony = manager.getIColonyByOwner(level, player);
        helper.assertTrue(colony != null, "Created colony was not found by owner");
        helper.assertTrue(manager.getColonyByWorld(colony.getID(), level) == colony,
          "Created colony was not registered in the world manager");
        helper.assertTrue(colony.hasTownHall(), "Created colony has no Town Hall building");
        helper.assertTrue(colony.getBuildingManager().getBuilding(townHall) != null,
          "Town Hall block entity was not attached to the colony building manager");

        final CompoundTag saved = colony.getColonyTag();
        helper.assertTrue(saved != null && saved.contains("id") && saved.contains("name"),
          "Colony did not produce its persisted NBT payload");

        final Colony loaded = Colony.loadColony(saved.copy(), level);
        helper.assertTrue(loaded != null, "Persisted colony NBT could not be loaded");
        helper.assertTrue(loaded.getID() == colony.getID(), "Colony id changed during NBT round-trip");
        helper.assertTrue(loaded.getCenter().equals(colony.getCenter()),
          "Colony center changed during NBT round-trip");
        helper.assertTrue(loaded.getName().equals(colony.getName()),
          "Colony name changed during NBT round-trip");

        final com.minecolonies.fabric.capability.MinecoloniesColonySavedData savedData =
          com.minecolonies.fabric.capability.MinecoloniesColonySavedData.get(level);
        savedData.setDirty();
        final CompoundTag worldSave = savedData.save(new CompoundTag());
        helper.assertTrue(worldSave.getList(NbtTagConstants.TAG_COLONIES, net.minecraft.nbt.Tag.TAG_COMPOUND).size() > 0,
          "Minecraft SavedData did not include the live colony capability");
        final com.minecolonies.coremod.event.capabilityproviders.MinecoloniesWorldColonyManagerCapabilityProvider restoredProvider =
          new com.minecolonies.coremod.event.capabilityproviders.MinecoloniesWorldColonyManagerCapabilityProvider();
        restoredProvider.deserializeNBT(worldSave.copy());
        final com.minecolonies.coremod.colony.IColonyManagerCapability restoredCapability =
          restoredProvider.getCapability(MineColonies.COLONY_MANAGER_CAP, null).resolve().orElse(null);
        helper.assertTrue(restoredCapability != null && restoredCapability.getColony(colony.getID()) != null,
          "SavedData reload did not restore the colony manager entry");
        helper.assertTrue(restoredCapability.getColony(colony.getID()).getName().equals(colony.getName()),
          "SavedData reload reverted the colony to older data");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void builderWorkOrderResolvesBlueprintAndRegisters(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, player, "Fabric Builder GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder fixture colony was not created");

        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "Builder fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony.getBuildingManager().addNewBuilding(hut, level);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final IBuilding building = colony.getBuildingManager().getBuilding(townHall);
        helper.assertTrue(building != null, "Builder fixture Town Hall was not registered");
        final WorkOrderBuilding order = WorkOrderBuilding.create(WorkOrderType.BUILD, building);
        helper.assertTrue(order.getStructurePath().equals("fundamentals/townhall1.blueprint"),
          "Builder order selected the wrong blueprint path: " + order.getStructurePath());
        final Blueprint blueprint = StructurePacks.getBlueprint(order.getStructurePack(), order.getStructurePath());
        helper.assertTrue(blueprint != null,
          "Builder order could not resolve its blueprint");

        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "Builder order did not receive a persistent id");
        helper.assertTrue(colony.getWorkManager().getWorkOrder(order.getID()) == order,
          "Builder order was not registered in the colony WorkManager");
        helper.succeed();
    }

    private record AssignedHerder(IColony colony, IBuilding hut, ICitizenData citizen, AbstractEntityCitizen worker) {}

    private AssignedHerder assignHerder(final GameTestHelper helper, final Block type, final String blueprint)
    {
        final AssignedBuilder setup = setupAssignedBuilder(helper);
        final BlockPos pos = helper.absolutePos(new BlockPos(6, 1, 2));
        final ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, type.defaultBlockState());
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(pos);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("agriculture/husbandry/" + blueprint + "1.blueprint");
        hut.setSchematicName(blueprint + "1");
        final IBuilding building = setup.colony().getBuildingManager().addNewBuilding(hut, level);
        helper.assertTrue(building != null && building.getBuildingLevel() == 1, "Invalid herder hut " + blueprint);
        // No blueprint blocks are placed here. Make both sheep stand on the last row of the pen.
        if (type != ModBlocks.blockHutBeekeeper) building.setCorners(pos, pos.offset(2, 2, 1));
        final ICitizenData citizen = setup.citizen();
        setup.builder().getFirstModuleOccurance(WorkerBuildingModule.class).removeCitizen(citizen);
        helper.assertTrue(building.getFirstModuleOccurance(WorkerBuildingModule.class).assignCitizen(citizen), "Could not assign " + blueprint);
        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().orElseThrow();
        worker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); ++slot)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        return new AssignedHerder(setup.colony(), building, citizen, worker);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_apiary", setupTicks = 4, timeoutTicks = 200)
    public void apiarySharesBeesAndConsumesOnlyAllowedFlowers(final GameTestHelper helper)
    {
        final AssignedHerder setup = assignHerder(helper, ModBlocks.blockHutBeekeeper, "apiary");
        final BuildingBeekeeper hut = (BuildingBeekeeper) setup.hut();
        final EntityAIWorkBeekeeper ai = setup.citizen().getJob(JobBeekeeper.class).getWorkerAI();
        final ServerLevel level = helper.getLevel();
        final BlockPos first = hut.getPosition().east();
        final BlockPos second = first.east();
        final BlockPos stale = second.east();
        level.setBlockAndUpdate(first, Blocks.BEEHIVE.defaultBlockState());
        level.setBlockAndUpdate(second, Blocks.BEE_NEST.defaultBlockState());
        level.setBlockAndUpdate(stale, Blocks.CHEST.defaultBlockState());
        final BlockPos.MutableBlockPos cursor = first.mutable();
        hut.addHive(cursor);
        final var snapshot = hut.getHives();
        hut.addHive(cursor.set(second));
        hut.addHive(stale);
        helper.assertTrue(snapshot.size() == 1 && snapshot.contains(first) && hut.getHives() == hut.getHives(), "Hive snapshot changed under iteration");

        final Bee a = helper.spawn(EntityType.BEE, new BlockPos(7, 1, 3));
        final Bee b = helper.spawn(EntityType.BEE, new BlockPos(8, 1, 3));
        final var bees = EntityAIWorkBeekeeper.searchForAnimals(level, hut);
        helper.assertTrue(bees.size() == 2 && bees.contains(a) && bees.contains(b), "Overlapping hives counted a bee more than once");
        final ItemListModule flowers = hut.getModuleMatching(ItemListModule.class, m -> m.getId().equals(BuildingConstants.BUILDING_FLOWER_LIST));
        final ItemStorage option = new ItemStorage(new ItemStack(Items.POPPY));
        flowers.addItem(option);
        final var inventory = setup.worker().getInventoryCitizen();
        inventory.setStackInSlot(0, new ItemStack(Items.DANDELION, 5));
        inventory.setStackInSlot(1, new ItemStack(Items.POPPY));
        inventory.setStackInSlot(2, new ItemStack(Items.POPPY));
        ai.resetAI();
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.DECIDE));
        for (int i = 0; i < 500 && !b.isInLove(); ++i) ai.tick();
        helper.assertTrue(a.isInLove() && b.isInLove(), "Two distinct adults could not be bred in an overlapping apiary, state=" + ai.getState());
        helper.assertTrue(!hut.getHives().contains(stale) && hut.getHives().size() == 2, "A non-hive block entity survived validation");
        helper.assertTrue(inventory.getStackInSlot(0).getCount() == 5 && inventory.getStackInSlot(1).isEmpty() && inventory.getStackInSlot(2).isEmpty()
          && option.getItemStack().getCount() == 1 && setup.worker().getMainHandItem().isEmpty(), "Breeding consumed the wrong flower or mutated the filter");
        hut.getSetting(BuildingBeekeeper.MODE).set(BuildingBeekeeper.HONEY);
        flowers.clearItems();
        inventory.setStackInSlot(1, new ItemStack(Items.GLASS_BOTTLE));
        level.setBlockAndUpdate(first, Blocks.BEEHIVE.defaultBlockState().setValue(BlockStateProperties.LEVEL_HONEY, 5));
        ai.resetAI();
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.DECIDE));
        for (int i = 0; i < 500 && level.getBlockState(first).getValue(BlockStateProperties.LEVEL_HONEY) != 0; ++i) ai.tick();
        helper.assertTrue(level.getBlockState(first).getValue(BlockStateProperties.LEVEL_HONEY) == 0
          && InventoryUtils.getItemCountInItemHandler(inventory, stack -> stack.is(Items.HONEY_BOTTLE)) == 1
          && InventoryUtils.getItemCountInItemHandler(inventory, stack -> stack.is(Items.GLASS_BOTTLE)) == 0,
          "Harvest required breeding flowers or consumed the wrong number of bottles, state=" + ai.getState());
        level.setBlockAndUpdate(first, Blocks.CHEST.defaultBlockState());
        ai.resetAI();
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.BEEKEEPER_HARVEST));
        for (int i = 0; i < 250 && hut.getHives().contains(first); ++i) ai.tick();
        helper.assertTrue(!hut.getHives().contains(first) && hut.getHives().contains(second)
          && level.getBlockState(first).is(Blocks.CHEST), "Worker harvested a replaced hive");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_cowhand", setupTicks = 4, timeoutTicks = 200)
    public void cowhandReservesSpaceBeforeMilkingAndPreservesStewEffects(final GameTestHelper helper)
    {
        final AssignedHerder setup = assignHerder(helper, ModBlocks.blockHutCowboy, "cowhand");
        final ServerLevel level = helper.getLevel();
        final BuildingCowboy hut = (BuildingCowboy) setup.hut();
        final var module = hut.getFirstModuleOccurance(BuildingCowboy.HerdingModule.class);
        final var ai = setup.citizen().getJob(JobCowboy.class).getWorkerAI();
        final var inventory = setup.worker().getInventoryCitizen();
        final MushroomCow cow = helper.spawn(EntityType.MOOSHROOM, new BlockPos(7, 1, 3));
        cow.setVariant(MushroomCow.MushroomType.BROWN);
        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DANDELION));
        helper.assertTrue(cow.mobInteract(player, InteractionHand.MAIN_HAND).consumesAction(), "Mooshroom rejected flower");
        hut.getSetting(BuildingCowboy.STEWING_AMOUNT).setValue(1);
        hut.getSetting(BuildingCowboy.MILKING_AMOUNT).setValue(1);

        // Fill the inventory during a walk, once with two containers and once with one.
        for (int bowls = 2; bowls >= 1; --bowls)
        {
            inventory.setStackInSlot(0, new ItemStack(Items.BOWL, bowls));
            inventory.setStackInSlot(1, ItemStack.EMPTY);
            ai.resetAI();
            final var action = ai.decideWhatToDo();
            helper.assertTrue(action == AIWorkerState.COWBOY_STEW, "Could not select mooshroom, state=" + action);
            ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.COWBOY_STEW));
            for (int i = 0; i < 60 && ai.getState() != AIWorkerState.COWBOY_STEW; ++i) ai.tick();
            helper.assertTrue(ai.getState() == AIWorkerState.COWBOY_STEW, "Stew action did not start");
            for (int i = 1; i < inventory.getSlots(); ++i) inventory.setStackInSlot(i, new ItemStack(Items.STONE, 64));
            for (int i = 0; i < 100 && ai.getState() == AIWorkerState.COWBOY_STEW; ++i) ai.tick();
            helper.assertTrue(ai.getState() == AIWorkerState.INVENTORY_FULL && !inventory.hasSpace(), "Cowhand did not unload a full inventory " + ai.getState());
            if (bowls == 2)
            {
                helper.assertTrue(module.canTryToStew() && inventory.getStackInSlot(0).is(Items.BOWL)
                  && inventory.getStackInSlot(0).getCount() == 2, "Full inventory wasted a bowl or counted a failed stew");
            }
        }
        final ItemStack soup = inventory.getStackInSlot(0);
        helper.assertTrue(soup.is(Items.SUSPICIOUS_STEW) && soup.hasTag() && soup.getTag().contains(SuspiciousStewItem.EFFECTS_TAG)
          && !module.canTryToStew() && setup.worker().getMainHandItem().isEmpty(), "Stew or flower effect was lost " + soup);
        cow.discard();
        helper.spawn(EntityType.COW, new BlockPos(7, 1, 3));
        inventory.setStackInSlot(0, new ItemStack(Items.BUCKET));
        inventory.setStackInSlot(1, ItemStack.EMPTY);
        ai.resetAI();
        helper.assertTrue(ai.decideWhatToDo() == AIWorkerState.COWBOY_MILK, "Could not select dairy cow");
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.COWBOY_MILK));
        for (int i = 0; i < 60 && ai.getState() != AIWorkerState.COWBOY_MILK; ++i) ai.tick();
        inventory.setStackInSlot(1, new ItemStack(Items.STONE, 64));
        for (int i = 0; i < 100 && ai.getState() == AIWorkerState.COWBOY_MILK; ++i) ai.tick();
        helper.assertTrue(!inventory.hasSpace() && inventory.getStackInSlot(0).is(Items.MILK_BUCKET) && !module.canTryToMilk(),
          "Milking did not replace the last empty bucket, state=" + ai.getState());
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_shepherd", setupTicks = 4, timeoutTicks = 200)
    public void shepherdRechecksFoodAndReservesWoolSpace(final GameTestHelper helper)
    {
        final AssignedHerder setup = assignHerder(helper, ModBlocks.blockHutShepherd, "shepherd");
        final var ai = setup.citizen().getJob(JobShepherd.class).getWorkerAI();
        final var inventory = setup.worker().getInventoryCitizen();
        final Sheep first = helper.spawn(EntityType.SHEEP, new BlockPos(7, 1, 3));
        final Sheep second = helper.spawn(EntityType.SHEEP, new BlockPos(8, 1, 3));
        first.setColor(DyeColor.BLUE);
        second.setSheared(true);
        inventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 2));
        ai.resetAI();
        helper.assertTrue(ai.searchForAnimals(animal -> animal instanceof Sheep).size() == 2, "Sheep outside bounds");
        final var action = ai.decideWhatToDo();
        helper.assertTrue(action == AIWorkerState.HERDER_BREED, "Shepherd did not find the pair, state=" + action);
        inventory.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.HERDER_BREED));
        for (int i = 0; i < 100 && ai.getState() != AIWorkerState.START_WORKING; ++i) ai.tick();
        helper.assertTrue(!first.isInLove() && !second.isInLove() && inventory.getStackInSlot(0).getCount() == 2, "Interrupted breeding used a replaced stack");
        inventory.setStackInSlot(0, new ItemStack(Items.WHEAT));
        inventory.setStackInSlot(1, new ItemStack(Items.WHEAT));
        ai.resetAI();
        helper.assertTrue(ai.decideWhatToDo() == AIWorkerState.HERDER_BREED, "Shepherd could not use split wheat");
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.HERDER_BREED));
        for (int i = 0; i < 150 && (!first.isInLove() || !second.isInLove()); ++i) ai.tick();
        helper.assertTrue(first.isInLove() && second.isInLove() && inventory.getStackInSlot(0).isEmpty() && inventory.getStackInSlot(1).isEmpty(),
          "Breeding did not consume exactly two wheat, state=" + ai.getState());
        inventory.setStackInSlot(0, new ItemStack(Items.SHEARS));
        for (int room = 0; room <= 1; ++room)
        {
            inventory.setStackInSlot(1, ItemStack.EMPTY);
            ai.resetAI();
            helper.assertTrue(ai.decideWhatToDo() == AIWorkerState.SHEPHERD_SHEAR, "Shepherd did not find the blue sheep");
            ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.SHEPHERD_SHEAR));
            for (int i = 0; i < 60 && ai.getState() != AIWorkerState.SHEPHERD_SHEAR; ++i) ai.tick();
            helper.assertTrue(ai.getState() == AIWorkerState.SHEPHERD_SHEAR, "Shear action did not start");
            for (int i = 1 + room; i < inventory.getSlots(); ++i) inventory.setStackInSlot(i, new ItemStack(Items.STONE, 64));
            for (int i = 0; i < 100 && ai.getState() == AIWorkerState.SHEPHERD_SHEAR; ++i) ai.tick();
            helper.assertTrue(first.isSheared() == (room == 1) && inventory.getStackInSlot(0).getDamageValue() == room,
              "Shearing ignored available space, room=" + room + ", state=" + ai.getState());
        }
        helper.assertTrue(inventory.getStackInSlot(1).is(Items.BLUE_WOOL) && inventory.getStackInSlot(1).getCount() == 1,
          "Shepherd lost wool or collected the wrong color");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_partial_pickups")
    public void partialDropsKeepExactlyOneRemainder(final GameTestHelper helper)
    {
        final var setup = assignHerder(helper, ModBlocks.blockHutShepherd, "shepherd");
        final var worker = setup.worker();
        final var inventory = worker.getInventoryCitizen();
        final var pickup = worker.getCitizenItemHandler();
        for (int slot = 0; slot < inventory.getSlots(); ++slot) inventory.setStackInSlot(slot, new ItemStack(Items.STONE, 64));

        final var drop = new ItemEntity(helper.getLevel(), worker.getX(), worker.getY(), worker.getZ(), new ItemStack(Items.STONE, 5));
        helper.getLevel().addFreshEntity(drop);
        drop.setNoPickUpDelay();
        pickup.tryPickupItemEntity(drop);
        helper.assertTrue(drop.isAlive() && drop.getItem().getCount() == 5, "Full inventory lost the drop");
        inventory.extractItem(0, 2, false);
        drop.setDefaultPickUpDelay();
        pickup.pickupItems();
        helper.assertTrue(drop.getItem().getCount() == 5 && inventory.getStackInSlot(0).getCount() == 62, "Ignored pickup delay");
        drop.setNoPickUpDelay();
        pickup.pickupItems();
        pickup.pickupItems();
        helper.assertTrue(drop.isAlive() && drop.getItem().getCount() == 3 && inventory.getStackInSlot(0).getCount() == 64,
          "Partial insertion did not update the original item entity");
        inventory.setStackInSlot(1, ItemStack.EMPTY);
        pickup.tryPickupItemEntity(drop);
        pickup.tryPickupItemEntity(drop);
        helper.assertTrue(drop.isRemoved() && inventory.getStackInSlot(1).getCount() == 3, "Removed drop was collected twice");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_chicken_pickups")
    public void apprenticeCanRetryEggsAndIgnoreUnreachableDrops(final GameTestHelper helper)
    {
        final var setup = assignHerder(helper, ModBlocks.blockHutChickenHerder, "chickenfarmer");
        final var worker = setup.worker();
        final var ai = setup.citizen().getJob(JobChickenHerder.class).getWorkerAI();
        final var inventory = worker.getInventoryCitizen();
        final var pickup = worker.getCitizenItemHandler();
        setup.citizen().getCitizenSkillHandler().init(1);
        final var drop = new ItemEntity(helper.getLevel(), worker.getX(), worker.getY(), worker.getZ(), new ItemStack(Items.EGG, 3));
        helper.getLevel().addFreshEntity(drop);
        helper.spawn(EntityType.CHICKEN, new BlockPos(7, 1, 3));
        drop.setNeverPickUp();
        helper.assertTrue(ai.decideWhatToDo() != AIWorkerState.HERDER_PICKUP, "Herder chose a permanent drop");
        drop.setNoPickUpDelay();
        helper.assertTrue(ai.decideWhatToDo() == AIWorkerState.HERDER_PICKUP, "Herder ignored a collectible egg");
        setup.citizen().getRandom().setSeed(0);
        pickup.tryPickupItemEntity(drop);
        helper.assertTrue(drop.isAlive() && inventory.isEmpty(), "Failed skill check destroyed a stack of eggs");
        for (int attempt = 0; attempt < 32 && drop.isAlive(); ++attempt) pickup.tryPickupItemEntity(drop);
        helper.assertTrue(drop.isRemoved() && inventory.getStackInSlot(0).is(Items.EGG) && inventory.getStackInSlot(0).getCount() == 3,
          "Low level worker could never collect eggs");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_skill_limits")
    public void exactExperienceAndTrainingLimitsSurviveReload(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var data = setup.citizen();
        final var skills = data.getCitizenSkillHandler();
        skills.init(1);
        skills.addXpToSkill(Skill.Focus, ExperienceUtils.getXPNeededForNextLevel(1), data);
        helper.assertTrue(skills.getLevel(Skill.Focus) == 2 && skills.getTotalXP() == 0, "Exact threshold did not commit level two");
        skills.read(skills.write());
        helper.assertTrue(skills.getLevel(Skill.Focus) == 2 && skills.getTotalXP() == 0, "Reload reverted an exact level-up");
        helper.assertTrue(data.getHomeBuilding() == null, "Skill limit fixture unexpectedly has a home");
        skills.addXpToSkill(Skill.Focus, Double.MAX_VALUE, data);
        helper.assertTrue(skills.getLevel(Skill.Focus) == 10 && Double.isFinite(skills.getTotalXP()), "Single award exceeded the housing limit");
        final CompoundTag incomplete = skills.write();
        final var entries = incomplete.getList(NbtTagConstants.TAG_LEVEL_MAP, net.minecraft.nbt.Tag.TAG_COMPOUND);
        entries.clear();
        final var invalid = new CompoundTag();
        invalid.putInt(NbtTagConstants.TAG_SKILL, -1);
        entries.add(invalid);
        skills.read(incomplete);
        helper.assertTrue(skills.getSkills().size() == Skill.values().length && skills.getLevel(Skill.Focus) == 1,
          "A partial skill record inherited stale values or left gaps");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_merged_orbs")
    public void experiencePickupPreservesMergedValueAndRequiresAJob(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var data = setup.citizen();
        data.setSaturation(10);
        final var worker = data.getEntity().orElseThrow();
        final var handler = worker.getCitizenExperienceHandler();
        final var skills = data.getCitizenSkillHandler();
        skills.init(1);
        handler.addExperience(3.0D / 2.5D);
        final double expected = skills.getTotalXP();
        skills.init(1);
        final var orb = new ExperienceOrb(helper.getLevel(), worker.getX(), worker.getY() + worker.getEyeHeight() * 0.5D, worker.getZ(), 1);
        orb.count = 3;
        orb.tickCount = 10;
        helper.getLevel().addFreshEntity(orb);
        handler.gatherXp();
        helper.assertTrue(expected > 0 && orb.isRemoved() && Math.abs(skills.getTotalXP() - expected) < 1e-6,
          "Merged orb credit differed from three units, expected=" + expected + " got=" + skills.getTotalXP());
        setup.builder().getFirstModuleOccurance(WorkerBuildingModule.class).removeCitizen(data);
        final var other = new ExperienceOrb(helper.getLevel(), worker.getX(), worker.getY() + worker.getEyeHeight() * 0.5D, worker.getZ(), 1);
        other.tickCount = 10;
        helper.getLevel().addFreshEntity(other);
        handler.gatherXp();
        helper.assertTrue(other.isAlive(), "Unassigned citizen consumed XP");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_citizen_view")
    public void citizenViewReusesSlotsAndPrioritizesBlockingQuestions(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var data = setup.citizen();
        final var view = ColonyView.createFromNetwork(setup.colony().getID());
        final var low = new StandardInteraction(Component.literal("Low"), ChatPriority.CHITCHAT);
        final var high = new StandardInteraction(Component.literal("High"), ChatPriority.BLOCKING);
        final var later = new StandardInteraction(Component.literal("Later"), ChatPriority.IMPORTANT);
        final var delayed = later.serializeNBT();
        delayed.putLong("delay", (long) Integer.MAX_VALUE + 1);
        later.deserializeNBT(delayed);
        data.triggerInteraction(low);
        data.triggerInteraction(high);
        data.triggerInteraction(later);
        data.getInventory().setStackInSlot(0, new ItemStack(Items.APPLE, 2));

        final FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            data.serializeViewNetworkData(wire);
            view.handleColonyViewCitizensMessage(data.getId(), wire);
            final var citizen = view.getCitizen(data.getId());
            helper.assertTrue(!wire.isReadable() && citizen != null && citizen.getJobView() != null, "Job view or trailing fields lost");
            final var inventory = citizen.getInventory();
            helper.assertTrue(citizen.hasBlockingInteractions() && citizen.getOrderedInteractions().get(0).getId().equals(high.getId())
              && citizen.getSpecificInteraction(later.getId()) == null && inventory.getStackInSlot(0).getCount() == 2,
              "Blocking question hidden, delayed question visible, or inventory lost");

            data.getInventory().setStackInSlot(0, ItemStack.EMPTY);
            data.getInventory().setStackInSlot(2, new ItemStack(Items.STICK, 3));
            wire.clear();
            data.serializeViewNetworkData(wire);
            final var second = ColonyView.createFromNetwork(view.getID() + 1);
            second.handleColonyViewCitizensMessage(data.getId(), new FriendlyByteBuf(wire.duplicate()));
            view.handleColonyViewCitizensMessage(data.getId(), wire);
            helper.assertTrue(!wire.isReadable() && view.getCitizen(data.getId()) == citizen && citizen.getInventory() == inventory
              && inventory.getStackInSlot(0).isEmpty() && inventory.getStackInSlot(2).getCount() == 3, "Inventory snapshot did not replace its contents");
            helper.assertTrue(second.getCitizen(data.getId()) != null && !citizen.equals(second.getCitizen(data.getId())), "Unrelated citizen views shared identity");
        }
        finally
        {
            wire.release();
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_conversation_parents")
    public void responseHandlersKeepParentsAndReplaceOldAnswers(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var question = new StandardInteraction(Component.literal("Question"), ChatPriority.CHITCHAT);
        final var first = Component.literal("Parent A");
        final var second = Component.literal("Parent B");
        question.addParent(first);
        question.addParent(second);
        final var copy = new StandardInteraction(setup.citizen());
        copy.deserializeNBT(question.serializeNBT());
        copy.removeParent(first);
        helper.assertTrue(copy.isValid(setup.citizen()), "Removing one parent removed all owners");
        copy.removeParent(second);
        helper.assertTrue(!copy.isValid(setup.citizen()), "Reloaded interaction retained a phantom parent");
        final var saved = copy.serializeNBT();
        final int choices = copy.getPossibleResponses().size();
        helper.assertTrue(choices > 1, "Missing standard options");
        saved.getList(NbtTagConstants.TAG_RESPONSES, net.minecraft.nbt.Tag.TAG_COMPOUND).remove(0);
        copy.deserializeNBT(saved);
        helper.assertTrue(copy.getPossibleResponses().size() == choices - 1, "Old options survived a snapshot refresh");
        final var player = helper.makeMockServerPlayerInLevel();
        copy.onServerResponseTriggered(-1, player, setup.citizen());
        copy.onServerResponseTriggered(choices, player, setup.citizen());
        helper.assertTrue(copy.isVisible(helper.getLevel()), "Unknown choice hid an active conversation");
        helper.succeed();
    }

    private record AssignedBuilder(IColony colony, BuildingBuilder builder, ICitizenData citizen, JobBuilder job) {}

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_wake_removal", setupTicks = 4, timeoutTicks = 180)
    public void brokenBedsAndRemovedPatientsClearSleepState(final GameTestHelper helper)
    {
        final var ward = setupWard(helper);
        final var hospital = ward.hospital();
        final var patient = ward.patient();
        final var bed = ward.bed();
        final var level = helper.getLevel();
        helper.assertTrue(hospital.tryAdmit(bed, patient), "Failed to admit patient before breaking bed");
        level.setBlockAndUpdate(bed, Blocks.AIR.defaultBlockState());
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(!patient.isSleeping() && !patient.getCitizenDiseaseHandler().sleepsAtHospital()
                  && !hospital.ownsBed(bed, patient.getCivilianID()) && patient.getCitizenData().getBedPos().equals(BlockPos.ZERO),
              "Vanilla bed destruction left a sleeping patient");
            final var head = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD);
            level.setBlock(bed, head, 2);
            level.setBlock(bed.south(), head.setValue(BedBlock.PART, BedPart.FOOT), 2);
            hospital.registerBlockPosition(head, bed, level);
            hospital.checkOrCreatePatientFile(patient.getCivilianID());
            helper.assertTrue(hospital.tryAdmit(bed, patient), "Replacement bed kept the old admission");
            hospital.getColony().getCitizenManager().removeCivilian(patient.getCitizenData());
            helper.assertTrue(bed.equals(hospital.findFreeBed()) && hospital.getPatients().isEmpty(),
              "Deleted patient left a reservation or a file for a reused ID");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_stale_entity", setupTicks = 4, timeoutTicks = 240)
    public void recalledCitizensRejectTheirPreviousChunkEntity(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var data = (CitizenData) setup.citizen();
        final var level = helper.getLevel();
        final var roster = setup.colony().getCitizenManager();
        final var original = (EntityCitizen) data.getEntity().orElseThrow();
        final var saved = original.saveWithoutId(new CompoundTag());
        final var duplicate = (EntityCitizen) ModEntities.CITIZEN.create(level);
        final int before = duplicate.hashCode();
        duplicate.getCitizenColonyHandler().registerWithColony(setup.colony().getID(), data.getId());
        helper.assertTrue(duplicate.isRemoved() && !duplicate.equals(original) && duplicate.hashCode() == before
              && data.getEntity().orElseThrow() == original && original.isAlive(), "Duplicate displaced a live worker or changed its hash");
        roster.spawnOrCreateCivilian(data, level, original.blockPosition(), true);
        helper.assertTrue(data.getEntity().orElseThrow() == original, "Spawning twice replaced a live worker");

        original.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        helper.assertTrue(data.getEntity().isEmpty() && level.getScoreboard().getPlayersTeam(original.getScoreboardName()) == null,
          "Direct section unload retained the worker or its scoreboard entry");
        final var reloaded = (EntityCitizen) ModEntities.CITIZEN.create(level);
        reloaded.load(saved.copy());
        helper.assertTrue(!reloaded.isRemoved() && data.getEntity().orElse(null) == reloaded
              && reloaded.getUUID().equals(original.getUUID()) && level.addFreshEntity(reloaded), "Ordinary chunk reload was refused");
        reloaded.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        data.setNextRespawnPosition(setup.builder().getID().south());
        data.updateEntityIfNecessary();
        final var recalled = data.getEntity().orElseThrow();
        final var position = data.getLastPosition();
        helper.assertTrue(recalled.isAlive() && !recalled.getUUID().equals(original.getUUID()) && setup.job().getWorkerAI() != null,
          "Recall did not rebind the builder");
        final var stale = (EntityCitizen) ModEntities.CITIZEN.create(level);
        stale.load(saved.copy());
        helper.assertTrue(stale.isRemoved() && recalled.isAlive() && data.getEntity().orElse(null) == recalled && position.equals(data.getLastPosition()),
          "Loading an old chunk replaced the recalled citizen");
        final var snapshot = data.serializeNBT();
        final var persistent = new CitizenData(data.getId(), setup.colony());
        persistent.deserializeNBT(snapshot);
        helper.assertTrue(persistent.acceptsEntity(recalled.getUUID()) && !persistent.acceptsEntity(original.getUUID()),
          "Saving did not preserve the most recent entity identity");
        snapshot.remove("residentEntity");
        persistent.deserializeNBT(snapshot);
        helper.assertTrue(persistent.acceptsEntity(original.getUUID()), "Legacy save could not adopt an entity UUID");

        recalled.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        final var staleFirst = (EntityCitizen) ModEntities.CITIZEN.create(level);
        staleFirst.load(saved.copy());
        helper.assertTrue(staleFirst.isRemoved() && data.getEntity().isEmpty(), "Old chunk claimed the slot while the current entity was unloaded");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_rename", setupTicks = 4, timeoutTicks = 160)
    public void citizenNameTagsCheckThePlayerBeforeConsumption(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var level = helper.getLevel();
        final var player = helper.makeMockServerPlayerInLevel();
        final var colony = setup.colony();
        colony.getPermissions().setOwner(player);
        final var data = setup.citizen();
        final var worker = data.getEntity().orElseThrow();
        final String original = data.getName();
        final String renamed = original + " Jr";
        final var another = colony.getCitizenManager().createAndRegisterCivilianData();
        final var config = MineColonies.getConfig().getServer();
        final int previous = config.allowGlobalNameChanges.get();
        final var group = config.specialPermGroup.get();
        final var tag = new ItemStack(Items.NAME_TAG, 2);
        tag.setHoverName(Component.literal(renamed));
        player.setItemInHand(InteractionHand.MAIN_HAND, tag);
        try
        {
            config.allowGlobalNameChanges.set(-1);
            worker.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(tag.getCount() == 2 && original.equals(data.getName()) && worker.getName().getString().equals(original),
              "Disabled rename consumed a tag or changed a name");
            config.allowGlobalNameChanges.set(0);
            config.specialPermGroup.set(List.of("NotPermitted"));
            worker.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(tag.getCount() == 2 && original.equals(data.getName()), "Unauthorized rename consumed a tag");
            config.specialPermGroup.set(List.of(player.getGameProfile().getName()));
            tag.setHoverName(Component.literal(another.getName()));
            worker.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(tag.getCount() == 2 && original.equals(data.getName()), "Duplicate rename consumed a tag");
            tag.setHoverName(Component.literal(renamed));
            worker.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(tag.getCount() == 1 && renamed.equals(data.getName()) && worker.getName().getString().equals(renamed),
              "Allowed name containing the old name was not saved exactly once");
        }
        finally
        {
            config.allowGlobalNameChanges.set(previous);
            config.specialPermGroup.set(group);
        }
        helper.succeed();
    }

    private record Ward(BuildingHospital hospital, EntityCitizen doctor, EntityCitizen patient, BlockPos bed) {}

    private Ward setupWard(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(6, 1, 2));
        level.setBlockAndUpdate(pos, ModBlocks.blockHutHospital.defaultBlockState());
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(pos);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/hospital1.blueprint");
        hut.setSchematicName("hospital1");
        final var hospital = (BuildingHospital) setup.colony().getBuildingManager().addNewBuilding(hut, level);
        hospital.setCorners(pos.offset(-2, -1, -2), pos.offset(2, 3, 2));
        final BlockPos bed = pos.east();
        final var head = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD);
        level.setBlock(bed, head, 2);
        level.setBlock(bed.south(), head.setValue(BedBlock.PART, BedPart.FOOT), 2);
        hospital.registerBlockPosition(head, bed.mutable(), level);
        final var staff = setup.citizen();
        setup.builder().getFirstModuleOccurance(WorkerBuildingModule.class).removeCitizen(staff);
        helper.assertTrue(hospital.getFirstModuleOccurance(WorkerBuildingModule.class).assignCitizen(staff), "Healer could not be hired");
        final var doctor = (EntityCitizen) staff.getEntity().orElseThrow();
        doctor.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        final var data = setup.colony().getCitizenManager().spawnOrCreateCitizen(null, level, pos.west());
        final var patient = (EntityCitizen) data.getEntity().orElseThrow();
        patient.setPos(pos.getX() - 0.5, pos.getY(), pos.getZ() - 0.5);
        for (final var citizen : List.of(doctor, patient))
        {
            citizen.getCitizenData().setSaturation(10);
            final var inventory = citizen.getInventoryCitizen();
            for (int slot = 0; slot < inventory.getSlots(); ++slot) inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
        final CompoundTag infection = new CompoundTag();
        infection.putString(CitizenConstants.TAG_DISEASE, "Influenza");
        patient.getCitizenDiseaseHandler().read(infection);
        helper.assertTrue(patient.getCitizenDiseaseHandler().isSick(), "Missing configured influenza");
        return new Ward(hospital, doctor, patient, bed);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_admission", setupTicks = 4, timeoutTicks = 200)
    public void hospitalDischargesOnlyItsOwnPatient(final GameTestHelper helper)
    {
        final var ward = setupWard(helper);
        final var hospital = ward.hospital();
        final var patient = ward.patient();
        final var bed = ward.bed();
        final var level = helper.getLevel();
        helper.assertTrue(bed.equals(hospital.findFreeBed()) && hospital.tryAdmit(bed, patient), "Patient failed to sleep in the available bed");
        helper.assertTrue(hospital.findFreeBed() == null && !hospital.tryAdmit(bed, ward.doctor()), "Occupied bed was reassigned");
        final var handler = patient.getCitizenDiseaseHandler();
        final CompoundTag saved = new CompoundTag();
        handler.write(saved);
        handler.read(saved);
        hospital.onWakeUp();
        helper.assertTrue(handler.sleepsAtHospital() && hospital.ownsBed(bed, patient.getCivilianID())
              && level.getBlockState(bed.south()).getValue(BedBlock.OCCUPIED), "Lost occupied bed after reload");
        handler.cure();
        helper.assertTrue(!patient.isSleeping() && !handler.sleepsAtHospital() && !handler.isSick() && bed.equals(hospital.findFreeBed())
              && patient.getCitizenData().getBedPos().equals(BlockPos.ZERO), "Healing did not free both halves and wake the patient");
        handler.write(saved);
        helper.assertTrue(saved.getInt(CitizenConstants.TAG_IMMUNITY) > 0, "Recovery did not grant immunity");
        hospital.registerPatient(bed, Integer.MAX_VALUE);
        hospital.onWakeUp();
        helper.assertTrue(bed.equals(hospital.findFreeBed()), "Orphaned patient owns this bed");
        level.setBlockAndUpdate(bed, level.getBlockState(bed).setValue(BedBlock.OCCUPIED, true));
        hospital.onWakeUp();
        helper.assertTrue(hospital.findFreeBed() == null && level.getBlockState(bed).getValue(BedBlock.OCCUPIED), "Hospital freed someone else's bed");
        level.setBlockAndUpdate(bed, Blocks.AIR.defaultBlockState());
        hospital.onWakeUp();
        helper.assertTrue(!hospital.getBedList().contains(bed), "Hospital retained a missing bed");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_medicine", setupTicks = 4, timeoutTicks = 200)
    public void treatmentsConsumeOnlyCompleteDoses(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var entity = (EntityCitizen) setup.citizen().getEntity().orElseThrow();
        final var inventory = entity.getInventoryCitizen();
        for (int slot = 0; slot < inventory.getSlots(); ++slot) inventory.setStackInSlot(slot, ItemStack.EMPTY);
        final var disease = new Disease("test", 1, List.of(new ItemStack(Items.POTATO), new ItemStack(Items.CARROT),
          new ItemStack(Items.POTATO, 2)));
        inventory.setStackInSlot(0, new ItemStack(Items.POTATO, 2));
        inventory.setStackInSlot(1, new ItemStack(Items.CARROT, 2));
        helper.assertTrue(!disease.consumeCure(inventory) && inventory.getStackInSlot(0).getCount() == 2
            && inventory.getStackInSlot(1).getCount() == 2, "Partial cure was accepted or charged");
        inventory.setStackInSlot(2, new ItemStack(Items.POTATO, 3));
        helper.assertTrue(disease.consumeCure(inventory) && inventory.getStackInSlot(0).isEmpty()
            && inventory.getStackInSlot(1).getCount() == 1 && inventory.getStackInSlot(2).getCount() == 2, "Wrong dose across separated stacks");
        setup.citizen().setSaturation(10);
        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 2));
        try
        {
            final var check = EntityCitizen.class.getDeclaredMethod("updateSaturation");
            check.setAccessible(true);
            check.invoke(entity);
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new AssertionError(exception);
        }
        helper.assertTrue(entity.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && entity.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 2,
          "Fed citizen lost externally applied slowness");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_healer", setupTicks = 4, timeoutTicks = 240)
    public void healerChecksDeliveryAndPatientFinishesTreatment(final GameTestHelper helper)
    {
        final var ward = setupWard(helper);
        final var patient = ward.patient();
        final var destination = patient.getInventoryCitizen();
        final var staff = ward.doctor().getInventoryCitizen();
        staff.setStackInSlot(0, new ItemStack(Items.POTATO, 3));
        staff.setStackInSlot(1, new ItemStack(Items.CARROT, 2));
        destination.setStackInSlot(0, new ItemStack(Items.CARROT));
        for (int i = 1; i < destination.getSlots(); ++i) destination.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        final var ai = ward.doctor().getCitizenData().getJob(JobHealer.class).getWorkerAI();
        final var hospital = ward.hospital();
        try
        {
            final var decide = EntityAIWorkHealer.class.getDeclaredMethod("decide");
            decide.setAccessible(true);
            decide.invoke(ai);
            helper.assertTrue(hospital.getPatients().size() == 1, "Doctor did not identify a sick patient");
            final var file = hospital.getPatients().get(0);
            final var cure = EntityAIWorkHealer.class.getDeclaredMethod("cure");
            cure.setAccessible(true);
            cure.invoke(ai);
            helper.assertTrue(staff.getStackInSlot(0).getCount() == 3 && file.getState() != Patient.PatientState.TREATED,
              "Doctor counted a refused delivery");
            destination.setStackInSlot(1, ItemStack.EMPTY);
            cure.invoke(ai);
            helper.assertTrue(staff.getStackInSlot(0).getCount() == 2 && staff.getStackInSlot(1).getCount() == 2
                && destination.getStackInSlot(1).is(Items.POTATO) && file.getState() == Patient.PatientState.TREATED, "Doctor did not supply only the missing dose");
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new AssertionError(exception);
        }
        helper.runAfterDelay(100, () -> {
            for (int i = 0; i < 2200 && patient.getCitizenDiseaseHandler().isSick(); ++i) patient.getCitizenAI().tick();
            helper.assertTrue(!patient.getCitizenDiseaseHandler().isSick() && destination.getStackInSlot(0).isEmpty()
                && destination.getStackInSlot(1).isEmpty(), "Patient did not complete treatment, state=" + patient.getCitizenAI().getState());
            final var recovery = new CompoundTag();
            patient.getCitizenDiseaseHandler().write(recovery);
            helper.assertTrue(recovery.getInt(CitizenConstants.TAG_IMMUNITY) > 0, "Awake patient lost immunity");
            helper.succeed();
        });
    }

    private AssignedBuilder setupAssignedBuilder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Builder Assignment GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder assignment fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Builder assignment fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Builder assignment fixture did not create a builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registered instanceof BuildingBuilder,
          "Builder assignment fixture registered the wrong building implementation: " + registered);
        final BuildingBuilder builder = (BuildingBuilder) registered;
        helper.assertTrue(builder.getBuildingLevel() >= 1,
          "Builder assignment fixture did not resolve its level-one blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.south());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Builder assignment fixture could not create a live builder citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null, "Builder worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Builder worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobBuilder,
          "Builder assignment did not create the builder job");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null && !job.hasWorkOrder(),
          "Builder job unexpectedly started with a work order");

        return new AssignedBuilder(colony, builder, citizen, job);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_builder_priority", setupTicks = 4, timeoutTicks = 200)
    public void busyManualAndPausedBuildersDoNotBlockJobs(final GameTestHelper helper)
    {
        final AssignedBuilder first = setupAssignedBuilder(helper);
        final IColony colony = first.colony();
        final var manager = colony.getWorkManager();
        final var level = helper.getLevel();
        final BlockPos pos = first.builder().getID().east(5);
        level.setBlockAndUpdate(pos, ModBlocks.blockHutBuilder.defaultBlockState());
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(pos);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/builder1.blueprint");
        hut.setSchematicName("builder1");
        final BuildingBuilder second = (BuildingBuilder) colony.getBuildingManager().addNewBuilding(hut, level);
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, pos.above());
        helper.assertTrue(citizen != null && second.getFirstModuleOccurance(WorkerBuildingModule.class).assignCitizen(citizen),
          "Could not assign the nearer builder");
        final JobBuilder secondJob = citizen.getJob(JobBuilder.class);
        citizen.setWorking(true);
        first.citizen().setWorking(true);

        final var order = WorkOrderBuilding.create(WorkOrderType.REPAIR, second);
        manager.addWorkOrder(order, false);
        helper.assertTrue(order.canBuild(first.citizen()) && order.canBuild(citizen), "Both builders must be able to repair the hut");
        first.builder().searchWorkOrder();
        helper.assertTrue(!first.job().hasWorkOrder(), "Skipped an available closer builder");
        second.getSetting(BuildingBuilder.MODE).trigger();
        helper.assertTrue(second.getManualMode(), "Could not activate manual assignment");
        first.builder().searchWorkOrder();
        helper.assertTrue(first.job().getWorkOrder() == order, "An idle manual builder blocked automatic repairs");
        manager.removeWorkOrder(order);
        first.job().setWorkOrder(null);
        second.getSetting(BuildingBuilder.MODE).trigger();
        citizen.setPaused(true);
        final var repair = WorkOrderBuilding.create(WorkOrderType.REPAIR, second);
        manager.addWorkOrder(repair, false);
        first.builder().searchWorkOrder();
        helper.assertTrue(first.job().getWorkOrder() == repair, "A paused builder blocked automatic repairs");
        citizen.setPaused(false);
        final var priority = WorkOrderBuilding.create(WorkOrderType.REMOVE, first.builder());
        manager.addWorkOrder(priority, false);
        first.builder().setWorkOrder(priority.getID());
        first.builder().searchWorkOrder();
        second.searchWorkOrder();
        helper.assertTrue(first.job().getWorkOrder() == repair && priority.isClaimedBy(first.citizen()) && !secondJob.hasWorkOrder(),
          "Reserving a second job replaced the active one or let another builder claim it");
        manager.removeWorkOrder(repair);
        first.job().setWorkOrder(null);
        first.builder().searchWorkOrder();
        helper.assertTrue(first.job().getWorkOrder() == priority, "Reserved job did not resume");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_stuck_cooldown", setupTicks = 4)
    public void stationaryCitizenGetsOneRepathBeforeEscalating(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var worker = (EntityCitizen) setup.citizen().getEntity().orElseThrow();
        worker.setCanBeStuck(true);
        final BlockPos start = helper.absolutePos(new BlockPos(1, 1, 1));
        worker.setPos(start.getX() + .5, start.getY(), start.getZ() + .5);
        final BlockPos goal = start.east(11);
        final List<Node> nodes = new java.util.ArrayList<>();
        for (int i = 0; i <= 11; ++i) nodes.add(new Node(start.getX() + i, start.getY(), start.getZ()));
        final Path blocked = new Path(nodes, goal, true);
        final int[] stops = {0}, retreats = {0};
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(worker, helper.getLevel())
        {
            @Override public Path getPath() { return blocked; }
            @Override public BlockPos getDestination() { return goal; }
            @Override public BlockPos getDesiredPos() { return goal; }
            @Override public void stop() { ++stops[0]; }
            @Override public PathResult<AbstractPathJob> moveAwayFromXYZ(final BlockPos from, final double distance, final double speed, final boolean safe)
            {
                ++retreats[0];
                return null;
            }
        };
        final PathingStuckHandler recovery = PathingStuckHandler.createStuckHandler().withTeleportSteps(6);
        // Feed the same blocked path back immediately, as an AI retry may do after stop().
        for (int i = 0; i < 155; ++i) recovery.checkStuck(nav);
        helper.assertTrue(stops[0] == 1 && retreats[0] == 0 && recovery.isStuck() && worker.blockPosition().equals(start),
          "First repath escalated before the retry had time to move: " + stops[0] + "/" + retreats[0]);
        for (int i = 0; i < 60; ++i) recovery.checkStuck(nav);
        helper.assertTrue(stops[0] == 2 && retreats[0] == 1 && worker.blockPosition().equals(start),
          "Expected one delayed retreat and no immediate teleport");
        for (int i = 1; i <= 9; ++i)
        {
            worker.setPos(start.getX() + i + .5, start.getY(), start.getZ() + .5);
            blocked.setNextNodeIndex(i + 1);
            for (int sample = 0; sample < 5; ++sample) recovery.checkStuck(nav);
        }
        helper.assertTrue(!recovery.isStuck() && stops[0] == 2 && retreats[0] == 1, "Progress did not reset recovery");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_hut_deliveries", setupTicks = 4)
    public void hutDeliveriesRequireAvailablePhysicalSupply(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var builder = setup.builder();
        final var manager = setup.colony().getRequestManager();
        final var level = helper.getLevel();
        final BlockPos rackPos = helper.absolutePos(new BlockPos(4, 1, 3));
        final BlockPos barrelPos = helper.absolutePos(new BlockPos(6, 1, 3));
        level.setBlockAndUpdate(rackPos, ModBlocks.blockRack.defaultBlockState());
        level.setBlockAndUpdate(barrelPos, Blocks.BARREL.defaultBlockState());
        final TileEntityRack rack = (TileEntityRack) level.getBlockEntity(rackPos);
        final var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(barrelPos);
        builder.addContainerPosition(rackPos);
        rack.setBuildingPos(builder.getID());
        final ItemStack supply = new ItemStack(Items.HEART_OF_THE_SEA);
        final var token = builder.createRequest(setup.citizen(), new Stack(supply.copyWithCount(7)), false);
        final var request = manager.getRequestForToken(token);
        helper.assertTrue(request != null && request.getState() == RequestState.IN_PROGRESS, "No pending request for absent stock");
        barrel.setItem(0, supply.copyWithCount(31));
        rack.getInventory().setStackInSlot(0, supply.copyWithCount(4));
        builder.overruleNextOpenRequestWithStack(supply.copyWithCount(64));
        helper.assertTrue(request.getState() == RequestState.IN_PROGRESS && request.getDeliveries().isEmpty(),
          "Counted the same rack twice, used an unregistered barrel, or trusted a transfer packet");
        final var demand = new StandardRequests.ItemStackListRequest(builder.getRequester(),
          StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN), new StackList(List.of(supply), "Barrel stock", 7, 6));
        helper.assertTrue(BuildingRequestResolver.selectDeliveries(builder, demand).isEmpty(), "Stock below minimum became deliverable");
        builder.addContainerPosition(barrelPos);
        final var selected = BuildingRequestResolver.selectDeliveries(builder, demand);
        helper.assertTrue(selected.stream().mapToInt(ItemStack::getCount).sum() == 7
            && InventoryUtils.getCountFromBuilding(builder, s -> s.is(Items.HEART_OF_THE_SEA)) == 35,
          "Barrel membership or delivery cap was ignored");
        barrel.setItem(0, ItemStack.EMPTY);
        helper.assertTrue(BuildingRequestResolver.selectDeliveries(builder, demand).isEmpty(), "Withdrawn stock was still available");
        builder.applyInventoryTransfer(() -> {
            rack.getInventory().setStackInSlot(1, supply.copyWithCount(8));
            helper.assertTrue(request.getState() == RequestState.IN_PROGRESS, "Slot callback prematurely completed the transfer");
            return 8;
        });
        builder.overruleNextOpenRequestWithStack(supply);
        helper.assertTrue(request.getState() == RequestState.COMPLETED && request.getDeliveries().stream().mapToInt(ItemStack::getCount).sum() == 7
            && rack.getInventory().getStackInSlot(1).getCount() == 8,
          "Split delivery did not complete with exactly seven items without mutating inventory: " + request.getState());
        helper.assertTrue(!manager.getPlayerResolver().hasAssignedRequest(token) && !manager.getRetryingRequestResolver().hasAssignedRequest(token),
          "Completed request remained queued");
        demand.setParent(StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN));
        helper.assertTrue(BuildingRequestResolver.selectDeliveries(builder, demand).isEmpty(), "Orphan requested supplies");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_hut_inventory", setupTicks = 4)
    public void hutReusesHandlersUntilContainersActuallyChange(final GameTestHelper helper)
    {
        final var setup = setupAssignedBuilder(helper);
        final var builder = setup.builder();
        final var hut = (TileEntityColonyBuilding) builder.getTileEntity();
        final var level = helper.getLevel();
        final BlockPos rackPos = helper.absolutePos(new BlockPos(4, 1, 3));
        final BlockPos chestPos = helper.absolutePos(new BlockPos(6, 1, 3));
        level.setBlockAndUpdate(rackPos, ModBlocks.blockRack.defaultBlockState());
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        final TileEntityRack rack = (TileEntityRack) level.getBlockEntity(rackPos);
        final var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        builder.addContainerPosition(rackPos);
        builder.addContainerPosition(chestPos);
        final var capability = ForgeCapabilities.ITEM_HANDLER;
        final var original = builder.getCapability(capability, null);
        helper.assertTrue(original.orElseThrow().getSlots() == 81, "Missing initial storage");
        chest.setItem(0, new ItemStack(Items.COAL, 21));
        rack.getInventory().setStackInSlot(0, new ItemStack(Items.BRICK, 5));
        hut.tick();
        helper.assertTrue(builder.getCapability(capability, null) == original
          && InventoryUtils.getItemCountInItemHandler(original.orElseThrow(), s -> s.is(Items.COAL)) == 21
          && InventoryUtils.getItemCountInItemHandler(original.orElseThrow(), s -> s.is(Items.BRICK)) == 5,
          "An ordinary inventory mutation dropped or rebuilt the combined view");
        rack.expandTo(2);
        helper.assertTrue(!original.isPresent(), "Resize did not invalidate the hut");
        final var resized = builder.getCapability(capability, null);
        helper.assertTrue(resized.orElseThrow().getSlots() == 99, "Hut kept pre-upgrade handler");
        level.removeBlockEntity(chestPos);
        helper.assertTrue(!resized.isPresent(), "Removing a chest kept its handler live");
        final var replacement = new ChestBlockEntity(chestPos, level.getBlockState(chestPos));
        level.setBlockEntity(replacement);
        replacement.setItem(0, new ItemStack(Items.COAL, 2));
        final var replaced = builder.getCapability(capability, null);
        helper.assertTrue(InventoryUtils.getItemCountInItemHandler(replaced.orElseThrow(), s -> s.is(Items.COAL)) == 2,
          "Hut read the previous chest at the same position");
        builder.removeContainerPosition(chestPos);
        helper.assertTrue(!replaced.isPresent() && builder.getCapability(capability, null).orElseThrow().getSlots() == 72,
          "Container deregistration left stale slots");
        final BlockPos futurePos = helper.absolutePos(new BlockPos(7, 1, 3));
        level.removeBlock(futurePos, false);
        builder.addContainerPosition(futurePos);
        final var missing = builder.getCapability(capability, null);
        for (int i = 0; i < 12; ++i) hut.tick();
        helper.assertTrue(builder.getCapability(capability, null) == missing,
          "A subscribed but missing container invalidated the combined handler every tick");
        level.setBlockAndUpdate(futurePos, Blocks.BARREL.defaultBlockState());
        helper.assertTrue(!missing.isPresent() && builder.getCapability(capability, null).orElseThrow().getSlots() == 99,
          "A newly loaded barrel did not invalidate the incomplete view immediately");
        final var index = com.minecolonies.fabric.inventory.ContainerUpdateHooks.of(level);
        helper.assertTrue(index.ownerOfRack(level, rackPos, BlockPos.ZERO) == builder, "Lost a registered rack with a stale owner");
        builder.removeContainerPosition(rackPos);
        helper.assertTrue(index.ownerOfRack(level, rackPos, builder.getID()) == null, "A removed rack still notified its old owner");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_invalid_order", setupTicks = 4, timeoutTicks = 200)
    public void invalidWorkOrderCleansUpOnceAndCannotRemoveItsReplacement(final GameTestHelper helper)
    {
        final AssignedBuilder setup = setupAssignedBuilder(helper);
        setup.citizen().getEntity().orElseThrow().setNoAi(true);
        final var manager = setup.colony().getWorkManager();
        final var tag = new net.minecraft.nbt.CompoundTag();
        registerTestBuilderWorkOrderMapping();
        WorkOrderBuilding.create(WorkOrderType.BUILD, setup.builder()).write(tag);
        final TestBuilderWorkOrder old = new TestBuilderWorkOrder();
        old.read(tag, manager);
        manager.addWorkOrder(old, false);
        helper.assertTrue(old.getID() > 0 && old.isValid(setup.colony()), "Missing construction order");
        setup.job().setWorkOrder(old);
        old.invalid = true;
        manager.onColonyTick(setup.colony());
        manager.onColonyTick(setup.colony());
        helper.assertTrue(old.removals == 1 && manager.getWorkOrder(old.getID()) == null, "Order did not clean up exactly once");
        setup.job().complete();
        helper.assertTrue(!setup.job().hasWorkOrder() && !setup.job().hasBlueprint(), "Invalid order left a worker busy");

        final WorkOrderBuilding current = WorkOrderBuilding.create(WorkOrderType.REPAIR, setup.builder());
        current.setID(old.getID());
        manager.addWorkOrder(current, false);
        manager.removeWorkOrder(old);
        helper.assertTrue(manager.getWorkOrder(current.getID()) == current, "An obsolete callback cancelled the replacement");
        manager.removeWorkOrder(current);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_stale_plan", setupTicks = 4, timeoutTicks = 200)
    public void obsoleteBlueprintCannotCancelNextOrder(final GameTestHelper helper)
    {
        final AssignedBuilder setup = setupAssignedBuilder(helper);
        final JobBuilder job = setup.job();
        final BuildingBuilder builder = setup.builder();
        final var manager = setup.colony().getWorkManager();
        final var worker = setup.citizen().getEntity().orElseThrow();
        worker.setNoAi(true);
        registerTestBuilderWorkOrderMapping();
        final var data = new net.minecraft.nbt.CompoundTag();
        WorkOrderBuilding.create(WorkOrderType.BUILD, builder).write(data);
        final TestBuilderWorkOrder old = new TestBuilderWorkOrder();
        old.read(data, manager);
        old.pending = new java.util.concurrent.CompletableFuture<>();
        manager.addWorkOrder(old, false);
        job.setWorkOrder(old);
        old.setClaimedBy(setup.citizen());
        final EntityAIStructureBuilder builderAI = (EntityAIStructureBuilder) worker.getCitizenJobHandler().getWorkAI();
        helper.assertTrue(builderAI != null && builderAI == job.getWorkerAI(), "Assigned worker has no active AI");
        builderAI.loadStructure(old, 0, builder.getID(), false, false);
        helper.assertTrue(old.reads == 1, "Builder failed to queue the plan");
        manager.removeWorkOrder(old);
        job.setWorkOrder(null);
        final WorkOrderBuilding replacement = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
        manager.addWorkOrder(replacement, false);
        job.setWorkOrder(replacement);
        replacement.setClaimedBy(setup.citizen());
        old.pending.complete(null);

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(job.getWorkOrder() == replacement && replacement.isClaimedBy(setup.citizen())
                && !job.hasBlueprint(), "A failed read cancelled or changed the replacement order");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BUILDER_TEST_BATCH, setupTicks = 4, timeoutTicks = 500)
    public void builderAssignsRegisteredWorkOrderToCitizen(final GameTestHelper helper)
    {
        final AssignedBuilder setup = setupAssignedBuilder(helper);
        final IColony colony = setup.colony();
        final BuildingBuilder builder = setup.builder();
        final ICitizenData citizen = setup.citizen();
        final JobBuilder job = setup.job();
        final WorkOrderBuilding order = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "Builder assignment order did not receive a persistent id");
        helper.assertTrue(order.canBeMadeBy(job), "Builder assignment order rejected the assigned builder job");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        citizen.setWorking(true);
        helper.runAfterDelay(160, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Builder assignment citizen did not reach ACTIVE_SERVER: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenAI().getState() == CitizenAIState.WORKING,
              "Builder assignment citizen did not enter WORKING: " + entity.getCitizenAI().getState());
            helper.assertTrue(job.hasWorkOrder() && job.getWorkOrder() == order,
              "Builder did not automatically select the registered work order");
            helper.assertTrue(order.isClaimedBy(citizen),
              "Builder did not persist the automatically selected work-order claim for its citizen");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BUILDER_E2E_TEST_BATCH, timeoutTicks = 4000)
    public void citizenBuilderCompletesWorkOrderThroughNavigation(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(new BlockPos(40000, 0, 40000));
        for (int x = origin.getX() >> 4; x <= (origin.getX() + 50) >> 4; x++)
        {
            for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 16) >> 4; z++)
            {
                helper.getLevel().setChunkForced(x, z, true);
                helper.getLevel().getChunk(x, z);
            }
        }
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        owner.teleportTo(origin.getX() + 2.5, origin.getY() + 2.0, origin.getZ() + 2.5);
        // Mock players do not send the movement packet that normally updates player tickets.
        helper.getLevel().getChunkSource().move(owner);
        final boolean[] started = {false};
        final int[] preparationTicks = {0};
        helper.onEachTick(() -> {
            if (started[0]) { return; }
            boolean ready = true;
            for (int x = origin.getX() >> 4; x <= (origin.getX() + 50) >> 4; x++)
            {
                for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 16) >> 4; z++)
                {
                    ready &= WorldUtil.isEntityChunkLoaded(helper.getLevel(), x, z);
                }
            }
            if (ready)
            {
                started[0] = true;
                // Setup registers more tick callbacks. Run it after vanilla finishes iterating the current callbacks.
                helper.startSequence().thenExecute(() -> startCitizenBuilderCompletesWorkOrderThroughNavigation(helper, owner));
            }
            else if (++preparationTicks[0] >= 600)
            {
                helper.assertTrue(false, "Fixture chunks did not become entity ticking before citizen creation: " + origin);
            }
        });
    }

    private void startCitizenBuilderCompletesWorkOrderThroughNavigation(final GameTestHelper helper, final ServerPlayer owner)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        // Long fixtures exceed EMPTY_STRUCTURE and must not share terrain or enemies with other tests.
        final BlockPos fixtureOffset = new BlockPos(40000, 0, 40000);
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2).offset(fixtureOffset);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2).offset(fixtureOffset);
        final BlockPos relativeWarehouse = new BlockPos(2, 1, 10).offset(fixtureOffset);
        final BlockPos relativeDeliveryman = new BlockPos(10, 1, 10).offset(fixtureOffset);
        final BlockPos relativeRack = new BlockPos(4, 1, 10).offset(fixtureOffset);
        final BlockPos relativeCobblestoneRack = new BlockPos(7, 1, 10).offset(fixtureOffset);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        final BlockPos deliverymanPos = helper.absolutePos(relativeDeliveryman);
        final BlockPos rackPos = helper.absolutePos(relativeRack);
        final BlockPos cobblestoneRackPos = helper.absolutePos(relativeCobblestoneRack);
        for (int x = 0; x <= 50; x++)
        {
            for (int z = 0; z <= 14; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z).offset(fixtureOffset), Blocks.STONE);
            }
        }
        final BlockPos fixtureMinimum = helper.absolutePos(fixtureOffset);
        for (int chunkX = fixtureMinimum.getX() >> 4; chunkX <= (fixtureMinimum.getX() + 50) >> 4; chunkX++)
        {
            for (int chunkZ = fixtureMinimum.getZ() >> 4; chunkZ <= (fixtureMinimum.getZ() + 16) >> 4; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);
        helper.setBlock(relativeDeliveryman, ModBlocks.blockHutDeliveryman);
        helper.setBlock(relativeRack, ModBlocks.blockRack);
        helper.setBlock(relativeCobblestoneRack, ModBlocks.blockRack);

        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Builder End-to-End GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder end-to-end fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Builder end-to-end fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Builder end-to-end fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Builder end-to-end fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registeredBuilder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registeredBuilder instanceof BuildingBuilder,
          "Builder end-to-end fixture registered the wrong building implementation: " + registeredBuilder);
        final BuildingBuilder builder = (BuildingBuilder) registeredBuilder;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "Builder end-to-end fixture did not create a Warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding warehouseBuilding = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(warehouseBuilding instanceof BuildingWareHouse,
          "Builder end-to-end fixture registered the wrong Warehouse implementation: " + warehouseBuilding);

        final BlockEntity deliverymanEntity = level.getBlockEntity(deliverymanPos);
        helper.assertTrue(deliverymanEntity instanceof TileEntityColonyBuilding,
          "Builder end-to-end fixture did not create a Courier block entity");
        final TileEntityColonyBuilding deliverymanHut = (TileEntityColonyBuilding) deliverymanEntity;
        deliverymanHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        deliverymanHut.setBlueprintPath("craftsmanship/storage/courier1.blueprint");
        deliverymanHut.setSchematicName("courier1");
        final IBuilding deliverymanBuilding = colony.getBuildingManager().addNewBuilding(deliverymanHut, level);
        helper.assertTrue(deliverymanBuilding instanceof BuildingDeliveryman,
          "Builder end-to-end fixture registered the wrong Courier implementation: " + deliverymanBuilding);

        final BlockEntity rackEntity = level.getBlockEntity(rackPos);
        helper.assertTrue(rackEntity instanceof TileEntityRack,
          "Builder end-to-end fixture did not create a warehouse rack");
        ((BuildingWareHouse) warehouseBuilding).registerBlockPosition(ModBlocks.blockRack, rackPos, level);
        final BlockEntity cobblestoneRackEntity = level.getBlockEntity(cobblestoneRackPos);
        helper.assertTrue(cobblestoneRackEntity instanceof TileEntityRack,
          "Builder end-to-end fixture did not create its second warehouse rack");
        ((BuildingWareHouse) warehouseBuilding).registerBlockPosition(ModBlocks.blockRack, cobblestoneRackPos, level);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 6, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, builderPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Builder end-to-end fixture could not create a live citizen; data=" + citizen
            + "; ticking=" + WorldUtil.isEntityBlockLoaded(level, builderPos.above())
            + "; safeSpawn=" + EntityUtils.getSpawnPoint(level, builderPos.above())
            + "; townHall=" + colony.getBuildingManager().hasTownHall());
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null && workerModule.assignCitizen(citizen),
          "Builder end-to-end fixture could not assign the Builder citizen");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null && !job.hasWorkOrder(),
          "Builder end-to-end fixture job unexpectedly started with a work order");

        final ICitizenData courierData = colony.getCitizenManager().spawnOrCreateCitizen(null, level, deliverymanPos.above());
        helper.assertTrue(courierData != null && courierData.getEntity().isPresent(),
          "Builder end-to-end fixture could not create a Courier citizen");
        final WorkerBuildingModule courierWork = deliverymanBuilding.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.delivery.get());
        helper.assertTrue(courierWork instanceof DeliverymanAssignmentModule && courierWork.assignCitizen(courierData),
          "Builder end-to-end fixture could not assign its Courier citizen");
        final CourierAssignmentModule couriers = warehouseBuilding.getFirstModuleOccurance(CourierAssignmentModule.class);
        helper.assertTrue(couriers != null && couriers.assignCitizen(courierData),
          "Builder end-to-end fixture could not register its Courier at the Warehouse");
        courierData.setWorking(true);
        final AbstractEntityCitizen courier = (AbstractEntityCitizen) courierData.getEntity().get();
        for (int slot = 0; slot < courier.getInventoryCitizen().getSlots(); slot++)
        {
            courier.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        final TileEntityRack stoneRack = (TileEntityRack) rackEntity;
        final TileEntityRack cobblestoneRack = (TileEntityRack) cobblestoneRackEntity;
        stoneRack.getInventory().setStackInSlot(0, new ItemStack(Items.STONE, 16));
        cobblestoneRack.getInventory().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 16));
        stoneRack.updateItemStorage();
        cobblestoneRack.updateItemStorage();
        helper.assertTrue(stoneRack.getCount(new ItemStack(Items.STONE), true, false) == 16,
          "Builder end-to-end fixture could not seed its stone rack");
        helper.assertTrue(cobblestoneRack.getCount(new ItemStack(Items.COBBLESTONE), true, false) == 16,
          "Builder end-to-end fixture could not seed its cobblestone rack");
        final JobDeliveryman courierJob = courierData.getJob(JobDeliveryman.class);
        helper.assertTrue(courierJob != null, "Builder end-to-end fixture did not create the Courier job");

        final Blueprint blueprint = new Blueprint((short) 30, (short) 1, (short) 1);
        blueprint.setName("fabric-builder-work-order-navigation-test");
        blueprint.addBlockState(new BlockPos(13, 0, 0), Blocks.STONE.defaultBlockState());
        blueprint.addBlockState(new BlockPos(14, 0, 0), Blocks.COBBLESTONE.defaultBlockState());
        for (int x = 15; x < 30; x++)
        {
            blueprint.addBlockState(new BlockPos(x, 0, 0),
              Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        }
        blueprint.setCachePrimaryOffset(BlockPos.ZERO);

        registerTestBuilderWorkOrderMapping();
        final WorkOrderBuilding templateOrder = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
        final net.minecraft.nbt.CompoundTag serializedOrder = new net.minecraft.nbt.CompoundTag();
        templateOrder.write(serializedOrder);
        final TestBuilderWorkOrder order = new TestBuilderWorkOrder(blueprint);
        order.read(serializedOrder, colony.getWorkManager());
        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "Builder end-to-end order did not receive a persistent id");
        helper.assertTrue(order.canBeMadeBy(job), "Builder end-to-end order rejected the assigned builder job");
        helper.assertTrue(!job.hasWorkOrder(), "Builder end-to-end order was assigned directly instead of discovered");

        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        final boolean[] observedAutomaticClaim = {false};
        final boolean[] observedNavigation = {false};
        final boolean[] observedConstructionRange = {false};
        final boolean[] requestSubmitted = {false};
        // Match the original interaction reach used by AbstractEntityAIBasic.walkToBlock.
        final int pickupReach = com.minecolonies.api.util.constant.CitizenConstants.DEFAULT_RANGE_FOR_DELAY;
        final boolean[] courierReachedStoneRack = {false};
        final boolean[] courierReachedCobblestoneRack = {false};
        final boolean[] courierPickedUpStone = {false};
        final boolean[] courierPickedUpCobblestone = {false};
        final boolean[] courierNavigatedToBuilderWithStone = {false};
        final boolean[] courierNavigatedToBuilderWithCobblestone = {false};
        final boolean[] courierDeliveredStone = {false};
        final boolean[] courierDeliveredCobblestone = {false};
        final boolean[] courierReachedBuilderWithStone = {false};
        final boolean[] courierReachedBuilderWithCobblestone = {false};
        final IToken<?>[] stoneDeliveryToken = {null};
        final IToken<?>[] cobblestoneDeliveryToken = {null};
        final IRequest<?>[] stoneStackRequest = {null};
        final IRequest<?>[] cobblestoneStackRequest = {null};
        citizen.setWorking(true);
        helper.succeedWhen(() ->
        {
            if (order.isClaimedBy(citizen))
            {
                observedAutomaticClaim[0] = true;
            }
            if (job.hasWorkOrder() && !entity.getNavigation().isDone())
            {
                observedNavigation[0] = true;
            }
            if (job.hasWorkOrder())
            {
                for (int x = 13; x < 30; x++)
                {
                    if (entity.blockPosition().distSqr(builderPos.offset(x, 0, 0)) <= 25)
                    {
                        observedConstructionRange[0] = true;
                        break;
                    }
                }
            }
            if (!requestSubmitted[0] && builder.requiresResourceForBuilding(new ItemStack(Items.STONE)))
            {
                builder.checkOrRequestBucket(builder.getRequiredResources(), citizen, true);
                requestSubmitted[0] = true;
            }
            for (final IRequest<?> stackRequest : builder.getOpenRequests(citizen.getId()))
            {
                if (stackRequest.getRequest() instanceof Stack)
                {
                    final ItemStack requestedStack = ((Stack) stackRequest.getRequest()).getStack();
                    if (requestedStack.is(Items.STONE))
                    {
                        stoneStackRequest[0] = stackRequest;
                    }
                    else if (requestedStack.is(Items.COBBLESTONE))
                    {
                        cobblestoneStackRequest[0] = stackRequest;
                    }
                }
            }
            if (stoneStackRequest[0] != null && stoneDeliveryToken[0] == null
                  && !stoneStackRequest[0].getChildren().isEmpty())
            {
                stoneDeliveryToken[0] = stoneStackRequest[0].getChildren().iterator().next();
            }
            if (cobblestoneStackRequest[0] != null && cobblestoneDeliveryToken[0] == null
                  && !cobblestoneStackRequest[0].getChildren().isEmpty())
            {
                cobblestoneDeliveryToken[0] = cobblestoneStackRequest[0].getChildren().iterator().next();
            }
            if (stoneDeliveryToken[0] != null)
            {
                final IRequest<?> deliveryRequest = colony.getRequestManager().getRequestForToken(stoneDeliveryToken[0]);
                if (deliveryRequest != null)
                {
                    if (courier.blockPosition().distSqr(rackPos) <= pickupReach * pickupReach)
                    {
                        courierReachedStoneRack[0] = true;
                    }
                    if (countItem(courier, Items.STONE) > 0)
                    {
                        courierPickedUpStone[0] = true;
                        if (!courier.getNavigation().isDone()
                              && courier.blockPosition().distSqr(builderPos) > 25)
                        {
                            courierNavigatedToBuilderWithStone[0] = true;
                        }
                    }
                }
            }
            if (cobblestoneDeliveryToken[0] != null)
            {
                final IRequest<?> deliveryRequest = colony.getRequestManager().getRequestForToken(cobblestoneDeliveryToken[0]);
                if (deliveryRequest != null)
                {
                    if (courier.blockPosition().distSqr(cobblestoneRackPos) <= pickupReach * pickupReach)
                    {
                        courierReachedCobblestoneRack[0] = true;
                    }
                    if (countItem(courier, Items.COBBLESTONE) > 0)
                    {
                        courierPickedUpCobblestone[0] = true;
                        if (!courier.getNavigation().isDone()
                              && courier.blockPosition().distSqr(builderPos) > 25)
                        {
                            courierNavigatedToBuilderWithCobblestone[0] = true;
                        }
                    }
                }
            }
            if (stoneStackRequest[0] != null && stoneStackRequest[0].getState() == RequestState.COMPLETED)
            {
                courierDeliveredStone[0] = true;
                if (courier.blockPosition().distSqr(builderPos) <= 25)
                {
                    courierReachedBuilderWithStone[0] = true;
                }
            }
            if (cobblestoneStackRequest[0] != null
                  && cobblestoneStackRequest[0].getState() == RequestState.COMPLETED)
            {
                courierDeliveredCobblestone[0] = true;
                if (courier.blockPosition().distSqr(builderPos) <= 25)
                {
                    courierReachedBuilderWithCobblestone[0] = true;
                }
            }
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Builder end-to-end citizen did not reach ACTIVE_SERVER: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenAI().getState() == CitizenAIState.WORKING,
              "Builder end-to-end citizen did not enter WORKING: " + entity.getCitizenAI().getState());
            final java.util.List<BlockPos> missingBlocks = new java.util.ArrayList<>();
            for (int x = 13; x < 30; x++)
            {
                final BlockPos target = builderPos.offset(x, 0, 0);
                final boolean placed = x == 13
                  ? level.getBlockState(target).is(Blocks.STONE)
                  : x == 14
                    ? level.getBlockState(target).is(Blocks.COBBLESTONE)
                    : level.getBlockState(target).is(Blocks.OAK_LEAVES);
                if (!placed)
                {
                    missingBlocks.add(target);
                }
            }
            helper.assertTrue(missingBlocks.isEmpty(),
              "Builder did not place the complete work-order blueprint; missing=" + missingBlocks
                + "; worker=" + entity.blockPosition() + "; workerAI="
                + entity.getCitizenJobHandler().getWorkAI().getState()
                + "; orderClaimed=" + order.isClaimedBy(citizen)
                + "; observedNavigation=" + observedNavigation[0]
                + "; observedConstructionRange=" + observedConstructionRange[0]);
            helper.assertTrue(observedAutomaticClaim[0],
              "Builder completed the construction without automatically claiming the registered work order");
            helper.assertTrue(observedNavigation[0],
              "Builder completed the construction without requesting a navigation path to the work site");
            helper.assertTrue(observedConstructionRange[0],
              "Builder completed the construction without entering construction range");
            helper.assertTrue(requestSubmitted[0],
              "Builder completed the work order without requesting its required stone and cobblestone");
            helper.assertTrue(stoneStackRequest[0] != null && cobblestoneStackRequest[0] != null,
              "Builder did not request both construction materials through its resource bucket");
            helper.assertTrue(courierDeliveredStone[0] && courierDeliveredCobblestone[0],
              "Courier did not complete both material requests; stone=" + courierDeliveredStone[0]
                + "; cobblestone=" + courierDeliveredCobblestone[0]);
            helper.assertTrue(courierReachedStoneRack[0] && courierReachedCobblestoneRack[0]
                  && courierPickedUpStone[0] && courierPickedUpCobblestone[0],
              "Courier did not navigate to both Warehouse racks and collect both materials; pos="
                + "reachedStone=" + courierReachedStoneRack[0] + "; reachedCobble=" + courierReachedCobblestoneRack[0]
                + "; pickedStone=" + courierPickedUpStone[0] + "; pickedCobble=" + courierPickedUpCobblestone[0] + "; pos="
                + courier.blockPosition() + "; stoneRack=" + rackPos + "; cobblestoneRack=" + cobblestoneRackPos
                + "; stoneInventory="
                + countItem(courier, Items.STONE) + "; cobblestoneInventory="
                + countItem(courier, Items.COBBLESTONE));
            helper.assertTrue(courierNavigatedToBuilderWithStone[0] && courierNavigatedToBuilderWithCobblestone[0]
                  && courierReachedBuilderWithStone[0] && courierReachedBuilderWithCobblestone[0],
              "Courier did not navigate both requested materials to the Builder; pos="
                + courier.blockPosition() + "; builder=" + builderPos + "; navigationDone="
                + courier.getNavigation().isDone() + "; destination=" + courier.getNavigation().getDestination());
            helper.assertTrue(stoneDeliveryToken[0] != null && cobblestoneDeliveryToken[0] != null
                  && !courierJob.getTaskQueue().contains(stoneDeliveryToken[0])
                  && !courierJob.getTaskQueue().contains(cobblestoneDeliveryToken[0]),
              "Courier retained a completed Builder delivery task");
            helper.assertTrue(stoneRack.getCount(new ItemStack(Items.STONE), true, false) == 15,
              "Courier did not decrement the stone rack by the delivered stone");
            helper.assertTrue(cobblestoneRack.getCount(new ItemStack(Items.COBBLESTONE), true, false) == 15,
              "Courier did not decrement the cobblestone rack by the delivered cobblestone");
            helper.assertTrue(!job.hasWorkOrder(), "Builder did not clear its completed work order; id=" + job.getWorkOrderId()
              + "; workOrder=" + job.getWorkOrder()
              + "; managerOrder=" + colony.getWorkManager().getWorkOrder(order.getID())
              + "; state=" + entity.getCitizenJobHandler().getWorkAI().getState()
              + "; worker=" + entity.blockPosition()
              + "; planner=" + getBuilderPlannerDebugSummary(entity.getCitizenJobHandler().getWorkAI()));
            helper.assertTrue(colony.getWorkManager().getWorkOrder(order.getID()) == null,
              "Builder did not remove the completed work order from the colony manager");
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void builderCompletesMultiStageBlueprint(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos relativeBuildTarget = new BlockPos(15, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        final BlockPos buildTarget = helper.absolutePos(relativeBuildTarget);
        for (int x = 0; x <= 18; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);
        level.setBlock(buildTarget, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(buildTarget.above(), Blocks.AIR.defaultBlockState(), 3);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Builder Placement GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder placement fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Builder placement fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Builder placement fixture did not create a builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registered instanceof BuildingBuilder,
          "Builder placement fixture registered the wrong building implementation: " + registered);
        final BuildingBuilder builder = (BuildingBuilder) registered;
        helper.assertTrue(builder.getBuildingLevel() >= 1,
          "Builder placement fixture did not resolve its level-one blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, builderPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Builder placement fixture could not create a live builder citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null, "Builder placement worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Builder placement worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobBuilder,
          "Builder placement assignment did not create the builder job");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null && !job.hasWorkOrder(),
          "Builder placement job unexpectedly started with a work order");

        final WorkOrderBuilding order = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "Builder placement order did not receive a persistent id");
        helper.assertTrue(order.canBeMadeBy(job), "Builder placement order rejected the assigned builder job");
        builder.searchWorkOrder();
        helper.assertTrue(job.hasWorkOrder() && job.getWorkOrder() == order,
          "Builder placement builder did not select the registered work order");
        helper.assertTrue(order.isClaimedBy(citizen),
          "Builder placement builder did not persist the work-order claim");

        final AbstractEntityCitizen builderCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < builderCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            builderCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        builderCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE));
        builderCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.TORCH));

        final Blueprint placementBlueprint = new Blueprint((short) 1, (short) 2, (short) 1);
        placementBlueprint.setName("fabric-builder-multistage-test");
        placementBlueprint.addBlockState(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        placementBlueprint.addBlockState(new BlockPos(0, 1, 0), Blocks.TORCH.defaultBlockState());
        placementBlueprint.setCachePrimaryOffset(BlockPos.ZERO);
        final TestBuilderAI placementAI = new TestBuilderAI(job);
        final BuildingStructureHandler<JobBuilder, BuildingBuilder> structure = new BuildingStructureHandler<>(
          level,
          buildTarget,
          placementBlueprint,
          new PlacementSettings(),
          placementAI,
          new BuildingStructureHandler.Stage[] {
            BuildingStructureHandler.Stage.BUILD_SOLID,
            BuildingStructureHandler.Stage.DECORATE});
        placementAI.attach(structure);

        // A new stage has no saved cursor. It still has to route to its first real operation.
        builderCitizen.setPos(buildTarget.getX() - 9.5D, buildTarget.getY(), buildTarget.getZ() + 0.5D);
        placementAI.setWorkFrom(builderCitizen.blockPosition());
        placementAI.step();
        helper.assertTrue(level.getBlockState(buildTarget).isAir() && countItem(builderCitizen, Items.STONE) == 1,
          "First operation built or charged the worker outside working range");
        helper.assertTrue(structure.getStage() == BuildingStructureHandler.Stage.BUILD_SOLID,
          "Moving to a target advanced the structure stage");
        builderCitizen.setPos(buildTarget.getX() - 1.5D, buildTarget.getY(), buildTarget.getZ() + 0.5D);
        placementAI.step();
        helper.assertTrue(level.getBlockState(buildTarget).is(Blocks.STONE) && countItem(builderCitizen, Items.STONE) == 0,
          "The first real operation did not resume after arrival");
        builderCitizen.setPos(buildTarget.getX() - 9.5D, buildTarget.getY(), buildTarget.getZ() + 0.5D);
        placementAI.step();
        placementAI.step();
        helper.assertTrue(level.getBlockState(buildTarget.above()).isAir() && countItem(builderCitizen, Items.TORCH) == 1,
          "The first decoration bypassed movement after a stage change");
        builderCitizen.setPos(buildTarget.getX() - 1.5D, buildTarget.getY(), buildTarget.getZ() + 0.5D);
        for (int i = 0; i < 12 && structure.getStage() != null; i++)
        {
            placementAI.step();
        }

        helper.assertTrue(level.getBlockState(buildTarget).is(Blocks.STONE),
          "Builder BUILD_SOLID stage did not place the requested block");
        helper.assertTrue(level.getBlockState(buildTarget.above()).is(Blocks.TORCH),
          "Builder DECORATE stage did not place the requested torch"
            + "; handlerStage=" + structure.getStage()
            + "; progress=" + placementAI.getProgressPos()
            + "; worker=" + builderCitizen.blockPosition()
            + "; navigationPath=" + builderCitizen.getNavigation().getPath()
            + "; planner=" + placementAI.getPlannerDebugSummary());
        helper.assertTrue(countItem(builderCitizen, Items.STONE) == 0,
          "Builder BUILD_SOLID stage did not consume the required block item");
        helper.assertTrue(countItem(builderCitizen, Items.TORCH) == 0,
          "Builder DECORATE stage did not consume the required torch");
        helper.assertTrue(structure.getStage() == null,
          "Builder structure handler did not finish all placement stages");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 400)
    public void citizenRunsAssignedWorkerAI(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        for (int x = 0; x <= 14; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Citizen AI GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Citizen AI fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Citizen AI fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Citizen AI fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Citizen AI fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registered instanceof BuildingBuilder,
          "Citizen AI fixture registered the wrong building implementation: " + registered);
        final BuildingBuilder builder = (BuildingBuilder) registered;
        helper.assertTrue(builder.getBuildingLevel() >= 1,
          "Citizen AI fixture did not resolve its level-one Builder blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, builderPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Citizen AI fixture could not create a live citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null && workerModule.assignCitizen(citizen),
          "Citizen AI fixture could not assign the Builder citizen");
        helper.assertTrue(citizen.getJob() instanceof JobBuilder,
          "Citizen AI fixture assignment did not create a Builder job");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        helper.assertTrue(entity.getCitizenJobHandler().getWorkAI() instanceof EntityAIStructureBuilder,
          "Citizen AI fixture assignment did not create the Builder worker AI");
        citizen.setWorking(true);

        helper.runAfterDelay(260, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Citizen entity did not reach ACTIVE_SERVER through normal entity ticks: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenAI().getState() == CitizenAIState.WORKING,
              "Citizen high-level AI did not enter WORKING: " + entity.getCitizenAI().getState());
            helper.assertTrue(entity.getCitizenJobHandler().getWorkAI().getState() != null,
              "Citizen high-level AI did not tick the assigned worker AI");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 900)
    public void citizenBuilderUsesNavigationForConstructionSite(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(8, 1, 2);
        final BlockPos relativeStart = new BlockPos(3, 1, 5);
        final BlockPos relativeBuildTarget = new BlockPos(18, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        final BlockPos start = helper.absolutePos(relativeStart);
        final BlockPos buildTarget = helper.absolutePos(relativeBuildTarget);
        for (int x = 0; x <= 22; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);
        helper.setBlock(relativeBuildTarget, Blocks.AIR);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Builder Navigation GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder navigation fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Builder navigation fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Builder navigation fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Builder navigation fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registeredBuilder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registeredBuilder instanceof BuildingBuilder,
          "Builder navigation fixture registered the wrong worker building: " + registeredBuilder);
        final BuildingBuilder builder = (BuildingBuilder) registeredBuilder;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, start);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Builder navigation fixture could not create a live citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null && workerModule.assignCitizen(citizen),
          "Builder navigation fixture could not assign the Builder citizen");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null, "Builder navigation fixture did not create a Builder job");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        helper.assertTrue(entity.getCitizenJobHandler().getWorkAI() instanceof EntityAIStructureBuilder,
          "Builder navigation fixture did not retain the assigned Builder AI");
        final EntityAIStructureBuilder builderAI = (EntityAIStructureBuilder) entity.getCitizenJobHandler().getWorkAI();
        citizen.setWorking(true);

        // The complete server suite can leave the entity bootstrap a few
        // ticks behind while the shared GameTest world is restoring colonies.
        // Keep this navigation assertion deterministic without changing its
        // actual worker-AI path.
        helper.runAfterDelay(260, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Builder citizen did not reach ACTIVE_SERVER before construction navigation: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenAI().getState() == CitizenAIState.WORKING,
              "Builder citizen did not enter WORKING before construction navigation: "
                + entity.getCitizenAI().getState());
            // The real Builder arrival method applies its own 2D Manhattan work range,
            // which is intentionally not a 3D radius around the target block.
            helper.succeedWhen(() ->
            {
                helper.assertTrue(builderAI.walkToConstructionSite(buildTarget),
                  "Builder citizen did not reach the construction-site range: position=" + entity.blockPosition()
                    + "; navigationDone=" + entity.getNavigation().isDone()
                    + "; destination=" + entity.getNavigation().getDestination()
                    + "; path=" + entity.getNavigation().getPath());
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BUILDER_TEST_BATCH, timeoutTicks = 1000)
    public void citizenBuilderExecutesAssignedStructureStep(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos relativeStart = new BlockPos(3, 1, 5);
        final BlockPos relativeBuildTarget = new BlockPos(15, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        final BlockPos start = helper.absolutePos(relativeStart);
        final BlockPos buildTarget = helper.absolutePos(relativeBuildTarget);
        for (int x = 0; x <= 22; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);
        helper.setBlock(relativeBuildTarget, Blocks.AIR);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Builder Structure Step GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Builder structure-step fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Builder structure-step fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Builder structure-step fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Builder structure-step fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registeredBuilder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registeredBuilder instanceof BuildingBuilder,
          "Builder structure-step fixture registered the wrong worker building: " + registeredBuilder);
        final BuildingBuilder builder = (BuildingBuilder) registeredBuilder;
        // Keep the complete level-one Builder blueprint footprint inside the colony claim.
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, start);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Builder structure-step fixture could not create a live citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null && workerModule.assignCitizen(citizen),
          "Builder structure-step fixture could not assign the Builder citizen");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null, "Builder structure-step fixture did not create a Builder job");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        helper.assertTrue(entity.getCitizenJobHandler().getWorkAI() instanceof EntityAIStructureBuilder,
          "Builder structure-step fixture did not retain the assigned Builder AI");
        final EntityAIStructureBuilder builderAI = (EntityAIStructureBuilder) entity.getCitizenJobHandler().getWorkAI();
        citizen.setWorking(true);

        helper.runAfterDelay(160, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Builder structure-step citizen did not reach ACTIVE_SERVER: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenAI().getState() == CitizenAIState.WORKING,
              "Builder structure-step citizen did not enter WORKING: " + entity.getCitizenAI().getState());

            // The work-order validator checks every chunk touched by the real
            // Builder blueprint. Re-apply the claim around the order origin
            // after the delayed citizen bootstrap so pending chunk storage has
            // been materialized before the order is added.
            ChunkDataHelper.staticClaimInRange(colony.getID(), true, builderPos, 4, level, true);
            final WorkOrderBuilding order = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
            colony.getWorkManager().addWorkOrder(order, false);
            helper.assertTrue(order.getID() > 0,
              "Builder structure-step order was not persisted by the WorkManager");
            helper.assertTrue(order.canBeMadeBy(job), "Builder structure-step order rejected the assigned job");
            job.setWorkOrder(order);
            order.setClaimedBy(citizen);
            helper.assertTrue(job.hasWorkOrder() && job.getWorkOrder() == order,
              "Builder structure-step order was not attached to the assigned citizen");

            final AbstractEntityCitizen builderCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
            for (int slot = 0; slot < builderCitizen.getInventoryCitizen().getSlots(); slot++)
            {
                builderCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
            }
            builderCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE));

            final Blueprint structureBlueprint = new Blueprint((short) 1, (short) 1, (short) 1);
            structureBlueprint.setName("fabric-builder-live-structure-step-test");
            structureBlueprint.addBlockState(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            structureBlueprint.setCachePrimaryOffset(BlockPos.ZERO);
            final BuildingStructureHandler<JobBuilder, BuildingBuilder> structure = new BuildingStructureHandler<>(
              level,
              buildTarget,
              structureBlueprint,
              new PlacementSettings(),
              builderAI,
              new BuildingStructureHandler.Stage[] {BuildingStructureHandler.Stage.BUILD_SOLID});
            job.setBlueprint(structureBlueprint);
            order.setRequested(true);
            builderAI.setStructurePlacer(structure);
            builder.setProgressPos(null, BuildingStructureHandler.Stage.BUILD_SOLID);
            builderAI.resetAI();

            helper.succeedWhen(() ->
            {
                helper.assertTrue(level.getBlockState(buildTarget).is(Blocks.STONE),
                  "Assigned Builder AI did not place the construction block: state=" + builderAI.getState()
                    + "; position=" + entity.blockPosition()
                    + "; workOrder=" + job.hasWorkOrder()
                    + "; blueprint=" + job.hasBlueprint()
                    + "; stage=" + structure.getStage()
                    + "; navigationDone=" + entity.getNavigation().isDone()
                    + "; destination=" + entity.getNavigation().getDestination());
                helper.assertTrue(countItem(builderCitizen, Items.STONE) == 0,
                  "Assigned Builder AI placed the block without consuming its material");
                helper.assertTrue(structure.getStage() == null,
                  "Assigned Builder AI did not finish the live structure handler");
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 1500)
    public void citizenNavigationUsesColonyBackedEntity(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeStart = new BlockPos(3, 1, 3);
        final BlockPos relativeTarget = new BlockPos(10, 1, 3);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos start = helper.absolutePos(relativeStart);
        final BlockPos target = helper.absolutePos(relativeTarget);
        for (int x = 0; x <= 14; x++)
        {
            for (int z = 0; z <= 6; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Citizen Navigation GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Citizen navigation fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Citizen navigation fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Citizen navigation fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, start);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Citizen navigation fixture could not create a live colony citizen");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        helper.runAfterDelay(120, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Colony citizen did not reach ACTIVE_SERVER before navigation: "
                + entity.getEntityStateController().getState());
            final PathResult<? extends IPathJob> pathResult = entity.getNavigation()
              .moveToXYZ(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, 1.0D);
            helper.assertTrue(pathResult != null, "Colony-backed navigation did not create a path request");
            entity.getCitizenAI().setCurrentDelay(600);
            helper.succeedWhen(() ->
            {
                if (pathResult.getStatus() != PathFindingStatus.COMPLETE)
                {
                    entity.getCitizenAI().setCurrentDelay(600);
                }
                helper.assertTrue(pathResult.getStatus() == PathFindingStatus.COMPLETE,
                  "Colony-backed navigation did not complete: status=" + pathResult.getStatus()
                    + "; computing=" + pathResult.isCalculatingPath()
                    + "; destination=" + entity.getNavigation().getDestination()
                    + "; position=" + entity.blockPosition()
                    + "; pathLength=" + (pathResult.hasPath() ? pathResult.getPathLength() : -1)
                    + "; nextNode=" + (pathResult.hasPath() ? pathResult.getPath().getNextNodeIndex() : -1)
                    + "; pathEnd=" + (pathResult.hasPath() ? pathResult.getPath().getEndNode() : null)
                    + "; ticks=" + entity.getTicksExisted());
                helper.assertTrue(pathResult.isPathReachingDestination(),
                  "Colony-backed navigation completed without reaching its target");
                helper.assertTrue(entity.blockPosition().distManhattan(target) <= 2,
                  "Colony citizen stopped too far from the navigation target: " + entity.blockPosition()
                    + "; target=" + target
                    + "; pathEnd=" + (pathResult.hasPath() ? pathResult.getPath().getEndNode() : null));
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 800)
    public void citizenNavigationRoutesAroundSolidBarrier(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeStart = new BlockPos(3, 1, 4);
        final BlockPos relativeTarget = new BlockPos(12, 1, 4);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos start = helper.absolutePos(relativeStart);
        final BlockPos target = helper.absolutePos(relativeTarget);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        for (int z = 2; z <= 6; z++)
        {
            helper.setBlock(new BlockPos(7, 1, z), Blocks.STONE);
            helper.setBlock(new BlockPos(7, 2, z), Blocks.STONE);
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Citizen Barrier Navigation GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Citizen barrier navigation fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Citizen barrier navigation fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Citizen barrier navigation fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, start);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Citizen barrier navigation fixture could not create a live colony citizen");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        helper.runAfterDelay(120, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Colony citizen did not reach ACTIVE_SERVER before barrier navigation: "
                + entity.getEntityStateController().getState());
            final PathResult<? extends IPathJob> pathResult = entity.getNavigation()
              .moveToXYZ(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, 1.0D);
            helper.assertTrue(pathResult != null, "Colony-backed barrier navigation did not create a path request");
            entity.getCitizenAI().setCurrentDelay(600);
            helper.succeedWhen(() ->
            {
                helper.assertTrue(pathResult.getStatus() == PathFindingStatus.COMPLETE,
                  "Colony-backed barrier navigation did not complete: status=" + pathResult.getStatus()
                    + "; computing=" + pathResult.isCalculatingPath()
                    + "; position=" + entity.blockPosition()
                    + "; pathLength=" + (pathResult.hasPath() ? pathResult.getPathLength() : -1)
                    + "; nextNode=" + (pathResult.hasPath() ? pathResult.getPath().getNextNodeIndex() : -1)
                    + "; pathEnd=" + (pathResult.hasPath() ? pathResult.getPath().getEndNode() : null));
                helper.assertTrue(pathResult.isPathReachingDestination(),
                  "Colony-backed barrier navigation completed without reaching its target");
                helper.assertTrue(entity.blockPosition().distManhattan(target) <= 2,
                  "Colony citizen stopped too far after barrier navigation: " + entity.blockPosition()
                    + "; target=" + target);
                boolean detoured = false;
                if (pathResult.hasPath())
                {
                    for (int i = 0; i < pathResult.getPath().getNodeCount(); i++)
                    {
                        final Node node = pathResult.getPath().getNode(i);
                        if (node.z != start.getZ())
                        {
                            detoured = true;
                            break;
                        }
                    }
                }
                helper.assertTrue(detoured,
                  "Colony-backed barrier navigation did not use a detour: pathEnd="
                    + (pathResult.hasPath() ? pathResult.getPath().getEndNode() : null));
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void residenceAssignsHomeToCitizen(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeResidence = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos residencePos = helper.absolutePos(relativeResidence);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeResidence, ModBlocks.blockHutHome);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Residence GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Residence fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Residence fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity residenceEntity = level.getBlockEntity(residencePos);
        helper.assertTrue(residenceEntity instanceof TileEntityColonyBuilding,
          "Residence fixture did not create a colony-building block entity");
        final TileEntityColonyBuilding residenceHut = (TileEntityColonyBuilding) residenceEntity;
        residenceHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        residenceHut.setBlueprintPath("fundamentals/house1.blueprint");
        residenceHut.setSchematicName("house1");
        final IBuilding residence = colony.getBuildingManager().addNewBuilding(residenceHut, level);
        helper.assertTrue(residence != null && residence.hasModule(LivingBuildingModule.class),
          "Residence fixture did not register its living module: " + residence);
        helper.assertTrue(residence.getBuildingLevel() >= 1,
          "Residence fixture did not resolve its level-one house blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, residencePos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Residence fixture could not create a live citizen");
        final LivingBuildingModule livingModule = residence.getFirstModuleOccurance(LivingBuildingModule.class);
        helper.assertTrue(livingModule.assignCitizen(citizen),
          "Residence living module rejected the citizen assignment");
        helper.assertTrue(livingModule.hasAssignedCitizen(citizen),
          "Residence living module did not retain the assigned citizen");
        helper.assertTrue(citizen.getHomeBuilding() == residence,
          "Residence assignment did not update the citizen home building");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = HOUSING_TEST_BATCH, timeoutTicks = 200)
    public void automaticHousingCapturesUnassignedCitizen(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeResidence = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos residencePos = helper.absolutePos(relativeResidence);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeResidence, ModBlocks.blockHutHome);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Automatic Housing GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Automatic-housing fixture colony was not created");
        helper.assertTrue(!colony.isManualHousing(), "Automatic-housing fixture unexpectedly started in manual mode");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Automatic-housing fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Automatic-housing fixture Town Hall was not registered");

        final BlockEntity residenceEntity = level.getBlockEntity(residencePos);
        helper.assertTrue(residenceEntity instanceof TileEntityColonyBuilding,
          "Automatic-housing fixture did not create a residence block entity");
        final TileEntityColonyBuilding residenceHut = (TileEntityColonyBuilding) residenceEntity;
        residenceHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        residenceHut.setBlueprintPath("fundamentals/house1.blueprint");
        residenceHut.setSchematicName("house1");
        final IBuilding residence = colony.getBuildingManager().addNewBuilding(residenceHut, level);
        helper.assertTrue(residence != null && residence.hasModule(LivingBuildingModule.class),
          "Automatic-housing fixture did not register its living module: " + residence);
        helper.assertTrue(residence.getBuildingLevel() >= 1,
          "Automatic-housing fixture did not resolve its level-one house blueprint");
        final LivingBuildingModule livingModule = residence.getFirstModuleOccurance(LivingBuildingModule.class);
        helper.assertTrue(livingModule.getHiringMode() == HiringMode.DEFAULT,
          "Automatic-housing fixture residence did not keep DEFAULT hiring mode");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, residencePos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Automatic-housing fixture could not create a live citizen");
        // Keep the colony's initial move-in loop from creating a second citizen and filling the one-slot house
        // before this fixture observes the automatic housing pass.
        colony.setMoveIn(false);
        helper.assertTrue(citizen.getHomeBuilding() == null,
          "Automatic-housing fixture citizen already had a home before the housing tick");
        helper.assertTrue(livingModule.getAssignedCitizen().isEmpty(),
          "Automatic-housing fixture residence was already occupied before the housing tick");

        // Isolate the upstream housing rule from the shared GameTest chunk/subscriber lifecycle.
        // The normal colony slow-tick bridge is exercised by the end-to-end sleep and worker tests.
        livingModule.onColonyTick(colony);
        helper.assertTrue(citizen.getHomeBuilding() == residence,
          "Automatic housing did not assign the unassigned citizen to the residence: home="
            + citizen.getHomeBuilding() + "; assigned=" + livingModule.getAssignedCitizen().size()
            + "; max=" + livingModule.getModuleMax() + "; citizens=" + colony.getCitizenManager().getCitizens().size()
            + "; registered=" + (colony.getBuildingManager().getBuilding(residencePos) == residence));
        helper.assertTrue(livingModule.hasAssignedCitizen(citizen),
          "Automatic housing did not retain the citizen in the living module");
        helper.assertTrue(livingModule.getAssignedCitizen().size() == 1,
          "Automatic housing assigned an unexpected number of residents: "
            + livingModule.getAssignedCitizen().size());
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = SLEEP_TEST_BATCH, timeoutTicks = 1200)
    public void assignedCitizenSleepsAndWakesAtResidence(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeResidence = new BlockPos(10, 1, 2);
        final BlockPos relativeBedHead = new BlockPos(10, 1, 3);
        final BlockPos relativeBedFoot = new BlockPos(10, 1, 4);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos residencePos = helper.absolutePos(relativeResidence);
        final BlockPos bedHead = helper.absolutePos(relativeBedHead);
        final BlockPos bedFoot = helper.absolutePos(relativeBedFoot);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeResidence, ModBlocks.blockHutHome);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Residence Sleep GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Residence-sleep fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Residence-sleep fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Residence-sleep fixture Town Hall was not registered");

        final BlockEntity residenceEntity = level.getBlockEntity(residencePos);
        helper.assertTrue(residenceEntity instanceof TileEntityColonyBuilding,
          "Residence-sleep fixture did not create a residence block entity");
        final TileEntityColonyBuilding residenceHut = (TileEntityColonyBuilding) residenceEntity;
        residenceHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        residenceHut.setBlueprintPath("fundamentals/house1.blueprint");
        residenceHut.setSchematicName("house1");
        final IBuilding residence = colony.getBuildingManager().addNewBuilding(residenceHut, level);
        helper.assertTrue(residence != null && residence.hasModule(LivingBuildingModule.class),
          "Residence-sleep fixture did not register its living module: " + residence);
        helper.assertTrue(residence.getBuildingLevel() >= 1,
          "Residence-sleep fixture did not resolve its level-one house blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final BlockState bedHeadState = Blocks.RED_BED.defaultBlockState()
          .setValue(BedBlock.FACING, Direction.NORTH)
          .setValue(BedBlock.PART, BedPart.HEAD)
          .setValue(BedBlock.OCCUPIED, false);
        final BlockState bedFootState = bedHeadState.setValue(BedBlock.PART, BedPart.FOOT);
        helper.setBlock(relativeBedHead, bedHeadState);
        helper.setBlock(relativeBedFoot, bedFootState);
        residence.registerBlockPosition(bedHeadState, bedHead, level);
        final BedHandlingModule bedModule = residence.getFirstModuleOccurance(BedHandlingModule.class);
        helper.assertTrue(bedModule != null && bedModule.getRegisteredBlocks().contains(bedHead),
          "Residence-sleep fixture did not register the residence bed");

        // Start at the registered bed so this fixture isolates the sleep/wake
        // state machine from the shared-suite pathfinding backlog. Navigation
        // itself is covered by the dedicated citizen movement tests.
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, bedHead);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Residence-sleep fixture could not create a live citizen");
        final LivingBuildingModule livingModule = residence.getFirstModuleOccurance(LivingBuildingModule.class);
        helper.assertTrue(livingModule.assignCitizen(citizen),
          "Residence-sleep fixture rejected the citizen assignment");
        helper.assertTrue(citizen.getHomeBuilding() == residence,
          "Residence-sleep fixture did not update the citizen home building");
        final EntityCitizen entity = (EntityCitizen) citizen.getEntity().get();
        level.setDayTime(12600L);

        // The full server batch can delay the citizen's pathfinding worker
        // while other restored colonies are ticking. Give FIND_BED enough
        // time to complete before asserting the sleep state.
        helper.runAfterDelay(600, () ->
        {
            helper.assertTrue(entity.getEntityStateController().getState() == EntityState.ACTIVE_SERVER,
              "Residence citizen did not reach ACTIVE_SERVER before sleeping: "
                + entity.getEntityStateController().getState());
            helper.assertTrue(entity.getCitizenSleepHandler().isAsleep(),
              "Residence citizen high-level sleep state did not put the citizen to bed: "
                + entity.getCitizenAI().getState());
            helper.assertTrue(citizen.getBedPos().equals(bedHead),
              "Residence citizen recorded the wrong bed: " + citizen.getBedPos() + "; expected=" + bedHead);
            helper.assertTrue(level.getBlockState(bedHead).getValue(BedBlock.OCCUPIED),
              "Residence citizen did not mark the assigned bed occupied");
            helper.assertTrue(entity.getCitizenAI().getState() == com.minecolonies.coremod.entity.ai.minimal.EntityAISleep.SleepState.SLEEPING,
              "Resident is still trying to enter the same bed");
            final var visitor = colony.getCitizenManager().spawnOrCreateCitizen(null, level, bedHead.east(2)).getEntity().orElseThrow();
            helper.assertTrue(!visitor.getCitizenSleepHandler().trySleep(bedHead), "A second sleeper took an occupied bed");
            final BlockPos other = bedHead.east(2);
            level.setBlock(other, bedHeadState, 2);
            level.setBlock(other.south(), bedFootState, 2);
            residence.registerBlockPosition(bedHeadState, other, level);
            helper.assertTrue(visitor.getCitizenSleepHandler().trySleep(other), "Second bed was unavailable");
            visitor.stopSleeping();
            residence.onWakeUp();
            helper.assertTrue(!visitor.isSleeping() && !level.getBlockState(other).getValue(BedBlock.OCCUPIED)
                  && !level.getBlockState(other.south()).getValue(BedBlock.OCCUPIED)
                  && level.getBlockState(bedHead).getValue(BedBlock.OCCUPIED) && level.getBlockState(bedFoot).getValue(BedBlock.OCCUPIED),
              "Waking a neighbor released the wrong bed");
            level.setDayTime(0L);
            // While sleeping the high-level AI intentionally rechecks the time every 15 seconds.
            helper.startSequence().thenExecuteAfter(360, () ->
            {
                helper.assertTrue(!entity.getCitizenSleepHandler().isAsleep(),
                  "Residence citizen did not wake during daytime");
                helper.assertTrue(!citizen.getBedPos().equals(bedHead),
                  "Residence citizen kept the sleeping bed after waking: " + citizen.getBedPos());
                helper.assertTrue(!level.getBlockState(bedHead).getValue(BedBlock.OCCUPIED),
                  "Residence bed remained occupied after the citizen woke");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerAssignUnassignMessageUpdatesResidence(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeResidence = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos residencePos = helper.absolutePos(relativeResidence);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeResidence, ModBlocks.blockHutHome);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        helper.assertTrue(!owner.isCreative(), "C2S residence-assignment fixture owner remained creative");
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Residence Assignment Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S residence-assignment fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S residence-assignment fixture Town Hall did not create a block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S residence-assignment fixture Town Hall was not registered");

        final BlockEntity residenceEntity = level.getBlockEntity(residencePos);
        helper.assertTrue(residenceEntity instanceof TileEntityColonyBuilding,
          "C2S residence-assignment fixture did not create a residence block entity");
        final TileEntityColonyBuilding residenceHut = (TileEntityColonyBuilding) residenceEntity;
        residenceHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        residenceHut.setBlueprintPath("fundamentals/house1.blueprint");
        residenceHut.setSchematicName("house1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(residenceHut, level);
        helper.assertTrue(registered instanceof DefaultBuildingInstance,
          "C2S residence-assignment fixture registered the wrong building: " + registered);
        final DefaultBuildingInstance residence = (DefaultBuildingInstance) registered;
        final LivingBuildingModule livingModule = residence.getFirstModuleOccurance(LivingBuildingModule.class);
        helper.assertTrue(livingModule != null,
          "C2S residence-assignment fixture did not register its living module");
        helper.assertTrue(residence.getBuildingLevel() >= 1,
          "C2S residence-assignment fixture did not resolve its level-one house blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, residencePos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S residence-assignment fixture could not create a live citizen");
        helper.assertTrue(!livingModule.hasAssignedCitizen(citizen),
          "C2S residence-assignment fixture citizen was assigned before the packet route");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S residence-assignment fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, AssignUnassignMessage.class);
        helper.assertTrue(messageId > 0, "AssignUnassign message was not registered");
        final int assignCommunicationId = 0x4153484F;
        dispatchServerMessage(channel, server, owner, messageId, assignCommunicationId,
          new AssignUnassignMessage(colony.getDimension(), colony.getID(), residencePos,
            true, citizen.getId(), null));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(livingModule.hasAssignedCitizen(citizen),
              "AssignUnassign message did not assign the residence citizen");
            helper.assertTrue(citizen.getHomeBuilding() == residence,
              "AssignUnassign message did not update the citizen home building");
            helper.assertTrue(!channel.hasPendingMessage(assignCommunicationId),
              "AssignUnassign assignment envelope remained in the split-packet cache");
            dispatchServerMessage(channel, server, owner, messageId, assignCommunicationId + 1,
              new AssignUnassignMessage(colony.getDimension(), colony.getID(), residencePos, true, citizen.getId(), null));
            helper.assertTrue(citizen.getHomeBuilding() == residence && livingModule.hasAssignedCitizen(citizen),
              "Repeating the residence assignment evicted the current tenant");

            final int unassignCommunicationId = 0x41534855;
            dispatchServerMessage(channel, server, owner, messageId, unassignCommunicationId,
              new AssignUnassignMessage(colony.getDimension(), colony.getID(), residencePos,
                false, citizen.getId(), null));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!livingModule.hasAssignedCitizen(citizen),
                  "AssignUnassign message did not remove the residence citizen");
                helper.assertTrue(citizen.getHomeBuilding() == null,
                  "AssignUnassign message did not clear the citizen home building");
                helper.assertTrue(!channel.hasPendingMessage(unassignCommunicationId),
                  "AssignUnassign removal envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void warehouseRegistersCourierAndRequestResolvers(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeWarehouse = new BlockPos(10, 1, 2);
        final BlockPos relativeDeliveryman = new BlockPos(14, 1, 2);
        final BlockPos relativeRack = new BlockPos(16, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        final BlockPos deliverymanPos = helper.absolutePos(relativeDeliveryman);
        final BlockPos rackPos = helper.absolutePos(relativeRack);
        for (int x = 0; x <= 18; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);
        helper.setBlock(relativeDeliveryman, ModBlocks.blockHutDeliveryman);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Warehouse GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Warehouse fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Warehouse fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "Warehouse fixture did not create a warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding warehouseBuilding = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(warehouseBuilding instanceof BuildingWareHouse,
          "Warehouse fixture registered the wrong building implementation: " + warehouseBuilding);
        helper.assertTrue(warehouseBuilding.getBuildingLevel() >= 1,
          "Warehouse fixture did not resolve its level-one blueprint");
        helper.setBlock(relativeRack, ModBlocks.blockRack);
        final BlockEntity rackEntity = level.getBlockEntity(rackPos);
        helper.assertTrue(rackEntity instanceof TileEntityRack,
          "Warehouse fixture did not create a rack block entity");
        ((BuildingWareHouse) warehouseBuilding).registerBlockPosition(ModBlocks.blockRack, rackPos, level);

        final BlockEntity deliverymanEntity = level.getBlockEntity(deliverymanPos);
        helper.assertTrue(deliverymanEntity instanceof TileEntityColonyBuilding,
          "Warehouse fixture did not create a deliveryman block entity");
        final TileEntityColonyBuilding deliverymanHut = (TileEntityColonyBuilding) deliverymanEntity;
        deliverymanHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        deliverymanHut.setBlueprintPath("craftsmanship/storage/courier1.blueprint");
        deliverymanHut.setSchematicName("courier1");
        final IBuilding deliverymanBuilding = colony.getBuildingManager().addNewBuilding(deliverymanHut, level);
        helper.assertTrue(deliverymanBuilding instanceof BuildingDeliveryman,
          "Warehouse fixture registered the wrong deliveryman implementation: " + deliverymanBuilding);
        helper.assertTrue(deliverymanBuilding.getBuildingLevel() >= 1,
          "Warehouse fixture did not resolve its level-one courier blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, deliverymanPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Warehouse fixture could not create a live courier citizen");
        final WorkerBuildingModule courierWork = deliverymanBuilding.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.delivery.get());
        helper.assertTrue(courierWork instanceof DeliverymanAssignmentModule,
          "Deliveryman worker module was not registered");
        helper.assertTrue(courierWork.assignCitizen(citizen),
          "Deliveryman worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobDeliveryman,
          "Deliveryman assignment did not create the deliveryman job");

        final CourierAssignmentModule couriers = warehouseBuilding.getFirstModuleOccurance(CourierAssignmentModule.class);
        final JobDeliveryman stationJob = citizen.getJob(JobDeliveryman.class);
        helper.assertTrue(stationJob.findWareHouse() == null && couriers.assignCitizen(citizen) && stationJob.findWareHouse() == warehouseBuilding,
          "Warehouse courier module failed to invalidate the unassigned worker lookup");
        helper.assertTrue(couriers.removeCitizen(citizen) && stationJob.findWareHouse() == null && couriers.assignCitizen(citizen)
            && stationJob.findWareHouse() == warehouseBuilding, "A courier kept the previous warehouse after reattachment");
        helper.assertTrue(couriers.hasAssignedCitizen(citizen),
          "Warehouse courier module did not retain the assigned deliveryman");
        helper.assertTrue(((BuildingWareHouse) warehouseBuilding).canAccessWareHouse(citizen),
          "Assigned deliveryman could not access the warehouse");

        final TileEntityWareHouse warehouseTile = (TileEntityWareHouse) ((BuildingWareHouse) warehouseBuilding).getTileEntity();
        helper.assertTrue(warehouseTile != null,
          "Warehouse building did not expose its warehouse tile entity");
        final AbstractEntityCitizen courier = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < courier.getInventoryCitizen().getSlots(); slot++)
        {
            courier.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        helper.assertTrue(((TileEntityRack) rackEntity).getFreeSlots() == ((TileEntityRack) rackEntity).getInventory().getSlots(),
          "A newly placed rack incorrectly reported no free slots");
        courier.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.WHEAT, 16));
        warehouseTile.dumpInventoryIntoWareHouse(courier.getInventoryCitizen());
        final TileEntityRack rack = (TileEntityRack) rackEntity;
        helper.assertTrue(courier.getInventoryCitizen().getStackInSlot(0).isEmpty(),
          "Warehouse dump did not remove the transferred stack from the courier");
        helper.assertTrue(rack.getCount(new ItemStack(Items.WHEAT), true, false) == 16,
          "Warehouse rack did not receive the courier stack");
        helper.assertTrue(warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.WHEAT), 16, true),
          "Warehouse lookup did not find the transferred stack");

        final java.util.Collection<IRequestResolver<?>> resolvers = warehouseBuilding.createResolvers();
        helper.assertTrue(resolvers.stream().anyMatch(resolver -> resolver instanceof WarehouseRequestResolver),
          "Warehouse request resolver was not registered");
        helper.assertTrue(resolvers.stream().anyMatch(resolver -> resolver instanceof DeliveryRequestResolver),
          "Warehouse delivery resolver was not registered");
        helper.assertTrue(resolvers.stream().anyMatch(resolver -> resolver instanceof PickupRequestResolver),
          "Warehouse pickup resolver was not registered");

        final BlockPos secondPos = new BlockPos(6, 1, 2);
        helper.setBlock(secondPos, ModBlocks.blockHutDeliveryman);
        final TileEntityColonyBuilding secondHut = (TileEntityColonyBuilding) level.getBlockEntity(helper.absolutePos(secondPos));
        secondHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        secondHut.setBlueprintPath("craftsmanship/storage/courier1.blueprint");
        secondHut.setSchematicName("courier1");
        final IBuilding secondOffice = colony.getBuildingManager().addNewBuilding(secondHut, level);
        final WorkerBuildingModule secondWork = secondOffice.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == ModJobs.delivery.get());
        final JobDeliveryman original = citizen.getJob(JobDeliveryman.class);
        final var previousAI = original.getWorkerAI();
        helper.assertTrue(previousAI != null, "Original worker AI missing");
        final var before = secondOffice.getAssignedCitizenSnapshot();
        final var first = original.getWorkBuilding();
        final var assignedBefore = first.getAssignedCitizenSnapshot();
        final var modules = first.getModuleSnapshot(WorkerBuildingModule.class);
        first.getModulesByType(WorkerBuildingModule.class).clear();
        first.getAllAssignedCitizen().clear();
        helper.assertTrue(before.isEmpty() && assignedBefore.contains(citizen) && first.getAssignedCitizenSnapshot() == assignedBefore
            && modules == first.getModuleSnapshot(WorkerBuildingModule.class) && modules.contains(courierWork),
          "A public copy modified a building snapshot");
        helper.assertTrue(!secondWork.removeCitizen(citizen) && citizen.getJob() == original && courierWork.hasAssignedCitizen(citizen),
          "Removal by an unrelated building fired the courier");
        helper.assertTrue(secondWork.assignCitizen(citizen) && !courierWork.hasAssignedCitizen(citizen) && secondWork.hasAssignedCitizen(citizen),
          "Transfer left two offices claiming the same worker");
        helper.assertTrue(before.isEmpty() && assignedBefore.contains(citizen) && !first.getAssignedCitizenSnapshot().contains(citizen)
            && secondOffice.getAssignedCitizenSnapshot().contains(citizen), "The roster did not change atomically at transfer");
        final JobDeliveryman moved = citizen.getJob(JobDeliveryman.class);
        helper.assertTrue(moved != null && moved != original && moved.getWorkBuilding() == secondOffice && moved.getTaskQueue().isEmpty(),
          "Transfer reused a detached request queue");
        final var assigned = citizen.getEntity().orElseThrow();
        final var replacementAI = moved.getWorkerAI();
        helper.assertTrue(replacementAI != null && original.getWorkerAI() == null
            && assigned.getEntityData().get(AbstractEntityCitizen.DATA_JOB).equals(ModJobs.delivery.get().getKey().toString()),
          "A detached job sees the new AI, or the client sees a stale job");
        original.onRemoval();
        for (int tick = 0; tick < 20; ++tick) previousAI.tick();
        helper.assertTrue(moved.getWorkerAI() == replacementAI && citizen.getJob() == moved && !courierWork.removeCitizen(citizen) && citizen.getJob() == moved,
          "A stale dismissal fired a new job");
        helper.assertTrue(secondWork.removeCitizen(citizen) && !secondWork.removeCitizen(citizen) && citizen.getJob() == null,
          "Repeated dismissal was not idempotent");
        helper.assertTrue(assigned.getCitizenJobHandler().getWorkAI() == null && assigned.getEntityData().get(AbstractEntityCitizen.DATA_JOB).isEmpty(),
          "Dismissal kept an AI or a client job id");
        helper.assertTrue(secondOffice.getAssignedCitizenSnapshot().isEmpty(), "An empty workplace still lists a dismissed worker");
        helper.succeed();
    }

    private static BuildingCook createPickupRestaurant(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Restaurant structure pack did not load");
        final BlockPos hutPos = new BlockPos(2, 1, 2);
        helper.setBlock(hutPos, ModBlocks.blockHutCook);
        final ServerLevel level = helper.getLevel();
        final IColony colony = IColonyManager.getInstance().createColony(level, helper.absolutePos(hutPos),
          helper.makeMockServerPlayerInLevel(), "Courier pickup test", Constants.STORAGE_STYLE);
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(helper.absolutePos(hutPos));
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.STORAGE_STYLE));
        hut.setBlueprintPath("fundamentals/cook1.blueprint");
        hut.setSchematicName("cook1");
        final BuildingCook restaurant = (BuildingCook) colony.getBuildingManager().addNewBuilding(hut, level);
        hut.setColony(colony);
        hut.setBuilding(restaurant);
        return restaurant;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_pickup_batch", timeoutTicks = 460)
    public void routinePickupKeepsRestaurantStockAndDispatchesOnceAfterReload(final GameTestHelper helper)
    {
        final BuildingCook restaurant = createPickupRestaurant(helper);
        final BlockPos rackPos = new BlockPos(3, 1, 2);
        helper.setBlock(rackPos, ModBlocks.blockRack);
        final TileEntityRack rack = (TileEntityRack) helper.getLevel().getBlockEntity(helper.absolutePos(rackPos));
        restaurant.registerBlockPosition(ModBlocks.blockRack, rack.getBlockPos(), helper.getLevel());
        final ItemListModule fuel = restaurant.getModuleMatching(ItemListModule.class,
          module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        fuel.addItem(new ItemStorage(new ItemStack(Items.COAL)));
        rack.getInventory().setStackInSlot(0, new ItemStack(Items.COOKED_BEEF, 32));
        rack.getInventory().setStackInSlot(1, new ItemStack(Items.COAL, 16));
        restaurant.getModule(BuildingModules.MIN_STOCK).addMinimumStock(new ItemStack(Items.STONE), 1);
        rack.getInventory().setStackInSlot(2, new ItemStack(Items.STONE, 40));
        restaurant.getTileEntity().getInventory().setStackInSlot(0, new ItemStack(Items.STONE, 24));
        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(!restaurant.createPickupRequest(2), "Reserved food, fuel and minimum stock triggered a pickup");
            rack.getInventory().setStackInSlot(2, new ItemStack(Items.STONE, 41));
            helper.assertTrue(restaurant.createPickupRequest(2), "Surplus across rack and hut failed to schedule a pickup");
            final long due = helper.getLevel().getGameTime() + 400;
            helper.assertTrue(restaurant.serializeNBT().getCompound("pendingPickupBatch").getLong("due") == due,
              "Routine pickup did not use the 400-tick production window");
            helper.startSequence().thenExecuteAfter(100, () ->
            {
                helper.assertTrue(restaurant.createPickupRequest(7), "Second production deposit could not join the batch");
                final CompoundTag saved = restaurant.serializeNBT();
                restaurant.deserializeNBT(saved);
                final CompoundTag pending = restaurant.serializeNBT().getCompound("pendingPickupBatch");
                helper.assertTrue(pending.getInt("priority") == 7 && pending.getLong("due") == due,
                  "A later deposit or save/reload changed the original deadline or lost the highest priority");
            });
            helper.startSequence().thenExecuteAfter(399, () ->
            {
                restaurant.onColonyTick(restaurant.getColony());
                helper.assertTrue(restaurant.getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, List.of()).isEmpty(),
                  "Routine pickup was dispatched before its original deadline");
            });
            helper.startSequence().thenExecuteAfter(401, () ->
            {
                restaurant.onColonyTick(restaurant.getColony());
                restaurant.onColonyTick(restaurant.getColony());
                final Collection<IToken<?>> requests = restaurant.getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, List.of());
                helper.assertTrue(requests.size() == 1, "Expected one pickup after reload and repeated ticks, got " + requests.size());
                final IRequest<?> request = restaurant.getColony().getRequestManager().getRequestForToken(requests.iterator().next());
                helper.assertTrue(request.getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup pickup
                    && pickup.getPriority() == 7, "The dispatched pickup lost its priority");
                helper.assertTrue(rack.getInventory().getStackInSlot(2).getCount() == 41
                    && restaurant.getTileEntity().getInventory().getStackInSlot(0).getCount() == 24,
                  "Pickup scheduling changed stock before the courier arrived");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_pickup_settings")
    public void routinePickupHonorsDisabledSettingAndDisappearingSurplus(final GameTestHelper helper)
    {
        final BuildingCook restaurant = createPickupRestaurant(helper);
        restaurant.getTileEntity().getInventory().setStackInSlot(0, new ItemStack(Items.GRAVEL));
        helper.assertTrue(restaurant.createPickupRequest(3), "Surplus failed to schedule a routine pickup");
        final CompoundTag saved = restaurant.serializeNBT();
        restaurant.alterPickUpPriority(-restaurant.getPickUpPriority());
        helper.assertTrue(!restaurant.serializeNBT().contains("pendingPickupBatch"), "Disabling pickups left the pending batch active");
        final CompoundTag disabledSave = saved.copy();
        disabledSave.putInt(NbtTagConstants.TAG_PRIO, 0);
        restaurant.deserializeNBT(disabledSave);
        helper.assertTrue(!restaurant.serializeNBT().contains("pendingPickupBatch") && !restaurant.createPickupRequest(3),
          "Loading an older disabled building revived its routine pickup");

        // Resume the saved batch after its deadline, with the original surplus already consumed.
        saved.getCompound("pendingPickupBatch").putLong("due", helper.getLevel().getGameTime());
        restaurant.deserializeNBT(saved);
        restaurant.getTileEntity().getInventory().setStackInSlot(0, ItemStack.EMPTY);
        restaurant.onColonyTick(restaurant.getColony());
        helper.assertTrue(!restaurant.serializeNBT().contains("pendingPickupBatch")
            && restaurant.getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, List.of()).isEmpty(),
          "Consumed surplus left a pending batch or created an empty trip");

        restaurant.getTileEntity().getInventory().setStackInSlot(0, new ItemStack(Items.GRAVEL));
        helper.assertTrue(restaurant.createPickupRequest(3) && restaurant.createPickupRequest(15),
          "An explicit pickup could not supersede the normal batch immediately");
        helper.assertTrue(!restaurant.serializeNBT().contains("pendingPickupBatch")
            && restaurant.getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, List.of()).size() == 1,
          "The immediate pickup left a second request pending");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void deliverymanMovesWarehouseStackIntoWorkerBuilding(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(6, 1, 2);
        final BlockPos relativeWarehouse = new BlockPos(10, 1, 2);
        final BlockPos relativeDeliveryman = new BlockPos(14, 1, 2);
        final BlockPos relativeRack = new BlockPos(16, 1, 2);
        final BlockPos relativeBuildTarget = new BlockPos(19, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        final BlockPos deliverymanPos = helper.absolutePos(relativeDeliveryman);
        final BlockPos rackPos = helper.absolutePos(relativeRack);
        final BlockPos buildTarget = helper.absolutePos(relativeBuildTarget);
        for (int x = 0; x <= 20; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);
        helper.setBlock(relativeDeliveryman, ModBlocks.blockHutDeliveryman);
        helper.setBlock(relativeRack, ModBlocks.blockRack);
        level.setBlock(buildTarget, Blocks.AIR.defaultBlockState(), 3);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Courier Delivery GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Courier delivery fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Courier delivery fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding townHallBuilding = colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "Courier delivery fixture did not create a builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registeredBuilder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registeredBuilder instanceof BuildingBuilder,
          "Courier delivery fixture registered the wrong worker building: " + registeredBuilder);
        final BuildingBuilder builder = (BuildingBuilder) registeredBuilder;

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "Courier delivery fixture did not create a warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding warehouseBuilding = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(warehouseBuilding instanceof BuildingWareHouse,
          "Courier delivery fixture registered the wrong warehouse implementation: " + warehouseBuilding);

        final BlockEntity deliverymanEntity = level.getBlockEntity(deliverymanPos);
        helper.assertTrue(deliverymanEntity instanceof TileEntityColonyBuilding,
          "Courier delivery fixture did not create a deliveryman block entity");
        final TileEntityColonyBuilding deliverymanHut = (TileEntityColonyBuilding) deliverymanEntity;
        deliverymanHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        deliverymanHut.setBlueprintPath("craftsmanship/storage/courier1.blueprint");
        deliverymanHut.setSchematicName("courier1");
        final IBuilding deliverymanBuilding = colony.getBuildingManager().addNewBuilding(deliverymanHut, level);
        helper.assertTrue(deliverymanBuilding instanceof BuildingDeliveryman,
          "Courier delivery fixture registered the wrong courier implementation: " + deliverymanBuilding);

        final BlockEntity rackEntity = level.getBlockEntity(rackPos);
        helper.assertTrue(rackEntity instanceof TileEntityRack,
          "Courier delivery fixture did not create a warehouse rack");
        ((BuildingWareHouse) warehouseBuilding).registerBlockPosition(ModBlocks.blockRack, rackPos, level);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData builderCitizenData = colony.getCitizenManager().spawnOrCreateCitizen(null, level, builderPos.above());
        helper.assertTrue(builderCitizenData != null && builderCitizenData.getEntity().isPresent(),
          "Courier delivery fixture could not create a builder citizen");
        final AbstractEntityCitizen builderCitizen = (AbstractEntityCitizen) builderCitizenData.getEntity().get();
        for (int slot = 0; slot < builderCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            builderCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        final WorkerBuildingModule builderWork = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(builderWork != null && builderWork.assignCitizen(builderCitizenData),
          "Courier delivery fixture could not assign the builder citizen");

        final JobBuilder builderJob = builderCitizenData.getJob(JobBuilder.class);
        final WorkOrderBuilding builderOrder = WorkOrderBuilding.create(WorkOrderType.BUILD, builder);
        colony.getWorkManager().addWorkOrder(builderOrder, false);
        builder.searchWorkOrder();
        helper.assertTrue(builderJob != null && builderJob.hasWorkOrder(),
          "Courier delivery fixture could not attach a Builder work order");
        final Blueprint resourceBlueprint = new Blueprint((short) 1, (short) 1, (short) 1);
        resourceBlueprint.setName("fabric-builder-request-materials-test");
        resourceBlueprint.addBlockState(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        resourceBlueprint.setCachePrimaryOffset(BlockPos.ZERO);
        final TestBuilderAI resourceAI = new TestBuilderAI(builderJob);
        final BuildingStructureHandler<JobBuilder, BuildingBuilder> resourceStructure = new BuildingStructureHandler<>(
          level,
          buildTarget,
          resourceBlueprint,
          new PlacementSettings(),
          resourceAI,
          new BuildingStructureHandler.Stage[] {BuildingStructureHandler.Stage.BUILD_SOLID});
        resourceAI.attach(resourceStructure);
        builderJob.setBlueprint(resourceBlueprint);
        builderJob.getWorkOrder().setRequested(true);
        builder.setProgressPos(BlockPos.ZERO, BuildingStructureHandler.Stage.BUILD_SOLID);
        boolean materialsCalculated = false;
        for (int i = 0; i < 8 && !materialsCalculated; i++)
        {
            materialsCalculated = resourceAI.requestMaterials();
        }
        helper.assertTrue(materialsCalculated, "Builder material scanner did not finish its requirement pass");
        helper.assertTrue(builder.requiresResourceForBuilding(new ItemStack(Items.STONE)),
          "Builder material scanner did not register the required stone resource");

        final ICitizenData courierData = colony.getCitizenManager().spawnOrCreateCitizen(null, level, deliverymanPos.above());
        helper.assertTrue(courierData != null && courierData.getEntity().isPresent(),
          "Courier delivery fixture could not create a courier citizen");
        final WorkerBuildingModule courierWork = deliverymanBuilding.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.delivery.get());
        helper.assertTrue(courierWork instanceof DeliverymanAssignmentModule && courierWork.assignCitizen(courierData),
          "Courier delivery fixture could not assign the courier citizen");
        helper.assertTrue(courierData.getJob() instanceof JobDeliveryman,
          "Courier delivery fixture did not create the deliveryman job");
        final CourierAssignmentModule couriers = warehouseBuilding.getFirstModuleOccurance(CourierAssignmentModule.class);
        helper.assertTrue(couriers != null && couriers.assignCitizen(courierData),
          "Courier delivery fixture could not register the courier at the warehouse");
        courierData.setWorking(true);

        final BuildingWareHouse warehouse = (BuildingWareHouse) warehouseBuilding;
        final TileEntityWareHouse warehouseTile = (TileEntityWareHouse) warehouse.getTileEntity();
        final AbstractEntityCitizen courier = (AbstractEntityCitizen) courierData.getEntity().get();
        for (int slot = 0; slot < courier.getInventoryCitizen().getSlots(); slot++)
        {
            courier.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        courier.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE, 16));
        warehouseTile.dumpInventoryIntoWareHouse(courier.getInventoryCitizen());
        final TileEntityRack rack = (TileEntityRack) rackEntity;
        helper.assertTrue(rack.getCount(new ItemStack(Items.STONE), true, false) == 16,
          "Courier delivery fixture could not seed the warehouse rack");

        builder.checkOrRequestBucket(builder.getRequiredResources(), builderCitizenData, true);
        final IRequest<?> stackRequest = builder.getOpenRequests(builderCitizenData.getId()).stream()
          .filter(request -> request.getRequest() instanceof Stack)
          .findFirst()
          .orElse(null);
        helper.assertTrue(stackRequest != null,
          "Builder did not create a normal Stack request for its missing material");
        helper.assertTrue(!stackRequest.getChildren().isEmpty(),
          "Warehouse resolver did not create a Delivery child for the Builder request");
        final IToken<?> deliveryToken = stackRequest.getChildren().iterator().next();
        final JobDeliveryman courierJob = courierData.getJob(JobDeliveryman.class);
        helper.assertTrue(courierJob != null && courierJob.getTaskQueue().contains(deliveryToken),
          "Delivery child was not assigned to the courier by the request resolver");
        final IRequest<?> deliveryRequest = colony.getRequestManager().getRequestForToken(deliveryToken);
        helper.assertTrue(deliveryRequest != null && deliveryRequest.getRequest() instanceof Delivery
                          && deliveryRequest.getState() == RequestState.IN_PROGRESS,
          "Assigned Delivery child did not enter the in-progress state");

        // Simulate a saved courier queue whose referenced request has already been removed.
        final IToken<?> storeId = StandardFactoryController.getInstance().deserialize(
          courierJob.serializeNBT().getCompound(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE));
        final var courierStore = colony.getRequestManager().getDataStoreManager().get(storeId, TypeConstants.REQUEST_SYSTEM_DELIVERY_MAN_JOB_DATA_STORE);
        final IToken<?> missing = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        courierStore.getQueue().addFirst(missing);
        courierStore.getOngoingDeliveries().add(missing);
        helper.assertTrue(courierJob.getCurrentTask() == deliveryRequest && !courierStore.getOngoingDeliveries().contains(missing),
          "A stale head blocked the surviving delivery or remained in its active batch");

        final IToken<?> nearbyDeliveryToken = colony.getRequestManager().createRequest(
          townHallBuilding.getRequester(),
          new Delivery(new StaticLocation(new BlockPos(townHall.getX() + 2, townHall.getY(), townHall.getZ()), level.dimension()),
            new StaticLocation(townHall, level.dimension()), new ItemStack(Items.COBBLESTONE), 13));
        colony.getRequestManager().updateRequestState(nearbyDeliveryToken, RequestState.IN_PROGRESS);
        final int insertionIndex = courierJob.getTaskQueue().size();
        courierStore.getQueue().addLast(missing);
        courierJob.addRequest(nearbyDeliveryToken, insertionIndex);
        helper.assertTrue(courierJob.getTaskQueue().equals(List.of(deliveryToken, nearbyDeliveryToken)),
          "Removing a stale tail changed the position of the active delivery");
        final int priority = ((Delivery) deliveryRequest.getRequest()).getPriority();
        courierJob.addRequest(nearbyDeliveryToken, 0);
        courierJob.addRequest(deliveryToken, 500);
        helper.assertTrue(courierJob.getTaskQueue().equals(List.of(deliveryToken, nearbyDeliveryToken))
            && priority == ((Delivery) deliveryRequest.getRequest()).getPriority(),
          "Duplicate assignment changed the queue or aged the active trip");
        courier.setPos(townHall.getX() + 0.5D, townHall.getY() + 1.0D, townHall.getZ() + 0.5D);
        try
        {
            final java.lang.reflect.Method prioritizeNextTask = JobDeliveryman.class.getDeclaredMethod("prioritizeNextTask");
            prioritizeNextTask.setAccessible(true);
            prioritizeNextTask.invoke(courierJob);
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new AssertionError("Could not invoke the deliveryman route selector", exception);
        }
        helper.assertTrue(courierJob.getCurrentTask() != null && courierJob.getCurrentTask().getId().equals(nearbyDeliveryToken),
          "Courier did not put the closer useful destination next in its queue");
        courierJob.onTaskDeletion(nearbyDeliveryToken);
        colony.getRequestManager().updateRequestState(nearbyDeliveryToken, RequestState.RECEIVED);
        helper.assertTrue(courierJob.getCurrentTask() != null && courierJob.getCurrentTask().getId().equals(deliveryToken),
          "Removing the synthetic route fixture changed the existing Builder delivery task");

        courier.setPos(rackPos.getX() + 0.5D, rackPos.getY() + 1.0D, rackPos.getZ() + 0.5D);
        final EntityAIWorkDeliveryman deliveryAI = courierJob.generateAI();
        final BlockPos chestPos = helper.absolutePos(new BlockPos(12, 1, 3));
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        final ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.EMERALD, 6));
        helper.assertTrue(!deliveryAI.gatherIfInTileEntity(chest, new ItemStack(Items.EMERALD, 2)),
          "The courier took items from an unregistered chest");
        final int beforeChest = InventoryUtils.getItemHandlersFromProvider(warehouseTile).stream().mapToInt(h -> h.getSlots()).sum();
        warehouse.addContainerPosition(chestPos);
        warehouse.addContainerPosition(chestPos);
        helper.assertTrue(InventoryUtils.getItemHandlersFromProvider(warehouseTile).stream().mapToInt(h -> h.getSlots()).sum()
            == beforeChest + chest.getContainerSize(), "The combined handler did not update once when registering a chest");
        helper.assertTrue(warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.EMERALD), 6, false)
            && deliveryAI.gatherIfInTileEntity(chest, new ItemStack(Items.EMERALD, 2))
            && chest.getItem(0).getCount() == 4 && countItem(courier, Items.EMERALD) == 2,
          "Warehouse advertised supplies in a chest that its courier could not retrieve");
        InventoryUtils.removeStackFromItemHandler(courier.getInventoryCitizen(), new ItemStack(Items.EMERALD), 2);
        warehouse.removeContainerPosition(chestPos);
        helper.assertTrue(InventoryUtils.getItemHandlersFromProvider(warehouseTile).stream().mapToInt(h -> h.getSlots()).sum()
            == beforeChest, "The combined handler still exposed the removed chest in the same tick");
        helper.assertTrue(!warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.EMERALD), 1, false),
          "Removing the chest left an obsolete container in the warehouse");
        chest.clearContent();
        level.removeBlock(chestPos, false);
        level.setBlockAndUpdate(chestPos, Blocks.BARREL.defaultBlockState());
        final var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(chestPos);
        barrel.setItem(1, new ItemStack(Items.EMERALD, 5));
        helper.assertTrue(!deliveryAI.gatherIfInTileEntity(barrel, new ItemStack(Items.EMERALD, 2)),
          "The courier took items from an unregistered barrel");
        warehouse.addContainerPosition(chestPos);
        helper.assertTrue(warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.EMERALD), 3, false, 2)
            && !warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.EMERALD), 4, false, 2)
            && deliveryAI.gatherIfInTileEntity(barrel, new ItemStack(Items.EMERALD, 2))
            && barrel.getItem(1).getCount() == 3 && countItem(courier, Items.EMERALD) == 2,
          "Registered barrel was inaccessible or ignored a reserve");
        warehouse.removeContainerPosition(chestPos);
        barrel.clearContent();
        level.removeBlock(chestPos, false);
        InventoryUtils.removeStackFromItemHandler(courier.getInventoryCitizen(), new ItemStack(Items.EMERALD), 2);

        // The reserve spans both slots. The old calculation kept the deliverable amount and sent the reserve.
        rack.getInventory().setStackInSlot(1, new ItemStack(Items.GOLD_INGOT));
        rack.getInventory().setStackInSlot(2, new ItemStack(Items.GOLD_INGOT, 15));
        final var factory = StandardFactoryController.getInstance();
        final var warehouseResolver = new WarehouseConcreteRequestResolver(warehouse.getLocation(), factory.getNewInstance(TypeConstants.ITOKEN));
        final var reserve = new StandardRequests.ItemStackListRequest(builder.getRequester(), factory.getNewInstance(TypeConstants.ITOKEN),
          new StackList(List.of(new ItemStack(Items.GOLD_INGOT)), "Warehouse reserve", 15, 13, 3));
        final var orders = warehouseResolver.getFollowupRequestForCompletion(colony.getRequestManager(), reserve);
        helper.assertTrue(orders != null && orders.size() == 1 && orders.get(0).getRequest() instanceof Delivery gold
            && gold.getStack().getCount() == 13 && rack.getCount(new ItemStack(Items.GOLD_INGOT), true, false) == 16,
          "Warehouse failed to leave three items across split stacks");
        colony.getRequestManager().updateRequestState(orders.get(0).getId(), RequestState.RECEIVED);
        rack.getInventory().setStackInSlot(1, ItemStack.EMPTY);
        rack.getInventory().setStackInSlot(2, ItemStack.EMPTY);
        try
        {
            final java.lang.reflect.Method prepareDelivery = EntityAIWorkDeliveryman.class.getDeclaredMethod("prepareDelivery");
            prepareDelivery.setAccessible(true);
            prepareDelivery.invoke(deliveryAI);
            helper.assertTrue(countItem(courier, Items.STONE) == 1,
              "Courier prepare-delivery state did not gather the requested stack from the rack");
            helper.assertTrue(courierJob.isCarrying(deliveryToken), "A picked up order was not marked as carried");
            prepareDelivery.invoke(deliveryAI);
            courier.getInventoryCitizen().insertItem(1, new ItemStack(Items.STONE, 4), false);

            courier.setPos(builderPos.getX() + 0.5D, builderPos.getY() + 1.0D, builderPos.getZ() + 0.5D);
            final java.lang.reflect.Method deliver = EntityAIWorkDeliveryman.class.getDeclaredMethod("deliver");
            deliver.setAccessible(true);
            // Fill every slot with the requested item: swapping one full stack for one item is not a delivery.
            for (int slot = 0; slot < builderHut.getInventory().getSlots(); ++slot)
            {
                builderHut.getInventory().setStackInSlot(slot, new ItemStack(Items.STONE, 64));
            }
            deliver.invoke(deliveryAI);
            helper.assertTrue(deliveryRequest.getState() == RequestState.IN_PROGRESS && courierJob.isCarrying(deliveryToken)
                && countItem(courier, Items.STONE) == 5 && courierJob.getTaskQueue().equals(List.of(deliveryToken)),
              "A full hut resolved, lost, or duplicated a carried request");
            for (int slot = 0; slot < builderHut.getInventory().getSlots(); ++slot)
            {
                builderHut.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
            }
            deliver.invoke(deliveryAI);
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new AssertionError("Could not invoke the deliveryman state machine", exception);
        }

        int deliveredStone = 0;
        for (int slot = 0; slot < builderHut.getInventory().getSlots(); slot++)
        {
            final ItemStack stack = builderHut.getInventory().getStackInSlot(slot);
            if (stack.is(Items.STONE))
            {
                deliveredStone += stack.getCount();
            }
        }
        helper.assertTrue(deliveredStone == 1,
          "Courier delivery state did not insert the Builder's requested stack into the worker building");
        helper.assertTrue(countItem(courier, Items.STONE) == 4 && !courierJob.isCarrying(deliveryToken),
          "Delivery consumed unrelated cargo or kept the carried order open");
        helper.assertTrue(stackRequest.getState() == RequestState.COMPLETED,
          "Builder Stack request did not complete after courier delivery: " + stackRequest.getState());
        final IToken<?> builderStoreId = StandardFactoryController.getInstance().deserialize(
          builder.serializeNBT().getCompound(NbtTagConstants.TAG_RS_BUILDING_DATASTORE));
        final var builderStore = colony.getRequestManager().getDataStoreManager().get(builderStoreId, TypeConstants.REQUEST_SYSTEM_BUILDING_DATA_STORE);
        final Collection<IToken<?>> completed = builderStore.getCompletedRequestsByCitizen().get(builderCitizenData.getId());
        final IToken<?> secondMissing = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        completed.add(missing);
        completed.add(secondMissing);
        helper.assertTrue(builder.getCompletedRequests(builderCitizenData).contains(stackRequest)
            && !completed.contains(missing) && !completed.contains(secondMissing),
          "Stale completed request tokens interfered with the worker collecting its valid delivery");
        helper.assertTrue(courierJob.getTaskQueue().isEmpty(),
          "Courier delivery state left the completed request in the task queue");
        helper.assertTrue(rack.getCount(new ItemStack(Items.STONE), true, false) == 15,
          "Courier delivery state did not consume the warehouse stack");

        builder.setProgressPos(null, null);
        builderCitizen.setPos(builderPos.getX() + 0.5D, builderPos.getY() + 1.0D, builderPos.getZ() + 0.5D);
        resourceAI.setWorkFrom(builderCitizen.blockPosition());
        resourceAI.resetAI();
        boolean pickupObserved = false;
        for (int i = 0; i < 600 && resourceStructure.getStage() != null; i++)
        {
            if (pickupObserved && ("NEEDS_ITEM".equals(resourceAI.getState().toString())
                                     || "GATHERING_REQUIRED_MATERIALS".equals(resourceAI.getState().toString())
                                     || "PICK_UP".equals(resourceAI.getState().toString())
                                     || "INVENTORY_FULL".equals(resourceAI.getState().toString())
                                     || "START_WORKING".equals(resourceAI.getState().toString())))
            {
                builderCitizen.setPos(builderPos.getX() + 0.5D, builderPos.getY() + 1.0D, builderPos.getZ() + 0.5D);
            }
            else if (pickupObserved && ("LOAD_STRUCTURE".equals(resourceAI.getState().toString())
                                          || "START_BUILDING".equals(resourceAI.getState().toString())
                                          || "BUILDING_STEP".equals(resourceAI.getState().toString())))
            {
                builderCitizen.setPos(buildTarget.getX() - 0.5D, buildTarget.getY() + 1.0D, buildTarget.getZ() + 0.5D);
                resourceAI.setWorkFrom(builderCitizen.blockPosition());
            }
            resourceAI.tickState();
            if (countItem(builderCitizen, Items.STONE) == 1)
            {
                if (!pickupObserved)
                {
                    pickupObserved = true;
                    helper.assertTrue(resourceStructure.hasRequiredItems(List.of(new ItemStack(Items.STONE))),
                      "Builder placement handler did not recognize the picked-up stone");
                    builderCitizen.setPos(buildTarget.getX() - 0.5D, buildTarget.getY() + 1.0D, buildTarget.getZ() + 0.5D);
                    resourceAI.setWorkFrom(builderCitizen.blockPosition());
                }
            }
        }
        int buildingStoneAfterPickup = 0;
        for (int slot = 0; slot < builderHut.getInventory().getSlots(); slot++)
        {
            if (builderHut.getInventory().getStackInSlot(slot).is(Items.STONE))
            {
                buildingStoneAfterPickup += builderHut.getInventory().getStackInSlot(slot).getCount();
            }
        }
        helper.assertTrue(pickupObserved,
          "Builder state machine never entered the material pickup state: state=" + resourceAI.getState()
            + "; openRequests=" + builder.getOpenRequests(builderCitizenData.getId()).size()
            + "; completedRequests=" + builder.getCompletedRequests(builderCitizenData).size()
            + "; asyncStack=" + builderCitizenData.isRequestAsync(stackRequest.getId())
            + "; requiredStone=" + builder.requiresResourceForBuilding(new ItemStack(Items.STONE))
            + "; citizenStone=" + countItem(builderCitizen, Items.STONE));
        helper.assertTrue(deliveredStone == 1 && buildingStoneAfterPickup == 0 && countItem(builderCitizen, Items.STONE) == 0,
          "Builder state machine did not move the delivered material from the worker building into and out of the citizen inventory"
            + "; state=" + resourceAI.getState()
            + "; stage=" + resourceStructure.getStage()
            + "; target=" + level.getBlockState(buildTarget)
            + "; citizenStone=" + countItem(builderCitizen, Items.STONE));
        helper.assertTrue(level.getBlockState(buildTarget).is(Blocks.STONE),
          "Builder structure step did not place the delivered material at "
            + buildTarget + "; actual=" + level.getBlockState(buildTarget)
            + "; handlerStage=" + resourceStructure.getStage()
            + "; progress=" + builder.getProgress()
            + "; translatedTarget=" + resourceStructure.getProgressPosInWorld(BlockPos.ZERO)
            + "; worker=" + builderCitizen.blockPosition()
            + "; state=" + resourceAI.getState()
            + "; citizenStone=" + countItem(builderCitizen, Items.STONE)
            + "; requiredStone=" + builder.requiresResourceForBuilding(new ItemStack(Items.STONE)));
        helper.assertTrue(countItem(builderCitizen, Items.STONE) == 0,
          "Builder structure step did not consume the delivered material");
        helper.assertTrue(!builder.requiresResourceForBuilding(new ItemStack(Items.STONE)),
          "Builder structure step did not reduce its required resource bucket");
        helper.assertTrue(resourceStructure.getStage() == null,
          "Builder material-backed structure handler did not complete: stage=" + resourceStructure.getStage()
            + "; state=" + resourceAI.getState()
            + "; target=" + level.getBlockState(buildTarget)
            + "; translatedTarget=" + resourceStructure.getProgressPosInWorld(BlockPos.ZERO)
            + "; worker=" + builderCitizen.blockPosition()
            + "; citizenStone=" + countItem(builderCitizen, Items.STONE)
            + "; buildingStone=" + buildingStoneAfterPickup
            + "; builderProgress=" + builder.getProgress());
        builder.setProgressPos(BlockPos.ZERO, BuildingStructureHandler.Stage.BUILD_SOLID);
        builder.addNeededResource(new ItemStack(Items.CLAY_BALL), 48);
        final List<ItemStorage> kept = new ArrayList<>();
        helper.assertTrue(builder.buildingRequiresCertainAmountOfItem(new ItemStack(Items.CLAY_BALL, 32), kept, true) == 0
            && builder.buildingRequiresCertainAmountOfItem(new ItemStack(Items.CLAY_BALL, 32), kept, true) == 16,
          "Builder did not retain its 48 required items and release the 16 surplus items from two stacks");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void minerAssignsRegisteredMineWorkOrderToCitizen(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Miner GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Miner fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Miner fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "Miner fixture did not create a miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        final Map<BlockPos, List<String>> minerTags = new java.util.HashMap<>();
        minerTags.put(BlockPos.ZERO, List.of("cobble"));
        minerTags.put(new BlockPos(1, 0, 0), List.of("ladder"));
        minerHut.setPositionedTags(minerTags);
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registered instanceof BuildingMiner,
          "Miner fixture registered the wrong building implementation: " + registered);
        final BuildingMiner miner = (BuildingMiner) registered;
        helper.assertTrue(miner.getBuildingLevel() >= 1,
          "Miner fixture did not resolve its level-one mine blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, minerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Miner fixture could not create a live miner citizen");
        final WorkerBuildingModule workerModule = miner.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.miner.get());
        helper.assertTrue(workerModule != null, "Miner worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Miner worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobMiner,
          "Miner assignment did not create the miner job");
        final JobMiner job = citizen.getJob(JobMiner.class);
        final WorkOrderMiner order = new WorkOrderMiner(
          miner.getStructurePack(), "fundamentals/mine1.blueprint", "mine1", 0,
          minerPos.above(), false, miner.getID());
        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "Miner work order did not receive a persistent id");
        helper.assertTrue(order.canBeMadeBy(job), "Miner work order rejected the assigned miner job");
        final WorkOrderMiner foreign = new WorkOrderMiner(
          miner.getStructurePack(), "fundamentals/mine1.blueprint", "mine1", 0, minerPos.east(), false, minerPos.west());
        foreign.setPriority(20);
        colony.getWorkManager().addWorkOrder(foreign, false);
        helper.assertTrue(!foreign.canBeMadeBy(job) && !foreign.isClaimed(),
          "A miner accepted another mine's order");
        final var quarry = new WorkOrderMiner(
          miner.getStructurePack(), "fundamentals/mine1.blueprint", "mine1", 0, minerPos.below(2), false, miner.getID(), true);
        quarry.setPriority(21);
        colony.getWorkManager().addWorkOrder(quarry, false);
        helper.assertTrue(!quarry.canBeMadeBy(job), "A miner accepted quarry work from the same hut");

        final EntityAIStructureMiner minerAI = job.getWorkerAI();
        helper.assertTrue(minerAI != null, "Miner assignment did not create the worker AI");
        minerAI.resetAI();
        for (int tick = 0; tick < 120 && !job.hasWorkOrder(); tick++)
        {
            minerAI.tick();
        }
        helper.assertTrue(job.hasWorkOrder() && job.getWorkOrder() == order,
          "Miner AI did not select the registered mine work order through its normal startup: state="
            + minerAI.getState());
        helper.assertTrue(order.isClaimedBy(citizen) && !foreign.isClaimed() && !quarry.isClaimed(),
          "Miner claimed work from the wrong mine or quarry");
        colony.getWorkManager().removeWorkOrder(foreign);
        colony.getWorkManager().removeWorkOrder(quarry);

        final AbstractEntityCitizen minerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < minerCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            minerCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        minerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_PICKAXE));
        minerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        final BlockPos blockToMine = minerCitizen.blockPosition().east();
        level.setBlock(blockToMine, Blocks.STONE.defaultBlockState(), 3);
        final int cobblestoneBefore = countItem(minerCitizen, Items.COBBLESTONE);
        final TestMinerAI miningAI = new TestMinerAI(job);
        helper.assertTrue(miningAI.holdEfficientTool(level.getBlockState(blockToMine), blockToMine),
          "Miner AI rejected the level-one stone pickaxe for the stone target");
        miningAI.mine(blockToMine, minerCitizen.blockPosition());
        miningAI.mine(blockToMine, minerCitizen.blockPosition());
        helper.assertTrue(level.isEmptyBlock(blockToMine),
          "Miner mining cycle did not remove the target block");
        helper.assertTrue(countItem(minerCitizen, Items.COBBLESTONE) > cobblestoneBefore,
          "Miner mining cycle did not transfer the block drop into the citizen inventory");
        final var inventory = minerCitizen.getInventoryCitizen();
        final int afterMining = countItem(minerCitizen, Items.COBBLESTONE);
        final var payment = Blocks.COBBLESTONE.defaultBlockState();
        level.setBlock(blockToMine, Blocks.STONE.defaultBlockState(), 3);
        final int damage = inventory.getStackInSlot(0).getDamageValue();
        final AtomicBoolean attempted = new AtomicBoolean();
        for (int i = 0; i < 3 && !attempted.get(); ++i)
        {
            helper.assertTrue(!miningAI.refusedBreak(blockToMine, minerCitizen.blockPosition(), attempted),
              "A refused block break was counted as a completed harvest");
        }
        helper.assertTrue(attempted.get() && countItem(minerCitizen, Items.COBBLESTONE) == afterMining
            && inventory.getStackInSlot(0).getDamageValue() == damage && level.getBlockState(blockToMine).is(Blocks.STONE),
          "A refused break paid loot or wore out the tool");
        level.setBlock(blockToMine, Blocks.BEDROCK.defaultBlockState(), 3);
        helper.assertTrue(!minerCitizen.getCitizenItemHandler().tryBreakBlockWithToolInHand(level, blockToMine, true)
            && inventory.getStackInSlot(0).getDamageValue() == damage, "An unbreakable block damaged the tool");
        level.setBlock(blockToMine, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), 3);
        helper.assertTrue(!WorkerUtil.placeBlockFromInventory(minerCitizen, blockToMine, payment)
            && level.getBlockState(blockToMine).is(Blocks.OAK_SLAB) && countItem(minerCitizen, Items.COBBLESTONE) == afterMining,
          "Filling water destroyed a waterlogged block or lost a building item");
        level.setBlock(blockToMine, Blocks.WATER.defaultBlockState(), 3);
        helper.assertTrue(WorkerUtil.placeBlockFromInventory(minerCitizen, blockToMine, payment)
            && WorkerUtil.placeBlockFromInventory(minerCitizen, blockToMine, payment)
            && level.getBlockState(blockToMine).is(Blocks.COBBLESTONE) && countItem(minerCitizen, Items.COBBLESTONE) == afterMining - 1,
          "Resuming a successful placement charged the miner twice");
        final BlockPos unloaded = blockToMine.offset(1000000, 0, 0);
        helper.assertTrue(!WorldUtil.isBlockLoaded(level, unloaded) && !WorkerUtil.placeBlockFromInventory(minerCitizen, unloaded, payment)
            && !WorldUtil.isBlockLoaded(level, unloaded), "A miner loaded a distant chunk to place a block");

        for (int slot = 1; slot < inventory.getSlots(); ++slot) inventory.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.EMERALD, 63));
        miningAI.collect(new ItemStack(Items.EMERALD, 3));
        final List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, minerCitizen.getBoundingBox().inflate(2), e -> e.getItem().is(Items.EMERALD));
        helper.assertTrue(inventory.getStackInSlot(1).getCount() == 64 && dropped.size() == 1 && dropped.get(0).getItem().getCount() == 2,
          "Partially inserted loot disappeared or the accepted share dropped twice");
        dropped.get(0).discard();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = MINER_TEST_BATCH, timeoutTicks = 400)
    public void minerAIUsesSpecializedMiningCycleToMineStoneAndOre(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 18; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Miner AI GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Miner AI fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Miner AI fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Miner AI fixture Town Hall was not registered");

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "Miner AI fixture did not create a Miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        final Map<BlockPos, List<String>> minerTags = new java.util.HashMap<>();
        minerTags.put(new BlockPos(0, 2, 0), List.of("cobble"));
        minerTags.put(new BlockPos(1, 2, 0), List.of("ladder"));
        minerHut.setPositionedTags(minerTags);
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registered instanceof BuildingMiner,
          "Miner AI fixture registered the wrong building implementation: " + registered);
        final BuildingMiner miner = (BuildingMiner) registered;
        final BlockPos cobblePos = miner.getCobbleLocation();
        final BlockPos ladderPos = miner.getLadderLocation();
        helper.assertTrue(cobblePos != null && ladderPos != null,
          "Miner AI fixture did not resolve the tagged shaft positions");
        level.setBlock(cobblePos, Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(ladderPos, Blocks.LADDER.defaultBlockState(), 3);
        final BlockPos target = ladderPos.above();
        level.setBlock(target, Blocks.STONE.defaultBlockState(), 3);
        final BlockPos oreTarget = target.east();
        level.setBlock(oreTarget, Blocks.IRON_ORE.defaultBlockState(), 3);
        helper.assertTrue(level.getBlockState(target).is(Blocks.STONE),
          "Miner AI fixture could not place the absolute shaft target at " + target);
        helper.assertTrue(level.getBlockState(oreTarget).is(Blocks.IRON_ORE),
          "Miner AI fixture could not place the vanilla ore target at " + oreTarget);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, minerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Miner AI fixture could not create a live miner citizen");
        final WorkerBuildingModule workerModule = miner.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.miner.get());
        helper.assertTrue(workerModule != null, "Miner AI worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Miner AI worker module rejected the citizen assignment");
        final JobMiner job = citizen.getJob(JobMiner.class);
        helper.assertTrue(job != null && !job.hasWorkOrder(),
          "Miner AI fixture unexpectedly started with a work order");

        final AbstractEntityCitizen minerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < minerCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            minerCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        minerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_PICKAXE));
        minerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        // Start on top of the existing cobble support, adjacent to the first
        // shaft block, so the normal Miner AI can exercise mining before it
        // has to extend the ladder downward.
        minerCitizen.setPos(target.getX() - 0.5D, target.getY(), target.getZ() + 0.5D);

        final EntityAIStructureMiner assignedAI = job.getWorkerAI();
        helper.assertTrue(assignedAI != null, "Miner AI assignment did not create the worker AI");
        final TestMinerAI miningAI = new TestMinerAI(job);
        final int cobblestoneBefore = countItem(minerCitizen, Items.COBBLESTONE);
        final int ironOreBefore = countItem(minerCitizen, Items.IRON_ORE);
        final boolean[] stoneMined = {false};
        final int[] minerTicks = {0};
        helper.onEachTick(() ->
        {
            minerTicks[0]++;
            if (!stoneMined[0])
            {
                miningAI.mine(target, minerCitizen.blockPosition());
                if (level.isEmptyBlock(target))
                {
                    helper.assertTrue(countItem(minerCitizen, Items.COBBLESTONE) > cobblestoneBefore,
                      "Miner AI removed the shaft target without transferring its drop: state=" + miningAI.getState()
                        + "; citizen=" + minerCitizen.blockPosition());
                    stoneMined[0] = true;
                }
            }
            else
            {
                miningAI.mine(oreTarget, minerCitizen.blockPosition());
                if (level.isEmptyBlock(oreTarget))
                {
                    helper.assertTrue(countItem(minerCitizen, Items.IRON_ORE) > ironOreBefore,
                      "Miner AI removed the vanilla ore without transferring the Silk Touch drop: state="
                        + miningAI.getState() + "; citizen=" + minerCitizen.blockPosition()
                        + "; ironOre=" + countItem(minerCitizen, Items.IRON_ORE));
                    helper.succeed();
                }
            }
            if (minerTicks[0] >= 350)
            {
                helper.assertTrue(false,
                  "Miner specialized mining cycle did not break both targets: state=" + miningAI.getState()
                    + "; stone=" + level.getBlockState(target)
                    + "; ore=" + level.getBlockState(oreTarget)
                    + "; citizen=" + minerCitizen.blockPosition()
                    + "; cobblestone=" + countItem(minerCitizen, Items.COBBLESTONE)
                    + "; ironOre=" + countItem(minerCitizen, Items.IRON_ORE));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = MINER_SHAFT_TEST_BATCH, timeoutTicks = 1700)
    public void minerAIExtendsShaftWithMultipleLaddersAndBackfill(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 34; x++)
        {
            for (int z = 0; z <= 22; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Miner Shaft GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Miner shaft fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Miner shaft fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Miner shaft fixture Town Hall was not registered");

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "Miner shaft fixture did not create a miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        final Map<BlockPos, List<String>> minerTags = new java.util.HashMap<>();
        // Keep two complete extension cycles clear of the miner hut at y=1.
        minerTags.put(new BlockPos(0, 3, 0), List.of("cobble"));
        minerTags.put(new BlockPos(1, 3, 0), List.of("ladder"));
        minerHut.setPositionedTags(minerTags);
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registered instanceof BuildingMiner,
          "Miner shaft fixture registered the wrong building implementation: " + registered);
        final BuildingMiner miner = (BuildingMiner) registered;
        // A level-four miner reaches the shaft path at the GameTest world's
        // negative build height; level one correctly stops for a mine level.
        miner.setBuildingLevel(4);
        helper.assertTrue(miner.getBuildingLevel() == 4,
          "Miner shaft fixture could not enable a deep enough miner level");
        final BlockPos cobblePos = miner.getCobbleLocation();
        final BlockPos ladderPos = miner.getLadderLocation();
        helper.assertTrue(cobblePos != null && ladderPos != null,
          "Miner shaft fixture did not resolve the tagged shaft positions");
        level.setBlock(cobblePos, Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(ladderPos, Blocks.LADDER.defaultBlockState(), 3);
        final BlockPos target = ladderPos.above();
        final BlockPos nextCobble = cobblePos.below();
        final BlockPos nextLadder = ladderPos.below();
        final BlockPos secondCobble = nextCobble.below();
        final BlockPos secondLadder = nextLadder.below();
        level.setBlock(target, Blocks.STONE.defaultBlockState(), 3);
        helper.assertTrue(level.getBlockState(target).is(Blocks.STONE),
          "Miner shaft fixture could not place the initial shaft target");
        helper.assertTrue(level.isEmptyBlock(nextCobble) && level.isEmptyBlock(nextLadder)
            && level.isEmptyBlock(secondCobble) && level.isEmptyBlock(secondLadder),
          "Miner shaft fixture started with occupied extension positions");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, minerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Miner shaft fixture could not create a live miner citizen");
        final WorkerBuildingModule workerModule = miner.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.miner.get());
        helper.assertTrue(workerModule != null, "Miner shaft worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Miner shaft worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobMiner,
          "Miner shaft assignment did not create the miner job");

        final AbstractEntityCitizen minerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < minerCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            minerCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        minerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_PICKAXE));
        minerCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 64));
        minerCitizen.getInventoryCitizen().setStackInSlot(2, new ItemStack(Items.LADDER, 64));
        minerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        minerCitizen.setPos(ladderPos.getX() + 0.5D, ladderPos.getY() - 1.0D, ladderPos.getZ() + 0.5D);

        final EntityAIStructureMiner minerAI = citizen.getJob(JobMiner.class).getWorkerAI();
        helper.assertTrue(minerAI != null, "Miner shaft assignment did not create the worker AI");
        minerAI.resetAI();
        minerAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.MINER_CHECK_MINESHAFT));

        final int[] minerTicks = {0};
        final StringBuilder stateTrace = new StringBuilder(minerAI.getState().toString());
        final String[] lastState = {minerAI.getState().toString()};
        helper.onEachTick(() ->
        {
            minerTicks[0]++;
            // The citizen normally ticks its worker AI, but an explicit tick
            // here keeps this long-running fixture deterministic while still
            // exercising the real EntityAIStructureMiner state machine.
            minerAI.tick();
            final String currentState = minerAI.getState().toString();
            if (!currentState.equals(lastState[0]))
            {
                if (stateTrace.length() < 1600)
                {
                    stateTrace.append(" -> ").append(currentState).append('@').append(minerCitizen.blockPosition());
                }
                lastState[0] = currentState;
            }
            if (level.isEmptyBlock(target)
                  && level.getBlockState(nextLadder).getBlock() == Blocks.LADDER
                  && level.getBlockState(nextCobble).is(Blocks.COBBLESTONE)
                  && level.getBlockState(secondLadder).getBlock() == Blocks.LADDER
                  && level.getBlockState(secondCobble).is(Blocks.COBBLESTONE))
            {
                helper.assertTrue(level.getBlockState(nextLadder).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST
                    && level.getBlockState(secondLadder).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST
                    && countItem(minerCitizen, Items.LADDER) == 62,
                  "A shaft copied the wrong ladder facing or consumed extra ladders");
                helper.succeed();
                return;
            }

            if (minerTicks[0] >= 1650)
            {
                helper.assertTrue(false,
                  "Miner AI did not extend the shaft twice with ladders and backfill: state=" + minerAI.getState()
                    + "; target=" + level.getBlockState(target)
                    + "; nextLadder=" + level.getBlockState(nextLadder)
                    + "; nextCobble=" + level.getBlockState(nextCobble)
                    + "; secondLadder=" + level.getBlockState(secondLadder)
                    + "; secondCobble=" + level.getBlockState(secondCobble)
                    + "; miner=" + minerCitizen.blockPosition()
                    + "; cobblePos=" + cobblePos
                    + "; ladderPos=" + ladderPos
                    + "; targetPos=" + target
                    + "; trace=" + stateTrace
                    + "; navigationDone=" + minerCitizen.getNavigation().isDone()
                    + "; cobblestone=" + countItem(minerCitizen, Items.COBBLESTONE)
                    + "; ladders=" + countItem(minerCitizen, Items.LADDER));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void farmerRegistersAndAssignsSeededField(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(10, 1, 2);
        final BlockPos relativeField = new BlockPos(15, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        for (int x = 0; x <= 18; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Farmer GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Farmer fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Farmer fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "Farmer fixture did not create a farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "Farmer fixture registered the wrong building implementation: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        helper.assertTrue(farmer.getBuildingLevel() >= 1,
          "Farmer fixture did not resolve its level-one farm blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FarmField field = FarmField.create(fieldPos);
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        field.setRadius(Direction.NORTH, 2);
        field.setRadius(Direction.EAST, 3);
        field.setFieldStage(FarmField.Stage.PLANTED);
        helper.assertTrue(field.isValidPlacement(colony),
          "Farmer fixture field does not have a valid scarecrow placement");
        helper.assertTrue(colony.getBuildingManager().addField(field),
          "Farmer fixture field was not registered in the colony");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, farmerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Farmer fixture could not create a live farmer citizen");
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "Farmer worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Farmer worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobFarmer,
          "Farmer assignment did not create the farmer job");

        final BuildingFarmer.FarmerFieldsModule fields = farmer.getFirstModuleOccurance(
          BuildingFarmer.FarmerFieldsModule.class);
        field.setSeed(new ItemStack(Items.WHEAT));
        helper.assertTrue(!fields.canAssignField(field), "Harvested wheat cannot be planted as seed");
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        helper.assertTrue(fields.canAssignField(field),
          "Farmer fields module rejected a seeded farm field");
        fields.assignField(field);
        helper.assertTrue(fields.getOwnedFields().contains(field),
          "Farmer fields module did not retain the assigned field");
        helper.assertTrue(field.getBuildingId().equals(farmer.getID()),
          "Farmer field assignment did not persist the owning building");

        final Colony reloadedColony = Colony.loadColony(colony.getColonyTag().copy(), level);
        helper.assertTrue(reloadedColony != null && reloadedColony.getID() == colony.getID(),
          "Farmer colony could not be restored from its saved NBT");
        final FarmField reloadedField = reloadedColony.getBuildingManager()
          .getField(candidate -> candidate.getPosition().equals(fieldPos))
          .map(candidate -> (FarmField) candidate)
          .orElse(null);
        helper.assertTrue(reloadedField != null,
          "Colony NBT reload lost the assigned FarmField at " + fieldPos);
        helper.assertTrue(reloadedField.getSeed().getItem() == Items.WHEAT_SEEDS
            && reloadedField.getSeed().getCount() == 1
            && reloadedField.getFieldStage() == FarmField.Stage.PLANTED
            && reloadedField.getRadius(Direction.NORTH) == 2
            && reloadedField.getRadius(Direction.EAST) == 3,
          "Colony NBT reload changed FarmField seed, stage or dimensions: seed=" + reloadedField.getSeed()
            + "; stage=" + reloadedField.getFieldStage()
            + "; north=" + reloadedField.getRadius(Direction.NORTH)
            + "; east=" + reloadedField.getRadius(Direction.EAST));
        helper.assertTrue(farmer.getID().equals(reloadedField.getBuildingId()),
          "Colony NBT reload changed the FarmField owning-building reference");
        final IBuilding reloadedFarmerBuilding = reloadedColony.getBuildingManager().getBuilding(farmerPos);
        helper.assertTrue(reloadedFarmerBuilding instanceof BuildingFarmer,
          "Colony NBT reload lost the Farmer building owning the field");
        final BuildingFarmer.FarmerFieldsModule reloadedFields = reloadedFarmerBuilding
          .getFirstModuleOccurance(BuildingFarmer.FarmerFieldsModule.class);
        helper.assertTrue(reloadedFields.getOwnedFields().contains(reloadedField),
          "Colony NBT reload did not reconnect the Farmer module to its assigned field");

        final AbstractEntityCitizen farmerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final EntityAIWorkFarmer farmerAI = (EntityAIWorkFarmer) citizen.getJob(JobFarmer.class).getWorkerAI();
        helper.assertTrue(farmerAI != null, "Farmer assignment did not create the farmer worker AI");
        final BlockPos cropPos = fieldPos.east();
        level.setBlock(cropPos.below(), Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(cropPos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE - 1), 3);
        helper.assertTrue(level.getBlockState(cropPos).getValue(CropBlock.AGE) < CropBlock.MAX_AGE,
          "Farmer fertilizer fixture did not start with an immature crop");
        final int startingCompost = 8;
        farmerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_HOE));
        farmerCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(ModItems.compost, startingCompost));
        farmerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        farmerCitizen.setPos(cropPos.getX() + 0.5D, cropPos.getY(), cropPos.getZ() + 0.5D);
        farmerAI.resetAI();
        for (int tick = 0; tick < 400 && level.getBlockState(cropPos).is(Blocks.WHEAT); tick++)
        {
            farmerAI.tick();
        }
        helper.assertTrue(level.isEmptyBlock(cropPos),
          "Farmer worker AI did not remove the harvested crop: state=" + farmerAI.getState()
            + "; crop=" + level.getBlockState(cropPos));
        helper.assertTrue(countItem(farmerCitizen, ModItems.compost) < startingCompost,
          "Farmer worker AI harvested the immature crop without consuming compost to ripen it");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = FARMER_PLANT_TEST_BATCH, timeoutTicks = 1200)
    public void farmerAIPlantsAssignedHoedField(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(8, 1, 2);
        final BlockPos relativeField = new BlockPos(13, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Farmer Plant GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Farmer plant fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Farmer plant fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Farmer plant fixture Town Hall was not registered");

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "Farmer plant fixture did not create a farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "Farmer plant fixture registered the wrong building implementation: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        helper.assertTrue(farmer.getBuildingLevel() >= 1,
          "Farmer plant fixture did not resolve its level-one farm blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FarmField field = FarmField.create(fieldPos);
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        field.setFieldStage(FarmField.Stage.HOED);
        field.setRadius(Direction.NORTH, 1);
        field.setRadius(Direction.SOUTH, 0);
        field.setRadius(Direction.EAST, 0);
        field.setRadius(Direction.WEST, 0);
        helper.assertTrue(field.isValidPlacement(colony),
          "Farmer plant fixture field does not have a valid scarecrow placement");
        helper.assertTrue(colony.getBuildingManager().addField(field),
          "Farmer plant fixture field was not registered in the colony");
        final BlockPos surface = fieldPos.north().below();
        level.setBlock(surface, Blocks.FARMLAND.defaultBlockState(), 3);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, farmerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Farmer plant fixture could not create a live farmer citizen");
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "Farmer plant worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Farmer plant worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobFarmer,
          "Farmer plant assignment did not create the farmer job");

        final AbstractEntityCitizen farmerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final EntityAIWorkFarmer farmerAI = (EntityAIWorkFarmer) citizen.getJob(JobFarmer.class).getWorkerAI();
        helper.assertTrue(farmerAI != null, "Farmer plant assignment did not create the worker AI");
        for (int slot = 0; slot < farmerCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            farmerCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        farmerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_HOE));
        farmerCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.WHEAT_SEEDS));
        farmerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        farmerCitizen.setPos(surface.getX() + 0.5D, surface.getY() + 1.0D, surface.getZ() + 0.5D);
        farmerAI.resetAI();
        farmerAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.PREPARING));

        for (int tick = 0; tick < 500; tick++)
        {
            farmerAI.tick();
            if (level.getBlockState(surface.above()).is(Blocks.WHEAT))
            {
                helper.assertTrue(field.getFieldStage() == FarmField.Stage.PLANTED,
                  "Farmer plant cycle placed a crop without advancing the field to PLANTED");
                helper.assertTrue(countItem(farmerCitizen, Items.WHEAT_SEEDS) == 0,
                  "Farmer plant cycle did not consume the planted wheat seed");
                helper.succeed();
                return;
            }
        }

        helper.assertTrue(false,
          "Farmer AI did not plant its assigned hoed field: state=" + farmerAI.getState()
            + "; fieldStage=" + field.getFieldStage()
            + "; surface=" + level.getBlockState(surface)
            + "; crop=" + level.getBlockState(surface.above())
            + "; farmer=" + farmerCitizen.blockPosition());
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = FARMER_HOE_TEST_BATCH, timeoutTicks = 900)
    public void farmerAIHoesAssignedEmptyField(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(8, 1, 2);
        final BlockPos relativeField = new BlockPos(13, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Farmer Hoe GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Farmer hoe fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Farmer hoe fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Farmer hoe fixture Town Hall was not registered");

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "Farmer hoe fixture did not create a farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "Farmer hoe fixture registered the wrong building implementation: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        helper.assertTrue(farmer.getBuildingLevel() >= 1,
          "Farmer hoe fixture did not resolve its level-one farm blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FarmField field = FarmField.create(fieldPos);
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        field.setRadius(Direction.NORTH, 1);
        field.setRadius(Direction.SOUTH, 0);
        field.setRadius(Direction.EAST, 0);
        field.setRadius(Direction.WEST, 0);
        helper.assertTrue(field.isValidPlacement(colony),
          "Farmer hoe fixture field does not have a valid scarecrow placement");
        helper.assertTrue(colony.getBuildingManager().addField(field),
          "Farmer hoe fixture field was not registered in the colony");
        final BlockPos surface = fieldPos.north().below();

        owner.teleportTo(farmerPos.getX() + 0.5, farmerPos.getY() + 2.0, farmerPos.getZ() + 0.5);
        level.getChunkSource().move(owner);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, farmerPos.above()),
          "Waiting for the farmer chunk to tick"))
          .thenExecute(() -> startFarmerHoeWorker(helper, colony, level, farmer, farmerPos, surface, field));
    }

    private void startFarmerHoeWorker(final GameTestHelper helper, final IColony colony, final ServerLevel level,
      final BuildingFarmer farmer, final BlockPos farmerPos, final BlockPos surface, final FarmField field)
    {
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, farmerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Farmer hoe fixture could not create a live farmer citizen");
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "Farmer hoe worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Farmer hoe worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobFarmer,
          "Farmer hoe assignment did not create the farmer job");

        final AbstractEntityCitizen farmerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final EntityAIWorkFarmer farmerAI = (EntityAIWorkFarmer) citizen.getJob(JobFarmer.class).getWorkerAI();
        helper.assertTrue(farmerAI != null, "Farmer hoe assignment did not create the worker AI");
        for (int slot = 0; slot < farmerCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            farmerCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        farmerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_HOE));
        farmerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        farmerCitizen.setPos(surface.getX() + 0.5D, surface.getY() + 1.0D, surface.getZ() + 0.5D);
        farmerAI.resetAI();
        farmerAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.PREPARING));

        for (int tick = 0; tick < 700; tick++)
        {
            farmerAI.tick();
            if (level.getBlockState(surface).is(Blocks.FARMLAND))
            {
                helper.assertTrue(field.getFieldStage() == FarmField.Stage.HOED,
                  "Farmer hoe cycle did not advance the field to HOED");
                helper.assertTrue(level.isEmptyBlock(surface.above()),
                  "Farmer hoe cycle planted a crop before the field entered HOED");
                helper.succeed();
                return;
            }
        }

        helper.assertTrue(false,
          "Farmer AI did not hoe its assigned empty field: state=" + farmerAI.getState()
            + "; fieldStage=" + field.getFieldStage()
            + "; surface=" + level.getBlockState(surface)
            + "; farmer=" + farmerCitizen.blockPosition());
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = FARMER_NAVIGATION_TEST_BATCH, timeoutTicks = 2600)
    public void farmerAIWalksToAssignedFieldAndHarvestsCrop(final GameTestHelper helper)
    {
        // Require every chunk of the 35 by 15 block test area, including both endpoints.
        final BlockPos origin = helper.absolutePos(new BlockPos(20000, 0, 20000));
        for (int x = origin.getX() >> 4; x <= (origin.getX() + 34) >> 4; x++)
        {
            for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 14) >> 4; z++)
            {
                helper.getLevel().setChunkForced(x, z, true);
                helper.getLevel().getChunk(x, z);
            }
        }
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        owner.teleportTo(origin.getX() + 2.5, origin.getY() + 2.0, origin.getZ() + 2.5);
        // Mock players do not send the movement packet that normally updates player tickets.
        helper.getLevel().getChunkSource().move(owner);
        final boolean[] started = {false};
        final int[] preparationTicks = {0};
        helper.onEachTick(() -> {
            if (started[0]) { return; }
            boolean ready = true;
            for (int x = origin.getX() >> 4; x <= (origin.getX() + 34) >> 4; x++)
            {
                for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 14) >> 4; z++)
                {
                    if (!WorldUtil.isEntityChunkLoaded(helper.getLevel(), x, z))
                    {
                        ready = false;
                        if (preparationTicks[0] == 599)
                        {
                            helper.assertTrue(false, "Farm fixture chunk " + x + "," + z + " is not entity ticking (loaded="
                                + WorldUtil.isChunkLoaded(helper.getLevel(), x, z) + ", origin=" + origin + ")");
                        }
                    }
                }
            }
            if (ready)
            {
                started[0] = true;
                helper.startSequence().thenExecute(() -> startFarmerAIWalksToAssignedFieldAndHarvestsCrop(helper, owner));
            }
            else if (++preparationTicks[0] >= 600)
            {
                helper.assertTrue(false, "Fixture chunks did not become entity ticking before citizen creation: " + origin);
            }
        });
    }

    private void startFarmerAIWalksToAssignedFieldAndHarvestsCrop(final GameTestHelper helper, final ServerPlayer owner)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        // Long fixtures exceed EMPTY_STRUCTURE and must not share terrain or enemies with other tests.
        final BlockPos fixtureOffset = new BlockPos(20000, 0, 20000);
        // Extend the crop route across chunks to exercise real worker navigation.
        // This batch contains only this long-running fixture, avoiding test overlap.
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2).offset(fixtureOffset);
        final BlockPos relativeFarmer = new BlockPos(8, 1, 2).offset(fixtureOffset);
        final BlockPos relativeWarehouse = new BlockPos(2, 1, 10).offset(fixtureOffset);
        final BlockPos relativeCourierHut = new BlockPos(10, 1, 10).offset(fixtureOffset);
        final BlockPos relativeRack = new BlockPos(4, 1, 10).offset(fixtureOffset);
        final BlockPos relativeField = new BlockPos(31, 1, 2).offset(fixtureOffset);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        final BlockPos courierHutPos = helper.absolutePos(relativeCourierHut);
        final BlockPos rackPos = helper.absolutePos(relativeRack);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        for (int x = 0; x <= 34; x++)
        {
            for (int z = 0; z <= 14; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z).offset(fixtureOffset), Blocks.STONE);
            }
        }
        final BlockPos fixtureMinimum = helper.absolutePos(fixtureOffset);
        for (int chunkX = fixtureMinimum.getX() >> 4; chunkX <= (fixtureMinimum.getX() + 34) >> 4; chunkX++)
        {
            for (int chunkZ = fixtureMinimum.getZ() >> 4; chunkZ <= (fixtureMinimum.getZ() + 14) >> 4; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);
        helper.setBlock(relativeCourierHut, ModBlocks.blockHutDeliveryman);
        helper.setBlock(relativeRack, ModBlocks.blockRack);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Farmer Navigation GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Farmer navigation fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Farmer navigation fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Farmer navigation fixture Town Hall was not registered");

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "Farmer navigation fixture did not create a farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "Farmer navigation fixture registered the wrong building implementation: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        helper.assertTrue(farmer.getBuildingLevel() >= 1,
          "Farmer navigation fixture did not resolve its level-one farm blueprint");

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "Farmer navigation fixture did not create a warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding warehouseBuilding = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(warehouseBuilding instanceof BuildingWareHouse,
          "Farmer navigation fixture registered the wrong warehouse implementation: " + warehouseBuilding);
        final BuildingWareHouse warehouse = (BuildingWareHouse) warehouseBuilding;

        final BlockEntity courierHutEntity = level.getBlockEntity(courierHutPos);
        helper.assertTrue(courierHutEntity instanceof TileEntityColonyBuilding,
          "Farmer navigation fixture did not create a courier-hut block entity");
        final TileEntityColonyBuilding courierHut = (TileEntityColonyBuilding) courierHutEntity;
        courierHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        courierHut.setBlueprintPath("craftsmanship/storage/courier1.blueprint");
        courierHut.setSchematicName("courier1");
        final IBuilding courierBuilding = colony.getBuildingManager().addNewBuilding(courierHut, level);
        helper.assertTrue(courierBuilding instanceof BuildingDeliveryman,
          "Farmer navigation fixture registered the wrong courier implementation: " + courierBuilding);

        final BlockEntity rackEntity = level.getBlockEntity(rackPos);
        helper.assertTrue(rackEntity instanceof TileEntityRack,
          "Farmer navigation fixture did not create a warehouse-rack block entity");
        warehouse.registerBlockPosition(ModBlocks.blockRack, rackPos, level);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FarmField field = FarmField.create(fieldPos);
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        field.setRadius(Direction.NORTH, 0);
        field.setRadius(Direction.SOUTH, 0);
        field.setRadius(Direction.EAST, 2);
        field.setRadius(Direction.WEST, 0);
        field.setFieldStage(FarmField.Stage.PLANTED);
        helper.assertTrue(field.isValidPlacement(colony),
          "Farmer navigation fixture field does not have a valid scarecrow placement");
        helper.assertTrue(colony.getBuildingManager().addField(field),
          "Farmer navigation fixture field was not registered in the colony");

        final BlockPos cropPos = fieldPos.east();
        level.setBlock(cropPos.below(), Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(cropPos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE), 3);
        final BlockPos secondCropPos = fieldPos.east(2);
        level.setBlock(secondCropPos.below(), Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(secondCropPos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE), 3);
        helper.assertTrue(level.getBlockState(cropPos).is(Blocks.WHEAT)
            && level.getBlockState(cropPos).getValue(CropBlock.AGE) == CropBlock.MAX_AGE
            && level.getBlockState(secondCropPos).is(Blocks.WHEAT)
            && level.getBlockState(secondCropPos).getValue(CropBlock.AGE) == CropBlock.MAX_AGE,
          "Farmer navigation fixture did not retain both mature crops on farmland");

        final ICitizenData citizen = colony.getCitizenManager()
          .spawnOrCreateCivilian(null, level, farmerPos.above(), true);
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Farmer navigation fixture could not create a live farmer citizen; data=" + citizen
            + "; ticking=" + WorldUtil.isEntityBlockLoaded(level, farmerPos.above())
            + "; safeSpawn=" + EntityUtils.getSpawnPoint(level, farmerPos.above())
            + "; townHall=" + colony.getBuildingManager().hasTownHall());
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "Farmer navigation worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Farmer navigation worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobFarmer,
          "Farmer navigation assignment did not create the farmer job");

        final AbstractEntityCitizen farmerCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final EntityAIWorkFarmer farmerAI = (EntityAIWorkFarmer) citizen.getJob(JobFarmer.class).getWorkerAI();
        helper.assertTrue(farmerAI != null, "Farmer navigation assignment did not create the worker AI");

        final ICitizenData courierData = colony.getCitizenManager()
          .spawnOrCreateCitizen(null, level, courierHutPos.above());
        helper.assertTrue(courierData != null && courierData.getEntity().isPresent(),
          "Farmer navigation fixture could not create a live courier citizen");
        final WorkerBuildingModule courierWork = courierBuilding.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.delivery.get());
        helper.assertTrue(courierWork instanceof DeliverymanAssignmentModule && courierWork.assignCitizen(courierData),
          "Farmer navigation fixture could not assign its courier citizen");
        helper.assertTrue(courierData.getJob() instanceof JobDeliveryman,
          "Farmer navigation fixture did not create the deliveryman job");
        final CourierAssignmentModule couriers = warehouse.getFirstModuleOccurance(CourierAssignmentModule.class);
        helper.assertTrue(couriers != null && couriers.assignCitizen(courierData),
          "Farmer navigation fixture could not register the courier at the warehouse");
        courierData.setWorking(true);
        final AbstractEntityCitizen courier = (AbstractEntityCitizen) courierData.getEntity().get();
        final JobDeliveryman courierJob = courierData.getJob(JobDeliveryman.class);
        final TileEntityWareHouse warehouseTile = (TileEntityWareHouse) warehouse.getTileEntity();
        final TileEntityRack warehouseRack = (TileEntityRack) rackEntity;
        helper.assertTrue(courierJob != null && warehouseTile != null,
          "Farmer navigation fixture did not initialize its courier job or warehouse storage");
        for (int slot = 0; slot < courier.getInventoryCitizen().getSlots(); slot++)
        {
            courier.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }

        farmerCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_HOE));
        farmerCitizen.getCitizenItemHandler().setMainHeldItem(0);
        farmerCitizen.setPos(farmerPos.getX() + 0.5D, farmerPos.getY() + 1.0D, farmerPos.getZ() + 0.5D);
        final int startingX = farmerCitizen.blockPosition().getX();
        helper.assertTrue(farmerCitizen.blockPosition().distSqr(cropPos) > 400,
          "Farmer navigation fixture did not start more than 20 blocks from its crop: citizen="
            + farmerCitizen.blockPosition() + "; crop=" + cropPos);
        farmerAI.resetAI();
        farmerAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.PREPARING));

        final int[] farmerTicks = {0};
        final int[] furthestX = {startingX};
        final IToken<?>[] pickupRequestToken = {null};
        helper.onEachTick(() ->
        {
            farmerTicks[0]++;
            furthestX[0] = Math.max(furthestX[0], farmerCitizen.blockPosition().getX());
            final Collection<IToken<?>> pickupRequests = farmer.getOpenRequestsByRequestableType()
              .getOrDefault(TypeConstants.PICKUP, List.of());
            if (pickupRequestToken[0] == null && !pickupRequests.isEmpty())
            {
                pickupRequestToken[0] = pickupRequests.iterator().next();
            }
            final IRequest<?> pickupRequest = pickupRequestToken[0] == null
              ? null
              : colony.getRequestManager().getRequestForToken(pickupRequestToken[0]);
            if (level.isEmptyBlock(cropPos)
                  && level.isEmptyBlock(secondCropPos)
                  && pickupRequestToken[0] != null
                  && (pickupRequest == null
                    || pickupRequest.getState() == RequestState.RESOLVED
                    || pickupRequest.getState() == RequestState.COMPLETED)
                  && warehouseRack.getCount(new ItemStack(Items.WHEAT), true, false) >= 2
                  && countItem(courier, Items.WHEAT) == 0
                  && !courierJob.getTaskQueue().contains(pickupRequestToken[0]))
            {
                helper.assertTrue(furthestX[0] > startingX,
                  "Farmer worker AI harvested without navigating away from its starting position: startX=" + startingX
                    + "; furthestX=" + furthestX[0]);
                helper.assertTrue(pickupRequest == null
                    || pickupRequest.getState() == RequestState.RESOLVED
                    || pickupRequest.getState() == RequestState.COMPLETED,
                  "Courier pickup request did not reach a terminal state: "
                    + (pickupRequest == null ? "removed" : pickupRequest.getState()));
                helper.assertTrue(warehouseTile.hasMatchingItemStackInWarehouse(new ItemStack(Items.WHEAT), 2, true),
                  "Courier deposited less than two harvested wheat items into the Warehouse");
                helper.succeed();
            }
            else if (farmerTicks[0] >= 2300)
            {
                helper.assertTrue(false,
                  "Farmer/Courier cycle did not navigate, harvest two crops, deposit and complete the Warehouse pickup: state=" + farmerAI.getState()
                    + "; crop=" + level.getBlockState(cropPos)
                    + "; secondCrop=" + level.getBlockState(secondCropPos)
                    + "; farmer=" + farmerCitizen.blockPosition()
                    + "; furthestX=" + furthestX[0]
                    + "; citizenWheat=" + countItem(farmerCitizen, Items.WHEAT)
                    + "; storedWheat=" + countItem(farmer, Items.WHEAT)
                    + "; pickupRequests=" + pickupRequests.size()
                    + "; pickupToken=" + pickupRequestToken[0]
                    + "; pickupState=" + (pickupRequest == null ? "missing" : pickupRequest.getState())
                    + "; courier=" + courier.blockPosition()
                    + "; courierAI=" + (courierJob.getWorkerAI() == null ? "missing" : courierJob.getWorkerAI().getState())
                    + "; courierQueue=" + courierJob.getTaskQueue()
                    + "; courierWheat=" + countItem(courier, Items.WHEAT)
                    + "; warehouseWheat=" + warehouseRack.getCount(new ItemStack(Items.WHEAT), true, false)
                    + "; farmerNavigationDone=" + farmerCitizen.getNavigation().isDone());
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_fabric_mixer", timeoutTicks = 900)
    public void mixerRecoversBothRequestedBlocksAndLeavesTheOtherColor(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos town = new BlockPos(2, 1, 2);
        final BlockPos hut = new BlockPos(10, 1, 2);
        for (int x = 0; x < 16; ++x)
        {
            for (int z = 0; z < 6; ++z) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        helper.setBlock(town, ModBlocks.blockHutTownHall);
        helper.setBlock(hut, ModBlocks.blockHutConcreteMixer);
        final IColony colony = IColonyManager.getInstance().createColony(level, helper.absolutePos(town),
          helper.makeMockServerPlayerInLevel(), "Mixer GameTest", Constants.DEFAULT_STYLE);
        final BlockPos site = helper.absolutePos(hut);
        for (final var pos : List.of(helper.absolutePos(town), site))
        {
            final TileEntityColonyBuilding tile = (TileEntityColonyBuilding) level.getBlockEntity(pos);
            tile.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
            tile.setBlueprintPath(pos.equals(site) ? "craftsmanship/luxury/concretemixer1.blueprint" : "fundamentals/townhall1.blueprint");
            tile.setSchematicName(pos.equals(site) ? "concretemixer1" : "townhall1");
            helper.assertTrue(colony.getBuildingManager().addNewBuilding(tile, level) != null, "Could not register workshop fixture");
        }
        final var mixer = (BuildingConcreteMixer) colony.getBuildingManager().getBuilding(site);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, helper.absolutePos(town), 4, level, true);
        final BlockPos blue = site.west(), first = site.east(), second = site.south();
        final var shallow = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 7);
        final var deeper = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 4);
        mixer.registerBlockPosition(shallow, blue, level);
        mixer.registerBlockPosition(deeper, first, level);
        mixer.registerBlockPosition(deeper, second, level);
        mixer.registerBlockPosition(deeper, second, level);
        level.setBlock(blue, Blocks.BLUE_CONCRETE.defaultBlockState(), 3);
        level.setBlock(first, Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(second, deeper, 3);
        final var saved = mixer.serializeNBT();
        mixer.deserializeNBT(saved);
        helper.assertTrue(second.equals(mixer.getBlockToPlace()) && blue.equals(mixer.getBlockToMine()),
          "The shallowest occupied position masked a free channel, or a water source was selected");

        final var module = mixer.getFirstModuleOccurance(BuildingConcreteMixer.CraftingModule.class);
        module.checkForWorkerSpecificRecipes();
        final IRecipeStorage recipe = module.getFirstRecipe(new ItemStack(Items.RED_CONCRETE));
        helper.assertTrue(recipe != null, "Missing powder recipe");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, site.above());
        final WorkerBuildingModule assignment = mixer.getModuleMatching(WorkerBuildingModule.class,
          entry -> entry.getJobEntry() == ModJobs.concreteMixer.get());
        helper.assertTrue(assignment != null && assignment.assignCitizen(citizen), "Mixer rejected assignment");
        final var worker = citizen.getEntity().orElseThrow();
        final JobConcreteMixer job = citizen.getJob(JobConcreteMixer.class);
        final var inventory = worker.getInventoryCitizen();
        for (int i = 0; i < inventory.getSlots(); ++i) inventory.setStackInSlot(i, ItemStack.EMPTY);
        inventory.setStackInSlot(0, new ItemStack(Items.STONE_PICKAXE));
        inventory.setStackInSlot(1, new ItemStack(Items.RED_CONCRETE_POWDER, 2));
        inventory.setStackInSlot(2, new ItemStack(Items.RED_CONCRETE));
        worker.getCitizenItemHandler().setMainHeldItem(0);
        worker.setPos(site.getX() + 0.5D, site.getY() + 1.0D, site.getZ() + 0.5D);
        final var manager = colony.getRequestManager();
        final var token = manager.createRequest(mixer.getRequester(), new PublicCrafting(recipe.getPrimaryOutput(), 2, recipe.getToken()));
        final IRequest<?> task = manager.getRequestForToken(token);
        manager.assignRequest(token);
        helper.assertTrue(job.getCurrentTask() == task, "Could not schedule pending mixer task " + task.getState());
        helper.assertTrue(!WorkerUtil.placeConcretePowder(worker, first, 1) && inventory.getStackInSlot(1).getCount() == 2,
          "Placing into a source consumed powder");
        level.setBlock(first, deeper, 3);
        helper.assertTrue(WorkerUtil.placeConcretePowder(worker, first, 1) && WorkerUtil.placeConcretePowder(worker, second, 1)
                && inventory.getStackInSlot(1).isEmpty() && mixer.outputBlockCountInWorld(recipe.getPrimaryOutput()) == 2
                && first.equals(mixer.getBlockToMine(recipe.getPrimaryOutput())),
          "Wrong hardened color, duplicate worksite, or incorrect powder debit");
        final var mixerAI = job.getWorkerAI();
        mixerAI.resetAI();
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            mixerAI.tick();
            helper.assertTrue(level.getBlockState(blue).is(Blocks.BLUE_CONCRETE), "Red order mined a blue block");
            if (task.getState() == RequestState.COMPLETED || task.getState() == RequestState.RESOLVED || task.getState() == RequestState.RECEIVED)
            {
                helper.assertTrue(!job.ownsTask(token) && mixer.outputBlockCountInWorld(recipe.getPrimaryOutput()) == 0
                      && countItem(mixer, Items.RED_CONCRETE) == 3 && countItem(worker, Items.RED_CONCRETE) == 0
                      && task.getDeliveries().size() == 1 && task.getDeliveries().get(0).getCount() == 2
                      && task.getDeliveries().get(0).is(Items.RED_CONCRETE),
                  "The finished task counted old stock, lost output, or completed before unloading");
                helper.succeed();
            }
            else if (++ticks[0] > 860 || task.getState() == RequestState.FAILED)
            {
                helper.assertTrue(false, "Mixer stalled " + mixerAI.getState() + " / " + task.getState() + " / " + job.getCraftCounter());
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = CRUSHER_TEST_BATCH, timeoutTicks = 1200)
    public void crusherAIConsumesCustomRecipeAndProducesOutput(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeCrusher = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos crusherPos = helper.absolutePos(relativeCrusher);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeCrusher, ModBlocks.blockHutCrusher);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Crusher GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Crusher fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Crusher fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Crusher fixture Town Hall was not registered");

        final BlockEntity crusherEntity = level.getBlockEntity(crusherPos);
        helper.assertTrue(crusherEntity instanceof TileEntityColonyBuilding,
          "Crusher fixture did not create a Crusher block entity");
        final TileEntityColonyBuilding crusherHut = (TileEntityColonyBuilding) crusherEntity;
        crusherHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        crusherHut.setBlueprintPath("craftsmanship/masonry/crusher1.blueprint");
        crusherHut.setSchematicName("crusher1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(crusherHut, level);
        helper.assertTrue(registered instanceof BuildingCrusher,
          "Crusher fixture registered the wrong building implementation: " + registered);
        final BuildingCrusher crusher = (BuildingCrusher) registered;
        helper.assertTrue(crusher.getBuildingLevel() >= 1,
          "Crusher fixture did not resolve its level-one blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final AbstractCraftingBuildingModule craftingModule = crusher.getFirstModuleOccurance(BuildingCrusher.CraftingModule.class);
        helper.assertTrue(craftingModule != null, "Crusher fixture did not register its custom crafting module");
        craftingModule.checkForWorkerSpecificRecipes();
        final IRecipeStorage recipe = craftingModule.getFirstRecipe(stack -> stack.is(Items.GRAVEL));
        helper.assertTrue(recipe != null, "Crusher fixture did not load the default cobblestone-to-gravel recipe");
        helper.assertTrue(recipe.getCleanedInput().size() == 1,
          "Crusher fixture selected an unexpected multi-input recipe: " + recipe.getCleanedInput());
        crusher.getSetting(BuildingCrusher.MODE).set(recipe);
        crusher.getSetting(BuildingCrusher.DAILY_LIMIT).setValue(1);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, crusherPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Crusher fixture could not create a live Crusher citizen");
        final WorkerBuildingModule workerModule = crusher.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.crusher.get());
        helper.assertTrue(workerModule != null, "Crusher worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Crusher worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobCrusher,
          "Crusher assignment did not create the Crusher job");

        final AbstractEntityCitizen crusherCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < crusherCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            crusherCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        final ItemStack input = recipe.getCleanedInput().get(0).getItemStack().copy();
        input.setCount(recipe.getCleanedInput().get(0).getAmount());
        crusherCitizen.getInventoryCitizen().setStackInSlot(0, input);
        crusherCitizen.setPos(crusherPos.getX() + 0.5D, crusherPos.getY() + 1.0D, crusherPos.getZ() + 0.5D);

        final int inputBefore = countItem(crusherCitizen, input.getItem());
        final int outputBefore = countItem(crusherCitizen, recipe.getPrimaryOutput().getItem());
        final EntityAIWorkCrusher crusherAI = citizen.getJob(JobCrusher.class).getWorkerAI();
        helper.assertTrue(crusherAI != null, "Crusher assignment did not create the worker AI");
        crusherAI.resetAI();

        final int[] crusherTicks = {0};
        helper.onEachTick(() ->
        {
            crusherTicks[0]++;
            crusherAI.tick();
            if (countItem(crusherCitizen, recipe.getPrimaryOutput().getItem()) >= outputBefore + recipe.getPrimaryOutput().getCount())
            {
                helper.assertTrue(countItem(crusherCitizen, input.getItem()) <= inputBefore - input.getCount(),
                  "Crusher AI produced output without consuming its custom recipe input");
                helper.assertTrue(crusher.getCurrentDailyQuantity() == 1,
                  "Crusher AI did not advance its daily production counter");
                helper.succeed();
            }
            else if (crusherTicks[0] >= 1100)
            {
                helper.assertTrue(false,
                  "Crusher AI did not complete its custom recipe: state=" + crusherAI.getState()
                    + "; input=" + countItem(crusherCitizen, input.getItem())
                    + "; output=" + countItem(crusherCitizen, recipe.getPrimaryOutput().getItem())
                    + "; daily=" + crusher.getCurrentDailyQuantity()
                    + "; citizen=" + crusherCitizen.blockPosition());
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = STONEMASON_TEST_BATCH, timeoutTicks = 1200)
    public void stonemasonRequestAssignsWorkerAndCompletesCustomRecipe(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeStonemason = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos stonemasonPos = helper.absolutePos(relativeStonemason);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeStonemason, ModBlocks.blockHutStonemason);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Stonemason GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Stonemason fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Stonemason fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Stonemason fixture Town Hall was not registered");

        final BlockEntity stonemasonEntity = level.getBlockEntity(stonemasonPos);
        helper.assertTrue(stonemasonEntity instanceof TileEntityColonyBuilding,
          "Stonemason fixture did not create a Stonemason block entity");
        final TileEntityColonyBuilding stonemasonHut = (TileEntityColonyBuilding) stonemasonEntity;
        stonemasonHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        stonemasonHut.setBlueprintPath("craftsmanship/masonry/stonemason1.blueprint");
        stonemasonHut.setSchematicName("stonemason1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(stonemasonHut, level);
        helper.assertTrue(registered instanceof BuildingStonemason,
          "Stonemason fixture registered the wrong building implementation: " + registered);
        final BuildingStonemason stonemason = (BuildingStonemason) registered;
        helper.assertTrue(stonemason.getBuildingLevel() >= 1,
          "Stonemason fixture did not resolve its level-one blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final AbstractCraftingBuildingModule craftingModule = stonemason.getFirstModuleOccurance(BuildingStonemason.CraftingModule.class);
        helper.assertTrue(craftingModule != null, "Stonemason fixture did not register its crafting module");
        craftingModule.checkForWorkerSpecificRecipes();
        final IRecipeStorage recipe = craftingModule.getFirstRecipe(stack -> stack.is(Items.SANDSTONE));
        helper.assertTrue(recipe != null, "Stonemason fixture did not load the sandstone recipe");
        helper.assertTrue(recipe.getCleanedInput().size() == 2,
          "Stonemason fixture selected an unexpected sandstone recipe: " + recipe.getCleanedInput());
        helper.assertTrue(recipe.getCleanedInput().stream().anyMatch(input -> input.getItemStack().is(Items.COBBLESTONE)),
          "Stonemason sandstone recipe is missing its cobblestone input: " + recipe.getCleanedInput());
        helper.assertTrue(recipe.getCleanedInput().stream().anyMatch(input -> input.getItemStack().is(Items.SAND)),
          "Stonemason sandstone recipe is missing its sand input: " + recipe.getCleanedInput());

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, stonemasonPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Stonemason fixture could not create a live Stonemason citizen");
        final WorkerBuildingModule workerModule = stonemason.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.stoneMason.get());
        helper.assertTrue(workerModule != null, "Stonemason worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Stonemason worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobStonemason,
          "Stonemason assignment did not create the Stonemason job");

        final AbstractEntityCitizen stonemasonCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < stonemasonCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            stonemasonCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        int inputSlot = 0;
        for (final ItemStorage inputStorage : recipe.getCleanedInput())
        {
            final ItemStack input = inputStorage.getItemStack().copy();
            input.setCount(inputStorage.getAmount());
            stonemasonCitizen.getInventoryCitizen().setStackInSlot(inputSlot++, input);
        }
        stonemasonCitizen.setPos(stonemasonPos.getX() + 0.5D, stonemasonPos.getY() + 1.0D, stonemasonPos.getZ() + 0.5D);

        final int cobblestoneBefore = countItem(stonemasonCitizen, Items.COBBLESTONE);
        final int sandBefore = countItem(stonemasonCitizen, Items.SAND);
        final int outputBefore = countItem(stonemasonCitizen, recipe.getPrimaryOutput().getItem());
        final JobStonemason job = citizen.getJob(JobStonemason.class);
        final EntityAIWorkStonemason stonemasonAI = job.getWorkerAI();
        helper.assertTrue(stonemasonAI != null, "Stonemason assignment did not create the worker AI");

        final IToken<?> requestToken = colony.getRequestManager().createRequest(
          stonemason.getRequester(), new Stack(recipe.getPrimaryOutput().copy()));
        final IRequest<?> outputRequest = colony.getRequestManager().getRequestForToken(requestToken);
        helper.assertTrue(outputRequest != null && outputRequest.getState() == RequestState.CREATED,
          "Stonemason output request was not registered before assignment: " + (outputRequest == null ? "null" : outputRequest.getState()));
        colony.getRequestManager().assignRequest(requestToken);
        final IRequestResolver<?> resolver = colony.getRequestManager().getResolverForRequest(requestToken);
        helper.assertTrue(resolver instanceof PrivateWorkerCraftingRequestResolver,
          "Stonemason output request was not handled by the private worker resolver: " + resolver);
        helper.assertTrue(outputRequest.getState() == RequestState.COMPLETED,
          "Stonemason output request did not complete synchronously: " + outputRequest.getState());
        helper.assertTrue(outputRequest.getChildren().isEmpty(),
          "Stonemason completed output but retained request children: " + outputRequest.getChildren());
        helper.assertTrue(countItem(stonemason, recipe.getPrimaryOutput().getItem())
              >= outputBefore + recipe.getPrimaryOutput().getCount(),
          "Stonemason did not place the custom recipe output in an assigned building handler: output="
            + countItem(stonemason, recipe.getPrimaryOutput().getItem()));
        helper.assertTrue(countItem(stonemasonCitizen, Items.COBBLESTONE) == cobblestoneBefore - 1,
          "Stonemason consumed an unexpected amount of cobblestone: before=" + cobblestoneBefore
            + "; after=" + countItem(stonemasonCitizen, Items.COBBLESTONE));
        helper.assertTrue(countItem(stonemasonCitizen, Items.SAND) == sandBefore - 1,
          "Stonemason consumed an unexpected amount of sand: before=" + sandBefore
            + "; after=" + countItem(stonemasonCitizen, Items.SAND));
        helper.assertTrue(job.getTaskQueue().isEmpty() && job.getAssignedTasks().isEmpty(),
          "Stonemason completed output but retained the crafting task: queue=" + job.getTaskQueue()
            + "; assigned=" + job.getAssignedTasks());
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = STONE_SMELTERY_TEST_BATCH, timeoutTicks = 1400)
    public void stoneSmelteryRequestUsesRegisteredFurnaceAndCompletesVanillaSmelting(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeSmeltery = new BlockPos(10, 1, 2);
        final BlockPos relativeFurnace = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos smelteryPos = helper.absolutePos(relativeSmeltery);
        final BlockPos furnacePos = helper.absolutePos(relativeFurnace);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeSmeltery, ModBlocks.blockHutStoneSmeltery);
        helper.setBlock(relativeFurnace, Blocks.FURNACE);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Stone Smeltery GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Stone Smeltery fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Stone Smeltery fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Stone Smeltery fixture Town Hall was not registered");

        final BlockEntity smelteryEntity = level.getBlockEntity(smelteryPos);
        helper.assertTrue(smelteryEntity instanceof TileEntityColonyBuilding,
          "Stone Smeltery fixture did not create a building block entity");
        final TileEntityColonyBuilding smelteryHut = (TileEntityColonyBuilding) smelteryEntity;
        smelteryHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        smelteryHut.setBlueprintPath("craftsmanship/masonry/stonesmeltery1.blueprint");
        smelteryHut.setSchematicName("stonesmeltery1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(smelteryHut, level);
        helper.assertTrue(registered instanceof BuildingStoneSmeltery,
          "Stone Smeltery fixture registered the wrong building implementation: " + registered);
        final BuildingStoneSmeltery smeltery = (BuildingStoneSmeltery) registered;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FurnaceUserModule furnaceModule = smeltery.getFirstModuleOccurance(FurnaceUserModule.class);
        helper.assertTrue(furnaceModule != null, "Stone Smeltery fixture did not register its furnace module");
        smeltery.registerBlockPosition(Blocks.FURNACE.defaultBlockState(), furnacePos, level);
        helper.assertTrue(furnaceModule.getFurnaces().contains(furnacePos),
          "Stone Smeltery fixture did not register the placed furnace");
        helper.assertTrue(level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity,
          "Stone Smeltery fixture did not create a furnace block entity");

        final ItemListModule fuelModule = smeltery.getModuleMatching(
          ItemListModule.class, module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        helper.assertTrue(fuelModule != null, "Stone Smeltery fixture did not register its fuel list");
        fuelModule.addItem(new ItemStorage(new ItemStack(Items.DRIED_KELP_BLOCK)));

        final BuildingStoneSmeltery.SmeltingModule craftingModule =
          smeltery.getFirstModuleOccurance(BuildingStoneSmeltery.SmeltingModule.class);
        helper.assertTrue(craftingModule != null, "Stone Smeltery fixture did not register its smelting module");
        final IToken<?> recipeToken = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        final IRecipeStorage recipe = StandardFactoryController.getInstance().getNewInstance(
          TypeConstants.RECIPE, recipeToken, List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE))), 1,
          new ItemStack(Items.STONE), Blocks.FURNACE);
        final IToken<?> storedRecipeToken = IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(recipe);
        helper.assertTrue(craftingModule.addRecipe(storedRecipeToken),
          "Stone Smeltery fixture rejected its furnace recipe");
        final IRecipeStorage storedRecipe = craftingModule.getFirstRecipe(stack -> stack.is(Items.STONE));
        helper.assertTrue(storedRecipe != null && storedRecipe.getIntermediate() == Blocks.FURNACE,
          "Stone Smeltery fixture did not retain the furnace recipe: " + storedRecipe);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, smelteryPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Stone Smeltery fixture could not create a live worker citizen");
        final WorkerBuildingModule workerModule = smeltery.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.stoneSmeltery.get());
        helper.assertTrue(workerModule != null, "Stone Smeltery worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Stone Smeltery worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobStoneSmeltery,
          "Stone Smeltery assignment did not create the Stone Smeltery job");

        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        worker.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.COBBLESTONE));
        worker.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.DRIED_KELP_BLOCK));
        worker.setPos(furnacePos.getX() + 1.5D, furnacePos.getY() + 1.0D, furnacePos.getZ() + 0.5D);

        final JobStoneSmeltery job = citizen.getJob(JobStoneSmeltery.class);
        final EntityAIWorkStoneSmeltery smelteryAI = job.getWorkerAI();
        helper.assertTrue(smelteryAI != null, "Stone Smeltery assignment did not create the worker AI");
        final IToken<?> parentToken = colony.getRequestManager().createRequest(
          smeltery.getRequester(), new Stack(storedRecipe.getPrimaryOutput().copy()));
        final IRequest<?> parentTask = colony.getRequestManager().getRequestForToken(parentToken);
        helper.assertTrue(parentTask != null && parentTask.getState() == RequestState.CREATED,
          "Stone Smeltery parent request was not registered before assignment: "
            + (parentTask == null ? "null" : parentTask.getState()));
        colony.getRequestManager().assignRequest(parentToken);
        helper.assertTrue(parentTask.getState() == RequestState.IN_PROGRESS && parentTask.getChildren().size() == 1,
          "Stone Smeltery public resolver did not create one child crafting task: state=" + parentTask.getState()
            + "; children=" + parentTask.getChildren());
        final IToken<?> taskToken = parentTask.getChildren().iterator().next();
        final IRequest<?> task = colony.getRequestManager().getRequestForToken(taskToken);
        helper.assertTrue(task != null && task.getRequest() instanceof PublicCrafting
              && task.getState() == RequestState.IN_PROGRESS,
          "Stone Smeltery child task was not assigned as PublicCrafting: "
            + (task == null ? "null" : task.getRequest() + "/" + task.getState()));
        final IRequestResolver<?> taskResolver = colony.getRequestManager().getResolverForRequest(taskToken);
        helper.assertTrue(taskResolver instanceof PublicWorkerCraftingProductionResolver,
          "Stone Smeltery worker task was not handled by the public worker resolver: " + taskResolver);
        helper.assertTrue(job.getTaskQueue().contains(taskToken) && job.getAssignedTasks().isEmpty(),
          "Stone Smeltery resolver did not move the task into the worker queue: queue=" + job.getTaskQueue()
            + "; assigned=" + job.getAssignedTasks());
        smelteryAI.resetAI();

        final int cobblestoneBefore = countItem(worker, Items.COBBLESTONE);
        final int fuelBefore = countItem(worker, Items.DRIED_KELP_BLOCK);
        final int stoneBefore = countItem(worker, Items.STONE);
        final int storedStoneBefore = countItem(smeltery, Items.STONE);
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            ticks[0]++;
            smelteryAI.tick();
            final BlockEntity entity = level.getBlockEntity(furnacePos);
            final FurnaceBlockEntity furnace = entity instanceof FurnaceBlockEntity ? (FurnaceBlockEntity) entity : null;
            if (task.getState() == RequestState.RESOLVED
                  || task.getState() == RequestState.COMPLETED
                  || task.getState() == RequestState.RECEIVED)
            {
                helper.assertTrue(furnace != null, "Stone Smeltery request resolved without a furnace entity");
                helper.assertTrue(countItem(worker, Items.STONE) + countItem(smeltery, Items.STONE)
                      >= stoneBefore + storedStoneBefore + 1,
                  "Stone Smeltery resolved its request without retaining the stone in the worker or building inventory");
                helper.assertTrue(countItem(worker, Items.COBBLESTONE) == cobblestoneBefore - 1,
                  "Stone Smeltery consumed an unexpected amount of cobblestone");
                helper.assertTrue(countItem(worker, Items.DRIED_KELP_BLOCK) < fuelBefore,
                  "Stone Smeltery completed without consuming furnace fuel");
                helper.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).isEmpty(),
                  "Stone Smeltery resolved its request while leaving furnace input/output behind: input="
                    + furnace.getItem(0) + "; output=" + furnace.getItem(2));
                helper.assertTrue(job.getTaskQueue().isEmpty() && job.getAssignedTasks().isEmpty(),
                  "Stone Smeltery completed output with a retained crafting task: queue=" + job.getTaskQueue()
                    + "; assigned=" + job.getAssignedTasks());
                helper.succeed();
            }
            else if (ticks[0] >= 1300)
            {
                helper.assertTrue(false,
                  "Stone Smeltery did not complete its furnace request: state=" + task.getState()
                    + "; ai=" + smelteryAI.getState()
                    + "; progress=" + job.getProgress()
                    + "; craftCounter=" + job.getCraftCounter()
                    + "; input=" + countItem(worker, Items.COBBLESTONE)
                    + "; fuel=" + countItem(worker, Items.DRIED_KELP_BLOCK)
                    + "; output=" + countItem(worker, Items.STONE)
                    + "; furnace=" + (furnace == null ? "null" : furnace.getItem(0) + "/" + furnace.getItem(1) + "/" + furnace.getItem(2)));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = SMELTERY_TEST_BATCH, timeoutTicks = 1200)
    public void smelteryWorkerUsesRegisteredFurnaceAndSmeltsRawOre(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeSmeltery = new BlockPos(10, 1, 2);
        final BlockPos relativeFurnace = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos smelteryPos = helper.absolutePos(relativeSmeltery);
        final BlockPos furnacePos = helper.absolutePos(relativeFurnace);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeSmeltery, ModBlocks.blockHutSmeltery);
        helper.setBlock(relativeFurnace, Blocks.FURNACE);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Smeltery GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Smeltery fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Smeltery fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Smeltery fixture Town Hall was not registered");

        final BlockEntity smelteryEntity = level.getBlockEntity(smelteryPos);
        helper.assertTrue(smelteryEntity instanceof TileEntityColonyBuilding,
          "Smeltery fixture did not create a building block entity");
        final TileEntityColonyBuilding smelteryHut = (TileEntityColonyBuilding) smelteryEntity;
        smelteryHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        smelteryHut.setBlueprintPath("craftsmanship/metallurgy/smeltery1.blueprint");
        smelteryHut.setSchematicName("smeltery1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(smelteryHut, level);
        helper.assertTrue(registered instanceof BuildingSmeltery,
          "Smeltery fixture registered the wrong building implementation: " + registered);
        final BuildingSmeltery smeltery = (BuildingSmeltery) registered;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FurnaceUserModule furnaceModule = smeltery.getFirstModuleOccurance(FurnaceUserModule.class);
        helper.assertTrue(furnaceModule != null, "Smeltery fixture did not register its furnace module");
        smeltery.registerBlockPosition(Blocks.FURNACE.defaultBlockState(), furnacePos, level);
        helper.assertTrue(furnaceModule.getFurnaces().contains(furnacePos),
          "Smeltery fixture did not register the placed furnace");
        helper.assertTrue(level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity,
          "Smeltery fixture did not create a furnace block entity");

        final ItemListModule fuelModule = smeltery.getModuleMatching(
          ItemListModule.class, module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        helper.assertTrue(fuelModule != null, "Smeltery fixture did not register its fuel list");
        fuelModule.addItem(new ItemStorage(new ItemStack(Items.DRIED_KELP_BLOCK)));

        // This fixture extends past the template chunk. A loaded chunk may not be entity ticking yet.
        owner.teleportTo(smelteryPos.getX() + 0.5, smelteryPos.getY() + 2.0, smelteryPos.getZ() + 0.5);
        level.getChunkSource().move(owner);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, smelteryPos.above()),
          "Smeltery fixture is waiting for the worker chunk to tick"))
          .thenExecute(() -> startSmelteryWorker(helper, colony, level, smeltery, smelteryPos, furnacePos));
    }

    private void startSmelteryWorker(final GameTestHelper helper, final IColony colony, final ServerLevel level,
      final BuildingSmeltery smeltery, final BlockPos smelteryPos, final BlockPos furnacePos)
    {
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, smelteryPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Smeltery fixture could not create a live worker citizen");
        final WorkerBuildingModule workerModule = smeltery.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.smelter.get());
        helper.assertTrue(workerModule != null, "Smeltery worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Smeltery worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobSmelter,
          "Smeltery assignment did not create the smelter job");

        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        worker.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.RAW_IRON));
        worker.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.DRIED_KELP_BLOCK));
        worker.setPos(furnacePos.getX() + 1.5D, furnacePos.getY() + 1.0D, furnacePos.getZ() + 0.5D);

        final JobSmelter job = citizen.getJob(JobSmelter.class);
        final EntityAIWorkSmelter smelterAI = job.getWorkerAI();
        helper.assertTrue(smelterAI != null, "Smeltery assignment did not create the worker AI");
        smelterAI.resetAI();

        final int oreBefore = countItem(worker, Items.RAW_IRON);
        final int fuelBefore = countItem(worker, Items.DRIED_KELP_BLOCK);
        final int ingotBefore = countItem(worker, Items.IRON_INGOT);
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            ticks[0]++;
            smelterAI.tick();
            final BlockEntity entity = level.getBlockEntity(furnacePos);
            final FurnaceBlockEntity furnace = entity instanceof FurnaceBlockEntity ? (FurnaceBlockEntity) entity : null;
            if (furnace != null
                  && countItem(worker, Items.IRON_INGOT) >= ingotBefore + 1
                  && countItem(worker, Items.RAW_IRON) == oreBefore - 1
                  && countItem(worker, Items.DRIED_KELP_BLOCK) < fuelBefore
                  && furnace.getItem(0).isEmpty()
                  && furnace.getItem(2).isEmpty())
            {
                helper.succeed();
            }
            else if (ticks[0] >= 1100)
            {
                helper.assertTrue(false,
                  "Smeltery did not complete its raw-ore furnace cycle: ai=" + smelterAI.getState()
                    + "; ore=" + countItem(worker, Items.RAW_IRON)
                    + "; fuel=" + countItem(worker, Items.DRIED_KELP_BLOCK)
                    + "; ingot=" + countItem(worker, Items.IRON_INGOT)
                    + "; furnace=" + (furnace == null ? "null" : furnace.getItem(0) + "/" + furnace.getItem(1) + "/" + furnace.getItem(2)));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BAKER_TEST_BATCH, timeoutTicks = 1400)
    public void bakerWorkerUsesRegisteredFurnaceAndBakesBread(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBaker = new BlockPos(10, 1, 2);
        final BlockPos relativeFurnace = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos bakerPos = helper.absolutePos(relativeBaker);
        final BlockPos furnacePos = helper.absolutePos(relativeFurnace);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBaker, ModBlocks.blockHutBaker);
        helper.setBlock(relativeFurnace, Blocks.FURNACE);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Baker GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Baker fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Baker fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Baker fixture Town Hall was not registered");

        final BlockEntity bakerEntity = level.getBlockEntity(bakerPos);
        helper.assertTrue(bakerEntity instanceof TileEntityColonyBuilding,
          "Baker fixture did not create a building block entity");
        final TileEntityColonyBuilding bakerHut = (TileEntityColonyBuilding) bakerEntity;
        bakerHut.setStructurePack(StructurePacks.getStructurePack(Constants.STORAGE_STYLE));
        bakerHut.setBlueprintPath("craftsmanship/luxury/baker1.blueprint");
        bakerHut.setSchematicName("baker1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(bakerHut, level);
        helper.assertTrue(registered instanceof BuildingBaker,
          "Baker fixture registered the wrong building implementation: " + registered);
        final BuildingBaker baker = (BuildingBaker) registered;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FurnaceUserModule furnaceModule = baker.getFirstModuleOccurance(FurnaceUserModule.class);
        helper.assertTrue(furnaceModule != null, "Baker fixture did not register its furnace module");
        baker.registerBlockPosition(Blocks.FURNACE.defaultBlockState(), furnacePos, level);
        helper.assertTrue(furnaceModule.getFurnaces().contains(furnacePos),
          "Baker fixture did not register the placed furnace");
        helper.assertTrue(level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity,
          "Baker fixture did not create a furnace block entity");

        final ItemListModule fuelModule = baker.getModuleMatching(
          ItemListModule.class, module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        helper.assertTrue(fuelModule != null, "Baker fixture did not register its fuel list");
        fuelModule.addItem(new ItemStorage(new ItemStack(Items.DRIED_KELP_BLOCK)));

        final BuildingBaker.SmeltingModule smeltingModule =
          baker.getFirstModuleOccurance(BuildingBaker.SmeltingModule.class);
        helper.assertTrue(smeltingModule != null, "Baker fixture did not register its smelting module");
        smeltingModule.checkForWorkerSpecificRecipes();
        final IRecipeStorage storedRecipe = smeltingModule.getFirstRecipe(stack -> stack.is(Items.BREAD));
        helper.assertTrue(storedRecipe != null && storedRecipe.getIntermediate() == Blocks.FURNACE,
          "Baker fixture did not load the generated bread furnace recipe: " + storedRecipe);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, bakerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Baker fixture could not create a live worker citizen");
        final WorkerBuildingModule workerModule = baker.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.baker.get());
        helper.assertTrue(workerModule != null, "Baker worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Baker worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobBaker,
          "Baker assignment did not create the baker job");

        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        worker.getInventoryCitizen().setStackInSlot(0, new ItemStack(ModItems.breadDough));
        worker.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.DRIED_KELP_BLOCK));
        worker.setPos(furnacePos.getX() + 1.5D, furnacePos.getY() + 1.0D, furnacePos.getZ() + 0.5D);

        final JobBaker job = citizen.getJob(JobBaker.class);
        final EntityAIWorkBaker bakerAI = job.getWorkerAI();
        helper.assertTrue(bakerAI != null, "Baker assignment did not create the worker AI");
        final IToken<?> parentToken = colony.getRequestManager().createRequest(
          baker.getRequester(), new Stack(storedRecipe.getPrimaryOutput().copy()));
        final IRequest<?> parentTask = colony.getRequestManager().getRequestForToken(parentToken);
        helper.assertTrue(parentTask != null && parentTask.getState() == RequestState.CREATED,
          "Baker parent request was not registered before assignment: "
            + (parentTask == null ? "null" : parentTask.getState()));
        colony.getRequestManager().assignRequest(parentToken);
        helper.assertTrue(parentTask.getState() == RequestState.IN_PROGRESS && parentTask.getChildren().size() == 1,
          "Baker public resolver did not create one child crafting task: state=" + parentTask.getState()
            + "; children=" + parentTask.getChildren());
        final IToken<?> taskToken = parentTask.getChildren().iterator().next();
        final IRequest<?> task = colony.getRequestManager().getRequestForToken(taskToken);
        helper.assertTrue(task != null && task.getRequest() instanceof PublicCrafting
              && task.getState() == RequestState.IN_PROGRESS,
          "Baker child task was not assigned as PublicCrafting: "
            + (task == null ? "null" : task.getRequest() + "/" + task.getState()));
        final IRequestResolver<?> taskResolver = colony.getRequestManager().getResolverForRequest(taskToken);
        helper.assertTrue(taskResolver instanceof PublicWorkerCraftingProductionResolver,
          "Baker worker task was not handled by the public worker resolver: " + taskResolver);
        helper.assertTrue(job.getTaskQueue().contains(taskToken) && job.getAssignedTasks().isEmpty(),
          "Baker resolver did not move the task into the worker queue: queue=" + job.getTaskQueue()
            + "; assigned=" + job.getAssignedTasks());
        bakerAI.resetAI();

        final int doughBefore = countItem(worker, ModItems.breadDough);
        final int fuelBefore = countItem(worker, Items.DRIED_KELP_BLOCK);
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            ticks[0]++;
            bakerAI.tick();
            final BlockEntity entity = level.getBlockEntity(furnacePos);
            final FurnaceBlockEntity furnace = entity instanceof FurnaceBlockEntity ? (FurnaceBlockEntity) entity : null;
            if ((task.getState() == RequestState.RESOLVED
                  || task.getState() == RequestState.COMPLETED
                  || task.getState() == RequestState.RECEIVED)
                  && furnace != null
                  && task.getDeliveries().stream().anyMatch(stack -> stack.is(Items.BREAD))
                  && countItem(worker, ModItems.breadDough) == doughBefore - 1
                  && countItem(worker, Items.DRIED_KELP_BLOCK) < fuelBefore
                  && furnace.getItem(0).isEmpty()
                  && furnace.getItem(2).isEmpty()
                  && job.getTaskQueue().isEmpty()
                  && job.getAssignedTasks().isEmpty())
            {
                helper.succeed();
            }
            else if (ticks[0] >= 1300)
            {
                helper.assertTrue(false,
                  "Baker did not complete its bread furnace request: state=" + task.getState()
                    + "; ai=" + bakerAI.getState()
                    + "; progress=" + job.getProgress()
                    + "; craftCounter=" + job.getCraftCounter()
                    + "; dough=" + countItem(worker, ModItems.breadDough)
                    + "; fuel=" + countItem(worker, Items.DRIED_KELP_BLOCK)
                    + "; bread=" + countItem(worker, Items.BREAD)
                    + "; deliveries=" + task.getDeliveries()
                    + "; taskQueue=" + job.getTaskQueue()
                    + "; assignedTasks=" + job.getAssignedTasks()
                    + "; furnace=" + (furnace == null ? "null" : furnace.getItem(0) + "/" + furnace.getItem(1) + "/" + furnace.getItem(2)));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = COOK_ASSISTANT_TEST_BATCH, timeoutTicks = 1400)
    public void cookAssistantUsesRegisteredFurnaceAndCooksFood(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeCook = new BlockPos(10, 1, 2);
        final BlockPos relativeFurnace = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos cookPos = helper.absolutePos(relativeCook);
        final BlockPos furnacePos = helper.absolutePos(relativeFurnace);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeCook, ModBlocks.blockHutCook);
        helper.setBlock(relativeFurnace, Blocks.FURNACE);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Cook Assistant GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Cook Assistant fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Cook Assistant fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Cook Assistant fixture Town Hall was not registered");

        final BlockEntity cookEntity = level.getBlockEntity(cookPos);
        helper.assertTrue(cookEntity instanceof TileEntityColonyBuilding,
          "Cook Assistant fixture did not create a building block entity");
        final TileEntityColonyBuilding cookHut = (TileEntityColonyBuilding) cookEntity;
        cookHut.setStructurePack(StructurePacks.getStructurePack(Constants.STORAGE_STYLE));
        cookHut.setBlueprintPath("fundamentals/cook1.blueprint");
        cookHut.setSchematicName("cook1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(cookHut, level);
        helper.assertTrue(registered instanceof BuildingCook,
          "Cook Assistant fixture registered the wrong building implementation: " + registered);
        final BuildingCook cook = (BuildingCook) registered;
        cook.setBuildingLevel(3);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FurnaceUserModule furnaceModule = cook.getFirstModuleOccurance(FurnaceUserModule.class);
        helper.assertTrue(furnaceModule != null, "Cook Assistant fixture did not register its furnace module");
        cook.registerBlockPosition(Blocks.FURNACE.defaultBlockState(), furnacePos, level);
        helper.assertTrue(furnaceModule.getFurnaces().contains(furnacePos),
          "Cook Assistant fixture did not register the placed furnace");
        helper.assertTrue(level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity,
          "Cook Assistant fixture did not create a furnace block entity");

        final ItemListModule fuelModule = cook.getModuleMatching(
          ItemListModule.class, module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        helper.assertTrue(fuelModule != null, "Cook Assistant fixture did not register its fuel list");
        fuelModule.addItem(new ItemStorage(new ItemStack(Items.DRIED_KELP_BLOCK)));

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, cookPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Cook Assistant fixture could not create a live worker citizen");
        final WorkerBuildingModule workerModule = cook.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.cookassistant.get());
        helper.assertTrue(workerModule != null, "Cook Assistant worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Cook Assistant worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobCookAssistant,
          "Cook Assistant assignment did not create the assistant job");

        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        worker.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.BEEF));
        worker.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.DRIED_KELP_BLOCK));
        worker.setPos(furnacePos.getX() + 1.5D, furnacePos.getY() + 1.0D, furnacePos.getZ() + 0.5D);

        final BuildingCook.SmeltingModule smeltingModule =
          cook.getFirstModuleOccurance(BuildingCook.SmeltingModule.class);
        helper.assertTrue(smeltingModule != null, "Cook Assistant fixture did not register its smelting module");
        final IRecipeStorage storedRecipe = smeltingModule.getFirstRecipe(stack -> stack.is(Items.COOKED_BEEF));
        helper.assertTrue(storedRecipe != null && storedRecipe.getIntermediate() == Blocks.FURNACE,
          "Cook Assistant fixture did not resolve the beef furnace recipe: " + storedRecipe);

        final JobCookAssistant job = citizen.getJob(JobCookAssistant.class);
        final EntityAIWorkCookAssistant assistantAI = job.getWorkerAI();
        helper.assertTrue(assistantAI != null, "Cook Assistant assignment did not create the worker AI");
        final IToken<?> parentToken = colony.getRequestManager().createRequest(
          cook.getRequester(), new Stack(storedRecipe.getPrimaryOutput().copy()));
        final IRequest<?> parentTask = colony.getRequestManager().getRequestForToken(parentToken);
        helper.assertTrue(parentTask != null && parentTask.getState() == RequestState.CREATED,
          "Cook Assistant parent request was not registered before assignment: "
            + (parentTask == null ? "null" : parentTask.getState()));
        colony.getRequestManager().assignRequest(parentToken);
        helper.assertTrue(parentTask.getState() == RequestState.IN_PROGRESS && parentTask.getChildren().size() == 1,
          "Cook Assistant public resolver did not create one child crafting task: state=" + parentTask.getState()
            + "; children=" + parentTask.getChildren());
        final IToken<?> taskToken = parentTask.getChildren().iterator().next();
        final IRequest<?> task = colony.getRequestManager().getRequestForToken(taskToken);
        helper.assertTrue(task != null && task.getRequest() instanceof PublicCrafting
              && task.getState() == RequestState.IN_PROGRESS,
          "Cook Assistant child task was not assigned as PublicCrafting: "
            + (task == null ? "null" : task.getRequest() + "/" + task.getState()));
        final IRequestResolver<?> taskResolver = colony.getRequestManager().getResolverForRequest(taskToken);
        helper.assertTrue(taskResolver instanceof PublicWorkerCraftingProductionResolver,
          "Cook Assistant worker task was not handled by the public worker resolver: " + taskResolver);
        helper.assertTrue(job.getTaskQueue().contains(taskToken) && job.getAssignedTasks().isEmpty(),
          "Cook Assistant resolver did not move the task into the worker queue: queue=" + job.getTaskQueue()
            + "; assigned=" + job.getAssignedTasks());
        assistantAI.resetAI();

        final int rawFoodBefore = countItem(worker, Items.BEEF);
        final int fuelBefore = countItem(worker, Items.DRIED_KELP_BLOCK);
        final boolean[] sawCooking = {false};
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            ticks[0]++;
            assistantAI.tick();
            sawCooking[0] |= cook.getIsCooking();
            final BlockEntity entity = level.getBlockEntity(furnacePos);
            final FurnaceBlockEntity furnace = entity instanceof FurnaceBlockEntity ? (FurnaceBlockEntity) entity : null;
            if ((task.getState() == RequestState.RESOLVED
                   || task.getState() == RequestState.COMPLETED
                   || task.getState() == RequestState.RECEIVED)
                  && furnace != null
                  && task.getDeliveries().stream().anyMatch(stack -> stack.is(Items.COOKED_BEEF))
                  && countItem(worker, Items.BEEF) == rawFoodBefore - 1
                  && countItem(worker, Items.DRIED_KELP_BLOCK) < fuelBefore
                  && furnace.getItem(0).isEmpty()
                  && furnace.getItem(2).isEmpty()
                  && job.getTaskQueue().isEmpty()
                  && job.getAssignedTasks().isEmpty())
            {
                helper.assertTrue(sawCooking[0], "Cook Assistant never entered the isCooking guard");
                helper.succeed();
            }
            else if (ticks[0] >= 1300)
            {
                helper.assertTrue(false,
                  "Cook Assistant did not complete its food furnace request: state=" + task.getState()
                    + "; ai=" + assistantAI.getState()
                    + "; progress=" + job.getProgress()
                    + "; craftCounter=" + job.getCraftCounter()
                    + "; isCooking=" + cook.getIsCooking()
                    + "; sawCooking=" + sawCooking[0]
                    + "; rawFood=" + countItem(worker, Items.BEEF)
                    + "; fuel=" + countItem(worker, Items.DRIED_KELP_BLOCK)
                    + "; cookedFood=" + countItem(worker, Items.COOKED_BEEF)
                    + "; deliveries=" + task.getDeliveries()
                    + "; furnace=" + (furnace == null ? "null" : furnace.getItem(0) + "/" + furnace.getItem(1) + "/" + furnace.getItem(2)));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = COOK_TEST_BATCH, timeoutTicks = 1200)
    public void cookWorkerUsesRegisteredFurnaceAndCooksFood(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeCook = new BlockPos(10, 1, 2);
        final BlockPos relativeFurnace = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos cookPos = helper.absolutePos(relativeCook);
        final BlockPos furnacePos = helper.absolutePos(relativeFurnace);
        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeCook, ModBlocks.blockHutCook);
        helper.setBlock(relativeFurnace, Blocks.FURNACE);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Cook GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Cook fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Cook fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "Cook fixture Town Hall was not registered");

        final BlockEntity cookEntity = level.getBlockEntity(cookPos);
        helper.assertTrue(cookEntity instanceof TileEntityColonyBuilding,
          "Cook fixture did not create a building block entity");
        final TileEntityColonyBuilding cookHut = (TileEntityColonyBuilding) cookEntity;
        cookHut.setStructurePack(StructurePacks.getStructurePack(Constants.STORAGE_STYLE));
        cookHut.setBlueprintPath("fundamentals/cook1.blueprint");
        cookHut.setSchematicName("cook1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(cookHut, level);
        helper.assertTrue(registered instanceof BuildingCook,
          "Cook fixture registered the wrong building implementation: " + registered);
        final BuildingCook cook = (BuildingCook) registered;
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FurnaceUserModule furnaceModule = cook.getFirstModuleOccurance(FurnaceUserModule.class);
        helper.assertTrue(furnaceModule != null, "Cook fixture did not register its furnace module");
        cook.registerBlockPosition(Blocks.FURNACE.defaultBlockState(), furnacePos, level);
        helper.assertTrue(furnaceModule.getFurnaces().contains(furnacePos),
          "Cook fixture did not register the placed furnace");
        helper.assertTrue(level.getBlockEntity(furnacePos) instanceof FurnaceBlockEntity,
          "Cook fixture did not create a furnace block entity");

        final ItemListModule fuelModule = cook.getModuleMatching(
          ItemListModule.class, module -> module.getId().equals(com.minecolonies.api.util.constant.BuildingConstants.FUEL_LIST));
        helper.assertTrue(fuelModule != null, "Cook fixture did not register its fuel list");
        fuelModule.addItem(new ItemStorage(new ItemStack(Items.DRIED_KELP_BLOCK)));

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, cookPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Cook fixture could not create a live worker citizen");
        final WorkerBuildingModule workerModule = cook.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.cook.get());
        helper.assertTrue(workerModule != null, "Cook worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Cook worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobCook,
          "Cook assignment did not create the cook job");

        final AbstractEntityCitizen worker = (AbstractEntityCitizen) citizen.getEntity().get();
        for (int slot = 0; slot < worker.getInventoryCitizen().getSlots(); slot++)
        {
            worker.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        worker.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.BEEF));
        worker.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.DRIED_KELP_BLOCK));
        worker.setPos(furnacePos.getX() + 1.5D, furnacePos.getY() + 1.0D, furnacePos.getZ() + 0.5D);

        final JobCook job = citizen.getJob(JobCook.class);
        final EntityAIWorkCook cookAI = job.getWorkerAI();
        helper.assertTrue(cookAI != null, "Cook assignment did not create the worker AI");
        cookAI.resetAI();

        final int rawFoodBefore = countItem(worker, Items.BEEF);
        final int fuelBefore = countItem(worker, Items.DRIED_KELP_BLOCK);
        final int cookedFoodBefore = countItem(worker, Items.COOKED_BEEF);
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            ticks[0]++;
            cookAI.tick();
            final BlockEntity entity = level.getBlockEntity(furnacePos);
            final FurnaceBlockEntity furnace = entity instanceof FurnaceBlockEntity ? (FurnaceBlockEntity) entity : null;
            if (furnace != null
                  && countItem(worker, Items.COOKED_BEEF) >= cookedFoodBefore + 1
                  && countItem(worker, Items.BEEF) == rawFoodBefore - 1
                  && countItem(worker, Items.DRIED_KELP_BLOCK) < fuelBefore
                  && furnace.getItem(0).isEmpty()
                  && furnace.getItem(2).isEmpty())
            {
                helper.succeed();
            }
            else if (ticks[0] >= 1100)
            {
                helper.assertTrue(false,
                  "Cook did not complete its food furnace cycle: ai=" + cookAI.getState()
                    + "; rawFood=" + countItem(worker, Items.BEEF)
                    + "; fuel=" + countItem(worker, Items.DRIED_KELP_BLOCK)
                    + "; cookedFood=" + countItem(worker, Items.COOKED_BEEF)
                    + "; furnace=" + (furnace == null ? "null" : furnace.getItem(0) + "/" + furnace.getItem(1) + "/" + furnace.getItem(2)));
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = LUMBERJACK_TEST_BATCH, timeoutTicks = 1000)
    public void lumberjackRegistersAndChopsAssignedTree(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeLumberjack = new BlockPos(10, 1, 2);
        final BlockPos relativeTree = new BlockPos(28, 1, 2);
        final BlockPos relativeSecondTreeStump = relativeTree.west();
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos lumberjackPos = helper.absolutePos(relativeLumberjack);
        final BlockPos treePos = helper.absolutePos(relativeTree);
        final BlockPos secondTreeStump = helper.absolutePos(relativeSecondTreeStump);
        for (int x = 0; x <= 36; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(new BlockPos(relativeTree.getX(), 0, relativeTree.getZ()), Blocks.DIRT);
        helper.setBlock(new BlockPos(relativeSecondTreeStump.getX(), 0, relativeSecondTreeStump.getZ()), Blocks.DIRT);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeLumberjack, ModBlocks.blockHutLumberjack);
        for (int x = relativeTree.getX() - 2; x <= relativeTree.getX() + 2; x++)
        {
            for (int y = 1; y <= 4; y++)
            {
                for (int z = relativeTree.getZ() - 1; z <= relativeTree.getZ() + 1; z++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int y = 1; y <= 3; y++)
        {
            helper.setBlock(new BlockPos(relativeTree.getX(), y, relativeTree.getZ()), Blocks.OAK_LOG);
        }
        helper.setBlock(relativeSecondTreeStump, Blocks.OAK_LOG);
        for (int x = relativeTree.getX() - 1; x <= relativeTree.getX() + 1; x++)
        {
            for (int z = relativeTree.getZ() - 1; z <= relativeTree.getZ() + 1; z++)
            {
                helper.setBlock(new BlockPos(x, 4, z), Blocks.OAK_LEAVES.defaultBlockState());
            }
        }

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Lumberjack GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Lumberjack fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Lumberjack fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity lumberjackEntity = level.getBlockEntity(lumberjackPos);
        helper.assertTrue(lumberjackEntity instanceof TileEntityColonyBuilding,
          "Lumberjack fixture did not create a lumberjack block entity");
        final TileEntityColonyBuilding lumberjackHut = (TileEntityColonyBuilding) lumberjackEntity;
        helper.assertTrue(StructurePacks.getStructurePack(Constants.STORAGE_STYLE) != null,
          "Lumberjack fixture storage structure pack was not discovered");
        lumberjackHut.setStructurePack(StructurePacks.getStructurePack(Constants.STORAGE_STYLE));
        lumberjackHut.setBlueprintPath("fundamentals/lumberjack1.blueprint");
        lumberjackHut.setSchematicName("lumberjack1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(lumberjackHut, level);
        helper.assertTrue(registered instanceof BuildingLumberjack,
          "Lumberjack fixture registered the wrong building implementation: " + registered);
        final BuildingLumberjack lumberjack = (BuildingLumberjack) registered;
        helper.assertTrue(lumberjack.getBuildingLevel() >= 1,
          "Lumberjack fixture did not resolve its level-one blueprint");
        helper.assertTrue(WorkerUtil.getBestToolForBlock(level.getBlockState(treePos.above(3)), 0.2F, lumberjack) == ToolType.SHEARS,
          "Lumberjack fixture did not classify vanilla leaves as shearable");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, lumberjackPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Lumberjack fixture could not create a live lumberjack citizen");
        final WorkerBuildingModule workerModule = lumberjack.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.lumberjack.get());
        helper.assertTrue(workerModule != null, "Lumberjack worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "Lumberjack worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobLumberjack,
          "Lumberjack assignment did not create the lumberjack job");

        final AbstractEntityCitizen lumberjackCitizen = (AbstractEntityCitizen) citizen.getEntity().get();
        final JobLumberjack job = citizen.getJob(JobLumberjack.class);
        final EntityAIWorkLumberjack lumberjackAI = job.getWorkerAI();
        helper.assertTrue(lumberjackAI != null, "Lumberjack assignment did not create the worker AI");
        lumberjackCitizen.getInventoryCitizen().setStackInSlot(0, new ItemStack(Items.STONE_AXE));
        lumberjackCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.SHEARS));
        lumberjackCitizen.getInventoryCitizen().setStackInSlot(2, new ItemStack(Items.OAK_SAPLING));
        lumberjackCitizen.getCitizenItemHandler().setMainHeldItem(0);

        // A short branch on the negative X side used to terminate the recursive
        // probe before it had seen the much taller main trunk.
        final BlockPos outer = treePos.west(2);
        level.setBlock(outer, Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(outer.below(), Blocks.DIRT.defaultBlockState(), 2);
        for (int i = 3; i <= 6; ++i) level.setBlock(treePos.above(i), Blocks.OAK_LOG.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; ++dx) level.setBlock(treePos.above(7).offset(dx, 0, 0), Blocks.OAK_LEAVES.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; ++dx)
        {
            for (int dz = -1; dz <= 1; ++dz)
            {
                if (dx != 0 || dz != 0) level.setBlock(treePos.above(3).offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        helper.assertTrue(Tree.checkTree(level, treePos, List.of(), 0), "Tree search abandoned the trunk at its first short branch");
        for (int i = 4; i <= 6; ++i) level.setBlock(treePos.above(i), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(outer, Blocks.AIR.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; ++dx)
        {
            level.setBlock(treePos.above(7).offset(dx, 0, 0), Blocks.AIR.defaultBlockState(), 2);
            for (int dz = -1; dz <= 1; ++dz)
            {
                level.setBlock(treePos.above(3).offset(dx, 0, dz), Blocks.OAK_LEAVES.defaultBlockState(), 2);
            }
        }
        final BlockPos unrelated = treePos.above(20);
        level.setBlock(unrelated, Blocks.OAK_LEAVES.defaultBlockState(), 2);
        final Tree canopy = new Tree(level, treePos, colony);
        int leaves = 0;
        while (canopy.hasLeaves())
        {
            helper.assertTrue(!unrelated.equals(canopy.pollNextLeaf()), "Lumberjack targeted a separate canopy high above the tree");
            leaves++;
        }
        level.setBlock(unrelated, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(leaves == 9, "The local canopy must retain all nine leaves");

        final Tree tree = new Tree(level, treePos, colony);
        helper.assertTrue(tree.isTree(), "Lumberjack fixture tree was not recognized as a valid tree");
        tree.findLogs(level, colony);
        helper.assertTrue(tree.hasLogs(), "Lumberjack fixture tree did not retain its log list");
        helper.assertTrue(tree.getStumpLocations().size() == 2,
          "Lumberjack fixture did not retain both base stumps: " + tree.getStumpLocations());
        helper.assertTrue(tree.getSapling().is(Items.OAK_SAPLING),
          "Lumberjack fixture did not resolve the tree's oak sapling: " + tree.getSapling());
        for (int x = relativeTree.getX() - 1; x <= relativeTree.getX() + 1; x++)
        {
            for (int z = relativeTree.getZ() - 1; z <= relativeTree.getZ() + 1; z++)
            {
                helper.setBlock(new BlockPos(x, 4, z), Blocks.AIR);
            }
        }
        // The focused three-log fixture covers the full chop/replant cycle; drain this
        // validated tree's logs here so this companion isolates multi-stump planting.
        while (tree.hasLogs())
        {
            level.setBlockAndUpdate(tree.pollNextLog(), Blocks.AIR.defaultBlockState());
        }
        job.setTree(tree);
        lumberjackCitizen.setPos(treePos.getX() + 0.5D, treePos.getY(), treePos.getZ() - 0.5D);
        lumberjackAI.resetAI();
        lumberjackAI.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.LUMBERJACK_CHOP_TREE));

        final int saplingsBefore = countItem(lumberjackCitizen, Items.OAK_SAPLING);
        helper.assertTrue(saplingsBefore == 1,
          "Lumberjack multi-stump fixture expected one oak sapling before planting: " + saplingsBefore);
        final int[] lumberjackTicks = {0};
        helper.onEachTick(() ->
        {
            lumberjackTicks[0]++;

            final boolean firstStumpReplanted = level.getBlockState(treePos).is(Blocks.OAK_SAPLING);
            final boolean secondStumpReplanted = level.getBlockState(secondTreeStump).is(Blocks.OAK_SAPLING);
            if (firstStumpReplanted || secondStumpReplanted)
            {
                helper.assertTrue(firstStumpReplanted ^ secondStumpReplanted,
                  "Lumberjack replant route planted more than one sapling with one available: "
                    + level.getBlockState(treePos) + "," + level.getBlockState(secondTreeStump));
                helper.assertTrue(countItem(lumberjackCitizen, Items.OAK_SAPLING) == saplingsBefore - 1,
                  "Lumberjack replant route did not consume exactly one oak sapling: remaining="
                    + countItem(lumberjackCitizen, Items.OAK_SAPLING)
                    + "; before=" + saplingsBefore + "; stumps=" + tree.getStumpLocations());
                helper.succeed();
            }

            if (lumberjackTicks[0] >= 950)
            {
                helper.assertTrue(false,
                  "Lumberjack worker AI did not replant the multi-stump tree: state=" + lumberjackAI.getState()
                    + "; treeHasLogs=" + tree.hasLogs()
                    + "; oakSaplings=" + countItem(lumberjackCitizen, Items.OAK_SAPLING)
                    + "; blocks=" + level.getBlockState(treePos)
                    + "," + level.getBlockState(treePos.above())
                    + "," + level.getBlockState(treePos.above(2))
                    + "," + level.getBlockState(secondTreeStump)
                    + "; stumps=" + tree.getStumpLocations());
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = GUARD_TEST_BATCH, timeoutTicks = 900)
    public void guardTowerAssignsKnightGuardToCitizen(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeGuardTower = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos guardTowerPos = helper.absolutePos(relativeGuardTower);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeGuardTower, ModBlocks.blockHutGuardTower);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Guard GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Guard fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Guard fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity guardTowerEntity = level.getBlockEntity(guardTowerPos);
        helper.assertTrue(guardTowerEntity instanceof TileEntityColonyBuilding,
          "Guard fixture did not create a guard-tower block entity");
        final TileEntityColonyBuilding guardTowerHut = (TileEntityColonyBuilding) guardTowerEntity;
        guardTowerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        guardTowerHut.setBlueprintPath("military/guardtower1.blueprint");
        guardTowerHut.setSchematicName("guardtower1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(guardTowerHut, level);
        helper.assertTrue(registered instanceof BuildingGuardTower,
          "Guard fixture registered the wrong building implementation: " + registered);
        final BuildingGuardTower guardTower = (BuildingGuardTower) registered;
        helper.assertTrue(guardTower.getBuildingLevel() >= 1,
          "Guard fixture did not resolve its level-one guard-tower blueprint");
        helper.assertTrue(guardTower.getGuardPos().equals(guardTower.getID()),
          "Guard tower did not initialize its default defense position");
        helper.assertTrue(guardTower.getTask().equals(GuardTaskSetting.PATROL),
          "Guard tower did not initialize its patrol task");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, guardTowerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "Guard fixture could not create a live guard citizen");
        final GuardBuildingModule guardModule = guardTower.getModuleMatching(
          GuardBuildingModule.class, module -> module.getJobEntry() == ModJobs.knight.get());
        helper.assertTrue(guardModule != null, "Guard tower knight module was not registered");
        helper.assertTrue(guardModule.assignCitizen(citizen),
          "Guard tower knight module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobKnight,
          "Guard tower assignment did not create the knight job");
        helper.assertTrue(guardModule.getAssignedCitizen().contains(citizen),
          "Guard tower knight module did not retain the assigned citizen");
        helper.assertTrue(guardTower.getAllAssignedCitizen().contains(citizen),
          "Guard tower did not expose the assigned citizen through its guard roster");

        final EntityListModule hostileList = guardTower.getModuleMatching(
          EntityListModule.class, module -> module.getId().equals("hostiles"));
        helper.assertTrue(hostileList != null, "Guard tower hostile-entity list module was not registered");

        final EntityCitizen guardCitizen = (EntityCitizen) citizen.getEntity().get();
        guardCitizen.getThreatTable().resetTable();
        final AbstractEntityRaiderMob expiredThreat = ModEntities.BARBARIAN.create(level);
        final AbstractEntityRaiderMob activeThreat = ModEntities.BARBARIAN.create(level);
        helper.assertTrue(expiredThreat != null, "Threat-table cleanup fixture could not create a stale target");
        helper.assertTrue(activeThreat != null, "Threat-table cleanup fixture could not create an active target");
        final var threats = guardCitizen.getThreatTable();
        threats.resetCurrentTargetThreat();
        activeThreat.setPos(guardCitizen.position());
        expiredThreat.setPos(guardCitizen.position());
        threats.addThreat(activeThreat, 100);
        threats.addThreat(expiredThreat, 101);
        helper.assertTrue(threats.getTargetMob() == activeThreat, "A small lead defeated the switching threshold");
        threats.addThreat(activeThreat, 2);
        helper.assertTrue(threats.getTargetMob() == activeThreat, "Promotion changed the selected entity instead of its index");
        final long lastSeen = level.getGameTime() - 40;
        threats.getTarget().setLastSeen(lastSeen);
        threats.addThreat(activeThreat, -1);
        helper.assertTrue(threats.getTarget().getLastSeen() == lastSeen, "A path penalty counted as sighting the target");
        threats.addThreat(activeThreat, -100);
        helper.assertTrue(threats.getTargetMob() == expiredThreat, "A penalized target blocked a higher priority threat");
        threats.markInvalidTarget();
        threats.addThreat(expiredThreat, -1);
        threats.resetCurrentTargetThreat();
        helper.assertTrue(threats.getTargetMob() == activeThreat && threats.getThreatFor(expiredThreat) == -1,
          "Resetting or penalizing a target reactivated an invalid enemy");
        threats.resetTable();
        guardCitizen.getThreatTable().addThreat(expiredThreat, 0);
        guardCitizen.getThreatTable().addThreat(activeThreat, 100);
        final ThreatTableEntry activeEntry = guardCitizen.getThreatTable().getTarget();
        helper.assertTrue(activeEntry != null && activeEntry.getEntity() == activeThreat,
          "Threat-table cleanup fixture did not select its active target");
        final java.lang.reflect.Field threatListField;
        try
        {
            threatListField = guardCitizen.getThreatTable().getClass().getDeclaredField("threatList");
            threatListField.setAccessible(true);
        }
        catch (final ReflectiveOperationException exception)
        {
            helper.assertTrue(false, "Threat-table cleanup fixture could not inspect its stale entry: " + exception);
            return;
        }
        ThreatTableEntry expiredEntry = null;
        try
        {
            for (final Object entry : (java.util.List<?>) threatListField.get(guardCitizen.getThreatTable()))
            {
                if (entry instanceof ThreatTableEntry threatEntry && threatEntry.getEntity() == expiredThreat)
                {
                    expiredEntry = threatEntry;
                    break;
                }
            }
        }
        catch (final IllegalAccessException exception)
        {
            helper.assertTrue(false, "Threat-table cleanup fixture could not read its stale entry: " + exception);
            return;
        }
        helper.assertTrue(expiredEntry != null, "Threat-table cleanup fixture did not retain its non-current entry");
        expiredEntry.setLastSeen(level.getGameTime() - 20L * 121L);
        guardCitizen.getThreatTable().getTarget();
        helper.assertTrue(guardCitizen.getThreatTable().getThreatFor(expiredThreat) == 0,
          "Threat table retained an expired non-current entity reference");
        guardCitizen.getThreatTable().resetTable();

        for (int slot = 0; slot < guardCitizen.getInventoryCitizen().getSlots(); slot++)
        {
            guardCitizen.getInventoryCitizen().setStackInSlot(slot, ItemStack.EMPTY);
        }
        guardCitizen.getInventoryCitizen().setStackInSlot(1, new ItemStack(Items.LEATHER_BOOTS));
        guardCitizen.getInventoryCitizen().setStackInSlot(2, new ItemStack(Items.LEATHER_CHESTPLATE));
        guardCitizen.getInventoryCitizen().setStackInSlot(3, new ItemStack(Items.LEATHER_HELMET));
        guardCitizen.getInventoryCitizen().setStackInSlot(4, new ItemStack(Items.LEATHER_LEGGINGS));

        final ICitizenData citizenNeedingProtection = colony.getCitizenManager().spawnOrCreateCitizen(null, level, guardTowerPos.west().south());
        helper.assertTrue(citizenNeedingProtection != null && citizenNeedingProtection.getEntity().isPresent(),
          "Guard combat fixture could not create a colony citizen to protect");
        final EntityCitizen protectedCitizen = (EntityCitizen) citizenNeedingProtection.getEntity().get();
        protectedCitizen.setNoAi(true);
        protectedCitizen.setInvulnerable(true);

        final BlockPos equipmentChestPos = guardTowerPos.east();
        level.setBlock(equipmentChestPos, Blocks.CHEST.defaultBlockState(), 3);
        final BlockEntity equipmentEntity = level.getBlockEntity(equipmentChestPos);
        helper.assertTrue(equipmentEntity instanceof ChestBlockEntity,
          "Guard equipment fixture could not create its storage chest");
        guardTower.addContainerPosition(equipmentChestPos);
        final ChestBlockEntity equipmentChest = (ChestBlockEntity) equipmentEntity;
        equipmentChest.clearContent();

        guardTower.cancelAllRequestsOfCitizen(citizen);
        final JobKnight knightJob = citizen.getJob(JobKnight.class);
        helper.assertTrue(knightJob != null, "Guard assignment did not retain the knight job instance");
        final EntityAIKnight knightAI = (EntityAIKnight) knightJob.getWorkerAI();
        helper.assertTrue(knightAI != null, "Knight assignment did not create the guard worker AI");
        helper.assertTrue(knightAI.checkForToolOrWeapon(ToolType.SWORD),
          "Knight did not enter the missing-sword request path");
        final IRequest<?> swordRequest = guardTower.getOpenRequests(citizen.getId()).stream()
          .filter(request -> request.getRequest() instanceof Tool
                              && ((Tool) request.getRequest()).getToolClass().equals(ToolType.SWORD))
          .findFirst()
          .orElse(null);
        helper.assertTrue(swordRequest != null,
          "Knight did not create an open sword request while its registered storage was empty");
        equipmentChest.setItem(0, new ItemStack(Items.STONE_SWORD));
        helper.assertTrue(InventoryUtils.getCountFromBuilding(guardTower, itemStack -> itemStack.is(Items.STONE_SWORD)) == 1,
          "Building request inventory scan did not count the sword in the registered vanilla chest");

        final BarbarianRaidEvent guardRaidEvent = new BarbarianRaidEvent(colony);
        final Horde guardHorde = new Horde(3);
        guardHorde.numberOfBosses = 0;
        guardHorde.numberOfArchers = 0;
        guardHorde.numberOfRaiders = 1;
        guardHorde.hordeSize = 1;
        guardRaidEvent.setHorde(guardHorde);
        guardRaidEvent.setSpawnPoint(guardTowerPos);
        guardRaidEvent.setStatus(EventStatus.PROGRESSING);
        colony.getEventManager().addEvent(guardRaidEvent);

        final AbstractEntityRaiderMob hostile = ModEntities.BARBARIAN.create(level);
        helper.assertTrue(hostile != null, "Guard combat fixture could not create a barbarian raider target");
        hostile.setNoAi(true);
        hostile.setPos(guardCitizen.getX() + 1.0D, guardCitizen.getY(), guardCitizen.getZ());
        hostile.setColony(colony);
        hostile.setEventID(guardRaidEvent.getID());
        hostile.setHealth(40.0F);
        final AbstractEntityRaiderMob decoy = ModEntities.BARBARIAN.create(level);
        helper.assertTrue(decoy != null, "Guard combat fixture could not create a nearby decoy raider");
        decoy.setNoAi(true);
        decoy.setColony(colony);
        decoy.setEventID(guardRaidEvent.getID());
        decoy.setHealth(40.0F);
        guardCitizen.setInvulnerable(true);
        final float initialHostileHealth = hostile.getHealth();
        final java.lang.reflect.Method lookForRequests;
        try
        {
            lookForRequests = com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIBasic.class.getDeclaredMethod("lookForRequests");
            lookForRequests.setAccessible(true);
        }
        catch (final ReflectiveOperationException exception)
        {
            helper.assertTrue(false, "Guard equipment request fixture could not access the request pickup state: " + exception);
            return;
        }

        final boolean[] equipmentReady = {false};
        final boolean[] hostileAdded = {false};
        final int[] equipmentTicks = {0};
        final int[] resolverTicks = {0};
        final boolean[] resolverReady = {false};
        final boolean[] searchFound = {false};
        final int[] damageEvents = {0};
        final float[] lastHostileHealth = {initialHostileHealth};
        final int[] combatTicks = {0};
        helper.onEachTick(() ->
        {
            if (!resolverReady[0])
            {
                resolverTicks[0]++;
                try
                {
                    resolverReady[0] = colony.getRequestManager().getResolverForRequest(swordRequest.getId())
                      instanceof com.minecolonies.coremod.colony.requestsystem.resolvers.BuildingRequestResolver;
                }
                catch (final IllegalArgumentException ignored)
                {
                    // The request can be between resolver assignments during
                    // the deferred container-update bridge.
                }

                if (!resolverReady[0])
                {
                    String resolverName = "unassigned";
                    try
                    {
                        resolverName = colony.getRequestManager().getResolverForRequest(swordRequest.getId()).getClass().getSimpleName();
                    }
                    catch (final IllegalArgumentException ignored)
                    {
                        // Keep the timeout assertion useful while assignment settles.
                    }
                    helper.assertTrue(resolverTicks[0] < 500,
                      "Registered container update did not reassign the sword request to the guard-tower resolver: "
                        + resolverName);
                    return;
                }
            }

            if (!equipmentReady[0])
            {
                try
                {
                    lookForRequests.invoke(knightAI);
                }
                catch (final ReflectiveOperationException exception)
                {
                    helper.assertTrue(false, "Guard equipment request pickup failed: " + exception);
                    return;
                }

                equipmentTicks[0]++;
                if (countItem(guardCitizen, Items.STONE_SWORD) == 1 && equipmentChest.getItem(0).isEmpty())
                {
                    equipmentReady[0] = true;
                    guardCitizen.getCitizenItemHandler().setMainHeldItem(0);
                    helper.assertTrue(swordRequest.getState() == RequestState.COMPLETED || swordRequest.getState() == RequestState.RECEIVED,
                      "Knight sword request did not complete after pickup: " + swordRequest.getState());
                    helper.assertTrue(knightAI.hasTool(), "Knight request pickup did not provide a usable sword");
                    final var gear = citizen.getInventory();
                    gear.setStackInSlot(5, new ItemStack(Items.LEATHER_HELMET));
                    gear.setStackInSlot(6, new ItemStack(Items.GOLDEN_HELMET));
                    gear.setStackInSlot(7, new ItemStack(Items.DIAMOND_HELMET));
                    gear.setStackInSlot(8, new ItemStack(Items.SHIELD));
                    knightAI.equipInventoryArmor();
                    final var helmet = gear.getArmorInSlot(EquipmentSlot.HEAD);
                    helper.assertTrue(helmet.is(Items.GOLDEN_HELMET) && gear.getStackInSlot(7).is(Items.DIAMOND_HELMET)
                      && !guardCitizen.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD), "Knight ignored tower or shield research limits");
                    gear.setStackInSlot(9, new ItemStack(Items.GOLDEN_HELMET));
                    knightAI.equipInventoryArmor();
                    helper.assertTrue(gear.getArmorInSlot(EquipmentSlot.HEAD) == helmet, "Equal-level gear kept swapping");
                    // The starter boots have already been equipped from inventory. Test a missing slot and an upgrade together.
                    helper.assertTrue(gear.getArmorInSlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS), "Knight did not put on starter boots");
                    gear.forceArmorStackToSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    gear.forceArmorStackToSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
                    equipmentChest.setItem(3, new ItemStack(Items.GOLDEN_CHESTPLATE));
                    equipmentChest.setItem(4, new ItemStack(Items.LEATHER_BOOTS));
                    try
                    {
                        final var prepareGuard = com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIFight.class
                          .getDeclaredMethod("atBuildingActions");
                        prepareGuard.setAccessible(true);
                        prepareGuard.invoke(knightAI);
                    }
                    catch (final ReflectiveOperationException exception)
                    {
                        throw new IllegalStateException("Guard did not inspect registered storage", exception);
                    }
                    helper.assertTrue(gear.getArmorInSlot(EquipmentSlot.CHEST).is(Items.GOLDEN_CHESTPLATE)
                      && gear.getArmorInSlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS)
                      && InventoryUtils.getCountFromBuilding(guardTower, s -> s.is(Items.LEATHER_CHESTPLATE)) == 1
                      && InventoryUtils.getCountFromBuilding(guardTower, s -> s.is(Items.GOLDEN_CHESTPLATE) || s.is(Items.LEATHER_BOOTS)) == 0,
                      "Knight gear exchange failed: worn=" + gear.getArmorInSlot(EquipmentSlot.CHEST)
                      + ", feet=" + gear.getArmorInSlot(EquipmentSlot.FEET)
                      + ", storedLeather=" + InventoryUtils.getCountFromBuilding(guardTower, s -> s.is(Items.LEATHER_CHESTPLATE))
                      + ", storedGold=" + InventoryUtils.getCountFromBuilding(guardTower, s -> s.is(Items.GOLDEN_CHESTPLATE))
                      + ", storedBoots=" + InventoryUtils.getCountFromBuilding(guardTower, s -> s.is(Items.LEATHER_BOOTS))
                      + ", carriedLeather=" + countItem(guardCitizen, Items.LEATHER_CHESTPLATE)
                      + ", chest=" + equipmentChest.getItem(3) + "/" + equipmentChest.getItem(4));
                    knightAI.resetAI();
                    // Enter the real target-selection state so searchNearbyTarget discovers
                    // the nearby hostile instead of consuming a pre-seeded threat entry.
                    knightAI.registerTarget(new AIOneTimeEventTarget(CombatAIStates.NO_TARGET));
                }
                else if (equipmentTicks[0] >= 500)
                {
                    helper.assertTrue(false,
                      "Knight sword request did not move the tool from the registered chest: requestState="
                        + swordRequest.getState() + "; chest=" + equipmentChest.getItem(0)
                        + "; citizenSwordCount=" + countItem(guardCitizen, Items.STONE_SWORD));
                }
                return;
            }

            if (!hostileAdded[0])
            {
                hostile.setPos(guardCitizen.getX() + 1.0D, guardCitizen.getY(), guardCitizen.getZ());
                hostile.tickCount = 1;
                hostile.setLastHurtMob(protectedCitizen);
                decoy.setPos(guardCitizen.getX() + 4.0D, guardCitizen.getY(), guardCitizen.getZ());
                guardCitizen.setLastHurtByMob(hostile);
                helper.assertTrue(level.addFreshEntity(decoy), "Guard combat fixture could not add its nearby decoy raider");
                helper.assertTrue(level.addFreshEntity(hostile), "Guard combat fixture could not add its barbarian target");
                hostile.registerWithColony();
                decoy.registerWithColony();
                hostileAdded[0] = true;
                return;
            }

            // Keep the live raider inside the guard's patrol range while its
            // target-selection state runs. This also prevents a no-AI fixture
            // from being displaced by collision before the guard can react.
            hostile.setPos(guardCitizen.getX() + 1.0D, guardCitizen.getY(), guardCitizen.getZ());
            guardCitizen.setLastHurtByMob(hostile);
            if (!searchFound[0] && guardCitizen.getThreatTable().getTargetMob() == hostile)
            {
                searchFound[0] = true;
            }
            if (searchFound[0])
            {
                helper.assertTrue(guardCitizen.getThreatTable().getThreatFor(hostile) > guardCitizen.getThreatTable().getThreatFor(decoy),
                  "Knight did not prioritize a raider attacking a colony citizen over a nearby raider");
            }

            if (searchFound[0] && hostile.getHealth() < lastHostileHealth[0] - 0.01F)
            {
                lastHostileHealth[0] = hostile.getHealth();
                damageEvents[0]++;
            }

            knightAI.tick();
            combatTicks[0]++;
            if (!searchFound[0] && guardCitizen.getThreatTable().getTargetMob() == hostile)
            {
                searchFound[0] = true;
            }
            if (searchFound[0] && hostile.getHealth() < lastHostileHealth[0] - 0.01F)
            {
                lastHostileHealth[0] = hostile.getHealth();
                damageEvents[0]++;
            }
            if (damageEvents[0] >= 2)
            {
                guardRaidEvent.onFinish();
                guardRaidEvent.setStatus(EventStatus.DONE);
                guardCitizen.setInvulnerable(false);
                helper.succeed();
                return;
            }
            if (combatTicks[0] >= 220)
            {
                guardRaidEvent.onFinish();
                guardRaidEvent.setStatus(EventStatus.DONE);
                guardCitizen.setInvulnerable(false);
                helper.assertTrue(false,
                  "Knight worker AI did not " + (searchFound[0] ? "damage the discovered raider" : "discover the nearby raider through searchNearbyTarget")
                    + ": state=" + knightAI.getState()
                    + "; guard=" + guardCitizen.blockPosition()
                    + "; threat=" + guardCitizen.getThreatTable().getTargetMob()
                    + "; raider=" + hostile.blockPosition()
                    + "; raiderHealth=" + hostile.getHealth()
                    + "; damageEvents=" + damageEvents[0]);
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_raid_combat", timeoutTicks = 440)
    public void raiderManagerStartsEligibleBarbarianEvent(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final boolean previousMobSpawning = level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true, level.getServer());
        // Keep the raid colony in an isolated region. The Fabric GameTest
        // runner places all empty templates in one shared server world, so
        // the small default fixture coordinates can otherwise make
        // RaidManager's legitimate other-colony guard reject outward spawn
        // candidates near another fixture.
        BlockPos relativeTownHall = null;
        for (int offset = 256; offset <= 8192 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "Raider fixture could not find an isolated Town Hall position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        final int forcedChunkRadius = 12;
        final int townHallChunkX = townHall.getX() >> 4;
        final int townHallChunkZ = townHall.getZ() >> 4;
        for (int chunkX = townHallChunkX - forcedChunkRadius; chunkX <= townHallChunkX + forcedChunkRadius; chunkX++)
        {
            for (int chunkZ = townHallChunkZ - forcedChunkRadius; chunkZ <= townHallChunkZ + forcedChunkRadius; chunkZ++)
            {
                if (level.setChunkForced(chunkX, chunkZ, true)) forced.add(new net.minecraft.world.level.ChunkPos(chunkX, chunkZ));
            }
        }
        final boolean[] combatCleanupDone = {false};
        final Runnable cleanupRaidFixture = () ->
        {
            if (combatCleanupDone[0])
            {
                return;
            }
            combatCleanupDone[0] = true;
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(previousMobSpawning, level.getServer());
            for (final var chunk : forced) level.setChunkForced(chunk.x, chunk.z, false);
        };
        final BlockPos relativeSite = relativeTownHall;
        // A forced ticket can be present before the chunk has been promoted to entity ticking.
        helper.startSequence().thenExecuteAfter(4, () -> startBarbarianRaid(helper, relativeSite, townHall, cleanupRaidFixture));
    }

    private static void startBarbarianRaid(final GameTestHelper helper, final BlockPos relativeTownHall, final BlockPos townHall, final Runnable cleanupRaidFixture)
    {
        final ServerLevel level = helper.getLevel();
        final boolean[] combatCleanupDeferred = {false};
        try
        {
        level.getChunkAt(townHall);
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 14; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 12; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        // RaidManager advances in three-chunk steps and then resolves the
        // nearest solid floor. Keep a continuous annulus under the complete
        // forced search corridor so the random direction cannot land between
        // sparse hand-placed lookup rings.
        for (int x = relativeTownHall.getX() - 180; x <= relativeTownHall.getX() + 180; x++)
        {
            for (int z = relativeTownHall.getZ() - 180; z <= relativeTownHall.getZ() + 180; z++)
            {
                final int dx = x - relativeTownHall.getX();
                final int dz = z - relativeTownHall.getZ();
                final int distanceSquared = dx * dx + dz * dz;
                if (distanceSquared >= 32 * 32 && distanceSquared <= 176 * 176)
                {
                    helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                }
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Raider GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Raider fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Raider fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final AbstractEntityCitizen[] raidTarget = {null};
        for (int i = 0; i < 8; i++)
        {
            final BlockPos citizenPos = townHall.offset(2 + (i % 4) * 2, 0, 4 + (i / 4) * 2);
            helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, citizenPos) && level.getBlockState(citizenPos.below()).is(Blocks.STONE),
              "Raid citizen site has no ticking chunk or floor at " + citizenPos);
            final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, citizenPos);
            helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
              "Raider fixture could not create citizen " + i);
            if (i == 0)
            {
                raidTarget[0] = citizen.getEntity().orElse(null);
            }
        }
        helper.assertTrue(raidTarget[0] != null, "Raider fixture did not retain a live citizen target");

        final IRaiderManager raiderManager = colony.getRaiderManager();
        helper.assertTrue(raiderManager.getColonyRaidLevel() >= RaidManager.MIN_REQUIRED_RAIDLEVEL,
          "Raider fixture did not reach the minimum colony raid level");
        helper.assertTrue(raiderManager.canRaid(true),
          "Raider fixture did not pass the forced raid eligibility gates: difficulty="
            + level.getDifficulty() + ", doMobSpawning=" + level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
            + ", importantPlayers=" + colony.getPackageManager().getImportantColonyPlayers().size());
        final IRaiderManager.RaidSpawnResult result = raiderManager.raiderEvent("barbarian", true, false);
        helper.assertTrue(result == IRaiderManager.RaidSpawnResult.SUCCESS,
          "Raider manager did not start the forced barbarian event: " + result);
        helper.assertTrue(!raiderManager.getLastSpawnPoints().isEmpty(),
          "Raider manager did not persist a spawn point for the forced event");

        final IColonyRaidEvent raidEvent = colony.getEventManager().getEvents().values().stream()
          .filter(IColonyRaidEvent.class::isInstance)
          .map(IColonyRaidEvent.class::cast)
          .findFirst()
          .orElse(null);
        helper.assertTrue(raidEvent != null, "Raider manager did not register the colony raid event");
        helper.assertTrue(raidEvent.getEventTypeID().equals(new ResourceLocation(Constants.MOD_ID, "barbarian_raid")),
          "Raider manager registered the wrong event type: " + raidEvent.getEventTypeID());
        helper.assertTrue(raidEvent.getSpawnPos() != null,
          "Raider event did not retain its calculated spawn position");
        helper.assertTrue(raidEvent.getStatus() == EventStatus.STARTING,
          "Raider event did not begin in the STARTING state");

        // Advance the real colony-event lifecycle instead of stopping at
        // registration. HordeRaidEvent.onStart() must spawn and register its
        // raiders through the Fabric entity bridge, then its normal updates
        // must release the horde from the preparation campfires.
        colony.getEventManager().onColonyTick(colony);
        helper.assertTrue(raidEvent.getStatus() == EventStatus.PREPARING,
          "Raider event did not enter PREPARING after its start tick: " + raidEvent.getStatus());
        final List<Entity> spawnedRaiders = raidEvent.getEntities();
        helper.assertTrue(!spawnedRaiders.isEmpty(),
          "Raider event did not spawn any entities during its start tick");
        for (final Entity entity : spawnedRaiders)
        {
            helper.assertTrue(entity instanceof AbstractEntityRaiderMob && entity.isAlive(),
              "Raider event registered an invalid or dead entity: " + entity);
            final AbstractEntityRaiderMob raider = (AbstractEntityRaiderMob) entity;
            helper.assertTrue(raider.getColony() == colony,
              "Spawned raider was not linked to the target colony");
            helper.assertTrue(raider.getEventID() == raidEvent.getID(),
              "Spawned raider was not linked to the active raid event");
        }
        // A camp close to the colony prepares for six colony updates; a distant camp takes three.
        for (int tick = 0; tick < 6 && raidEvent.getStatus() == EventStatus.PREPARING; tick++)
        {
            colony.getEventManager().onColonyTick(colony);
        }
        helper.assertTrue(raidEvent.getStatus() == EventStatus.PROGRESSING,
          "Raider event did not enter PROGRESSING after preparation ticks: " + raidEvent.getStatus());

        // Put one registered raider within a short path of a real colony
        // citizen and seed only the normal threat table. The server entity
        // tick must then run the ported RaiderMeleeAI/AttackMoveAI path and
        // damage the citizen; a direct hurt() call would not cover that flow.
        final AbstractEntityRaiderMob combatRaider = spawnedRaiders.stream()
          .filter(AbstractEntityRaiderMob.class::isInstance)
          .map(AbstractEntityRaiderMob.class::cast)
          .findFirst()
          .orElse(null);
        helper.assertTrue(combatRaider != null, "Raider event did not retain a combat-capable raider");
        final BlockPos routeStart = combatRaider.blockPosition();
        final boolean[] longRoutePublished = {!raidEvent.getWayPoints().isEmpty()};
        final boolean[] longRouteMoved = {false};
        final boolean[] combatStarted = {false};
        final int[] routeTicks = {0};
        final AbstractEntityCitizen targetCitizen = raidTarget[0];
        targetCitizen.setNoAi(true);
        targetCitizen.setHealth(targetCitizen.getMaxHealth());
        final float initialTargetHealth = targetCitizen.getHealth();
        final boolean[] targetSelected = {false};
        final int[] damageEvents = {0};
        final float[] lastTargetHealth = {initialTargetHealth};
        final int[] combatTicks = {0};
        combatCleanupDeferred[0] = true;
        targetCitizen.setInvulnerable(false);
        helper.onEachTick(() ->
        {
            if (!combatStarted[0])
            {
                routeTicks[0]++;
                if (!raidEvent.getWayPoints().isEmpty())
                {
                    longRoutePublished[0] = true;
                }
                if (longRoutePublished[0] && combatRaider.blockPosition().distSqr(routeStart) > 16)
                {
                    longRouteMoved[0] = true;
                }
                if (longRouteMoved[0])
                {
                    combatRaider.setPos(targetCitizen.getX() + 1.0, targetCitizen.getY(), targetCitizen.getZ());
                    combatRaider.setInvulnerable(false);
                    combatRaider.getNavigation().stop();
                    for (final Entity entity : spawnedRaiders)
                    {
                        if (entity != combatRaider && entity instanceof AbstractEntityRaiderMob)
                        {
                            final AbstractEntityRaiderMob otherRaider = (AbstractEntityRaiderMob) entity;
                            otherRaider.setNoAi(true);
                            otherRaider.setInvulnerable(true);
                            otherRaider.getNavigation().stop();
                        }
                    }
                    // The route phase may have selected a citizen while the
                    // horde was travelling. Reset only this fixture's
                    // transient combat state so the assertion starts from a
                    // single, valid target while still exercising the real
                    // RaiderMeleeAI/AttackMoveAI state machine.
                    combatRaider.getThreatTable().resetTable();
                    combatRaider.getAI().reset();
                    combatRaider.getThreatTable().addThreat(targetCitizen, 100);
                    combatStarted[0] = true;
                    return;
                }
                if (routeTicks[0] >= 120)
                {
                    raidEvent.onFinish();
                    cleanupRaidFixture.run();
                    helper.assertTrue(false,
                      "Real raid path did not publish and move a raider: published=" + longRoutePublished[0]
                        + "; waypoints=" + raidEvent.getWayPoints()
                        + "; start=" + routeStart + "; current=" + combatRaider.blockPosition()
                        + "; desired=" + combatRaider.getNavigation().getDesiredPos());
                }
                return;
            }

            if (combatRaider.getThreatTable().getTargetMob() == targetCitizen)
            {
                targetSelected[0] = true;
            }
            // Keep the isolated combat fixture in melee distance. The health
            // transition below proves that RaiderMeleeAI reached its
            // autonomous attack path; route movement is asserted above.
            combatRaider.setPos(targetCitizen.getX() + 1.0, targetCitizen.getY(), targetCitizen.getZ());
            combatRaider.getNavigation().stop();
            if (targetSelected[0] && targetCitizen.getHealth() < lastTargetHealth[0] - 0.01F)
            {
                lastTargetHealth[0] = targetCitizen.getHealth();
                damageEvents[0]++;
            }
            // Check the health transition before isAlive(): a valid melee hit
            // can be lethal for a freshly spawned citizen and must still prove
            // that the autonomous attack path ran.
            if (damageEvents[0] >= 1)
            {
                raidEvent.onFinish();
                cleanupRaidFixture.run();
                helper.succeed();
                return;
            }
            if (!combatRaider.isAlive() || !targetCitizen.isAlive())
            {
                raidEvent.onFinish();
                cleanupRaidFixture.run();
                helper.assertTrue(false,
                  "Raid combat fixture lost an entity before the attack path completed: raiderAlive="
                    + combatRaider.isAlive() + "; targetAlive=" + targetCitizen.isAlive()
                    + "; targetHealth=" + targetCitizen.getHealth());
                return;
            }

            combatTicks[0]++;
            if (targetSelected[0] && targetCitizen.getHealth() < lastTargetHealth[0] - 0.01F)
            {
                lastTargetHealth[0] = targetCitizen.getHealth();
                damageEvents[0]++;
            }
            if (damageEvents[0] >= 1)
            {
                raidEvent.onFinish();
                cleanupRaidFixture.run();
                helper.succeed();
                return;
            }
            if (combatTicks[0] >= 240)
            {
                raidEvent.onFinish();
                cleanupRaidFixture.run();
                helper.assertTrue(false,
                  "Raid combat AI did not damage the colony citizen: selected=" + targetSelected[0]
                    + "; raider=" + combatRaider.blockPosition()
                    + "; target=" + targetCitizen.blockPosition()
                    + "; health=" + targetCitizen.getHealth()
                    + "; damageEvents=" + damageEvents[0]
                    + "; ai=" + combatRaider.getAI().getState()
                    + "; lineOfSight=" + combatRaider.getSensing().hasLineOfSight(targetCitizen)
                    + "; distance=" + combatRaider.distanceTo(targetCitizen)
                    + "; targetInvulnerable=" + targetCitizen.isInvulnerable());
            }
        });

        raiderManager.setCanHaveRaiderEvents(false);
        helper.assertTrue(!raiderManager.canRaid(true),
          "Raider manager ignored the disabled colony raid-events flag");
        helper.assertTrue(raiderManager.raiderEvent("barbarian", true, false) == IRaiderManager.RaidSpawnResult.CANNOT_RAID,
          "Raider manager started an event after colony raid-events were disabled");
        }
        finally
        {
            if (!combatCleanupDeferred[0])
            {
                cleanupRaidFixture.run();
            }
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 220)
    public void raiderWalkFallsBackWithoutRaidWaypoints(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(5, 1, 5);
        final BlockPos relativeRaider = new BlockPos(18, 1, 5);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos raiderPosition = helper.absolutePos(relativeRaider);

        for (int x = 0; x <= 24; x++)
        {
            for (int z = 0; z <= 12; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Raider Navigation GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Raider navigation fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Raider navigation fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        // Keep the event in PROGRESSING without calling onStart(). Its waypoint
        // list therefore stays empty, matching a raid whose async path has not
        // completed when RaiderWalkAI gets its first navigation tick.
        final BarbarianRaidEvent raidEvent = new BarbarianRaidEvent(colony);
        final Horde horde = new Horde(3);
        horde.numberOfBosses = 0;
        horde.numberOfArchers = 0;
        horde.numberOfRaiders = 1;
        horde.hordeSize = 1;
        raidEvent.setHorde(horde);
        raidEvent.setSpawnPoint(raiderPosition);
        raidEvent.setStatus(EventStatus.PROGRESSING);
        colony.getEventManager().addEvent(raidEvent);
        helper.assertTrue(raidEvent.getWayPoints().isEmpty(),
          "Navigation fixture unexpectedly received waypoints before path completion");

        // Complete a synthetic path after the event has already entered its
        // active state. This mirrors the real async path worker finishing
        // after HordeRaidEvent.onStart() and proves the event publishes the
        // long route on a later colony tick.
        final AtomicBoolean latePathComplete = new AtomicBoolean(false);
        final Path latePath = new Path(List.of(
          new Node(raiderPosition.getX(), raiderPosition.getY() + 1, raiderPosition.getZ()),
          new Node(raiderPosition.getX() + 25, raiderPosition.getY() + 1, raiderPosition.getZ()),
          new Node(raiderPosition.getX() + 50, raiderPosition.getY() + 1, raiderPosition.getZ())),
          townHall, true);
        final PathResult<Callable<Path>> delayedSpawnPath = new PathResult<>()
        {
            @Override
            public boolean isDone()
            {
                return latePathComplete.get();
            }

            @Override
            public Path getPath()
            {
                return latePath;
            }
        };
        raidEvent.setSpawnPath(delayedSpawnPath);

        final AbstractEntityRaiderMob raider = ModEntities.BARBARIAN.create(level);
        helper.assertTrue(raider != null, "Raider navigation fixture could not create a barbarian");
        raider.setPos(raiderPosition.getX() + 0.5D, raiderPosition.getY(), raiderPosition.getZ() + 0.5D);
        helper.assertTrue(level.addFreshEntity(raider), "Raider navigation fixture could not add the barbarian");
        raider.setColony(colony);
        raider.setEventID(raidEvent.getID());
        raider.registerWithColony();
        raider.setInvulnerable(false);
        final double initialDistance = raider.blockPosition().distSqr(townHall);
        final int[] navigationTicks = {0};
        final boolean[] routeIssued = {false};
        final boolean[] lateWaypointsReceived = {false};

        helper.onEachTick(() ->
        {
            navigationTicks[0]++;
            if (navigationTicks[0] == 20)
            {
                latePathComplete.set(true);
                raidEvent.onUpdate();
            }
            if (latePathComplete.get() && !raidEvent.getWayPoints().isEmpty())
            {
                lateWaypointsReceived[0] = true;
            }
            if (!raider.isAlive())
            {
                raidEvent.onFinish();
                helper.assertTrue(false, "Raider disappeared while testing direct navigation without waypoints");
                return;
            }

            if (raider.getNavigation().getDesiredPos() != null || raider.blockPosition().distSqr(townHall) < initialDistance)
            {
                routeIssued[0] = true;
            }

            if (navigationTicks[0] >= 90 && routeIssued[0] && lateWaypointsReceived[0])
            {
                raidEvent.onFinish();
                raidEvent.setStatus(EventStatus.DONE);
                helper.succeed();
                return;
            }

            if (navigationTicks[0] >= 190)
            {
                raidEvent.onFinish();
                raidEvent.setStatus(EventStatus.DONE);
                helper.assertTrue(false,
                  "RaiderWalkAI did not issue a direct route when raid waypoints were empty: position="
                    + raider.blockPosition() + "; target=" + townHall
                    + "; navigationDone=" + raider.getNavigation().isDone()
                    + "; lateWaypoints=" + raidEvent.getWayPoints());
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void citizenSpawnRegistersAndSerializesEntityData(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }

        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "Citizen fixture Town Hall did not create a colony-building block entity");

        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final IColony created = IColonyManager.getInstance().createColony(
          level, townHall, player, "Fabric Citizen GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(created != null, "Citizen fixture colony was not created");

        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        created.getBuildingManager().addNewBuilding(hut, level);

        final ICitizenData citizenData = created.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizenData != null, "Citizen manager did not create citizen data");
        helper.assertTrue(citizenData.getEntity().isPresent(), "Citizen data did not register a live entity");
        final AbstractEntityCitizen entity = citizenData.getEntity().orElse(null);
        helper.assertTrue(entity instanceof EntityCitizen, "Citizen data registered the wrong entity type");
        helper.assertTrue(entity.getCivilianID() == citizenData.getId(), "Citizen entity/data ids diverged");
        helper.assertTrue(entity.getCitizenData() == citizenData, "Citizen entity did not retain its data object");

        final CompoundTag citizenNBT = citizenData.serializeNBT();
        helper.assertTrue(citizenNBT.contains("id") && citizenNBT.contains("pos"),
          "Citizen data did not serialize identity and position");
        final CompoundTag colonyNBT = created.getColonyTag();
        final Colony loaded = Colony.loadColony(colonyNBT.copy(), level);
        final ICitizenData loadedCitizen = loaded.getCitizenManager().getCivilian(citizenData.getId());
        helper.assertTrue(loadedCitizen != null, "Colony NBT round-trip lost citizen data");
        helper.assertTrue(loadedCitizen.getName().equals(citizenData.getName()),
          "Colony NBT round-trip changed citizen name");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void supplyLootModifierAddsCampAndShipEntries(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        final LootParams params = new LootParams.Builder(level)
          .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
          .create(LootContextParamSets.CHEST);
        final LootTable campTarget = level.getServer().getLootData().getLootTable(
          new ResourceLocation("minecraft", "chests/simple_dungeon"));
        final LootTable shipTarget = level.getServer().getLootData().getLootTable(
          new ResourceLocation("minecraft", "chests/shipwreck_supply"));
        helper.assertTrue(campTarget != null, "Vanilla camp target loot table was not loaded");
        helper.assertTrue(shipTarget != null, "Vanilla ship target loot table was not loaded");

        boolean campFound = false;
        boolean shipFound = false;
        for (int attempt = 0; attempt < 256 && (!campFound || !shipFound); attempt++)
        {
            if (!campFound)
            {
                for (final ItemStack stack : campTarget.getRandomItems(params))
                {
                    if (stack.is(ModItems.supplyCamp))
                    {
                        campFound = true;
                        helper.assertTrue(stack.hasTag() && "instant".equals(stack.getTag().getString("Placement")),
                          "Supply camp loot lost its instant-placement NBT");
                    }
                }
            }
            if (!shipFound)
            {
                for (final ItemStack stack : shipTarget.getRandomItems(params))
                {
                    if (stack.is(ModItems.supplyChest))
                    {
                        shipFound = true;
                        helper.assertTrue(stack.hasTag() && "instant".equals(stack.getTag().getString("Placement")),
                          "Supply ship loot lost its instant-placement NBT");
                    }
                }
            }
        }

        helper.assertTrue(campFound, "Supply camp loot was not added to a configured vanilla chest table");
        helper.assertTrue(shipFound, "Supply ship loot was not added to a configured vanilla chest table");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void supplyCampAndShipPlacementValidateTerrain(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Supply placement fixture could not load structure packs");
        helper.assertTrue(!MineColonies.getConfig().getServer().noSupplyPlacementRestrictions.get(),
          "Supply placement terrain checks are disabled by noSupplyPlacementRestrictions");

        final ServerLevel level = helper.getLevel();
        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos relativePlacement = null;
        for (int offset = 256; offset <= 32768 && relativePlacement == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativePlacement = candidate;
            }
        }
        helper.assertTrue(relativePlacement != null,
          "Supply placement fixture could not find a site outside all colony claims");
        final BlockPos placement = helper.absolutePos(relativePlacement);
        final Blueprint campReference = StructurePacks.getBlueprint(Constants.DEFAULT_STYLE, "decorations/supplies/supplycamp.blueprint");
        helper.assertTrue(campReference != null && campReference.getSizeX() > 0 && campReference.getSizeZ() > 0,
          "Default supply-camp blueprint could not be resolved");

        // Exercise the exact terrain rules with a tiny fixture; validating the full
        // rendered structure footprint would make this server-side test needlessly costly.
        final Blueprint camp = new Blueprint((short) 3, (short) 1, (short) 3);
        camp.setCachePrimaryOffset(BlockPos.ZERO);

        final BlockPos campOrigin = placement.subtract(camp.getPrimaryBlockOffset());
        final int campGroundY = campOrigin.getY() + BlueprintTagUtils.getNumberOfGroundLevels(camp, 1) - 1;
        for (int x = 0; x < camp.getSizeX(); x++)
        {
            for (int z = 0; z < camp.getSizeZ(); z++)
            {
                final BlockPos ground = new BlockPos(campOrigin.getX() + x, campGroundY, campOrigin.getZ() + z);
                level.setBlock(ground, Blocks.STONE.defaultBlockState(), 2);
            }
        }

        final List<PlacementError> campErrors = new ArrayList<>();
        helper.assertTrue(ItemSupplyCampDeployer.canCampBePlaced(level, placement, campErrors, player, camp),
          "A camp blueprint on solid ground with clear overhead was rejected: "
            + campErrors.stream().map(error -> error.getType() + "@" + error.getPos()).toList());
        helper.assertTrue(campErrors.isEmpty(), "Valid camp placement unexpectedly reported terrain errors");

        final BlockPos obstruction = new BlockPos(campOrigin.getX(), campGroundY + 1, campOrigin.getZ());
        level.setBlock(obstruction, Blocks.STONE.defaultBlockState(), 3);
        campErrors.clear();
        helper.assertTrue(!ItemSupplyCampDeployer.canCampBePlaced(level, placement, campErrors, player, camp),
          "A camp blueprint with a solid block overhead was accepted");
        helper.assertTrue(campErrors.stream().anyMatch(error ->
            error.getType() == PlacementError.PlacementErrorType.NEEDS_AIR_ABOVE),
          "Camp overhead obstruction did not report NEEDS_AIR_ABOVE");

        final Blueprint shipReference = StructurePacks.getBlueprint(Constants.DEFAULT_STYLE, "decorations/supplies/supplyship.blueprint");
        helper.assertTrue(shipReference != null && shipReference.getSizeX() > 0 && shipReference.getSizeZ() > 0,
          "Default supply-ship blueprint could not be resolved");

        final Blueprint ship = new Blueprint((short) 3, (short) 1, (short) 3);
        ship.setCachePrimaryOffset(BlockPos.ZERO);
        final BlockPos shipOrigin = placement.subtract(ship.getPrimaryBlockOffset());
        final int waterLevels = BlueprintTagUtils.getNumberOfGroundLevels(ship, 3);
        for (int x = 0; x < ship.getSizeX(); x++)
        {
            for (int z = 0; z < ship.getSizeZ(); z++)
            {
                for (int y = 0; y <= waterLevels + 7; y++)
                {
                    final BlockPos pos = new BlockPos(shipOrigin.getX() + x, shipOrigin.getY() + y, shipOrigin.getZ() + z);
                    level.setBlock(pos, y < waterLevels ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }

        helper.assertTrue(ItemSupplyChestDeployer.canShipBePlaced(level, placement, ship, null, player),
          "Server-only ship validation diverged on valid water");
        final List<PlacementError> shipErrors = new ArrayList<>();
        helper.assertTrue(ItemSupplyChestDeployer.canShipBePlaced(level, placement, ship, shipErrors, player),
          "A ship blueprint over water with clear overhead was rejected: " + shipErrors);
        helper.assertTrue(shipErrors.isEmpty(), "Valid ship placement unexpectedly reported terrain errors");

        final BlockPos missingWater = new BlockPos(shipOrigin.getX(), shipOrigin.getY(), shipOrigin.getZ());
        level.setBlock(missingWater, Blocks.AIR.defaultBlockState(), 2);
        shipErrors.clear();
        helper.assertTrue(!ItemSupplyChestDeployer.canShipBePlaced(level, placement, ship, null, player),
          "Server accepted a ship with a dry waterline");
        helper.assertTrue(!ItemSupplyChestDeployer.canShipBePlaced(level, placement, ship, shipErrors, player),
          "A ship blueprint with a dry waterline was accepted");
        helper.assertTrue(shipErrors.stream().anyMatch(error ->
            error.getType() == PlacementError.PlacementErrorType.NOT_WATER),
          "Ship waterline error did not report NOT_WATER");
        helper.assertTrue(shipErrors.stream().anyMatch(error -> error.getPos().equals(missingWater)),
          "The placement cursor overwrote the missing water position");
        player.getInventory().setItem(0, new ItemStack(ModItems.supplyChest));
        ship.setFileName("supplyship");
        new SuppliesHandler().handle(ship, Constants.DEFAULT_STYLE, "decorations/supplies/supplyship.blueprint", false,
          level, player, placement, new com.ldtteam.structurize.util.PlacementSettings());
        helper.assertTrue(player.getInventory().getItem(0).is(ModItems.supplyChest), "Dry terrain consumed the ship deployer");
        helper.succeed();
        LOGGER.info("GameTest supplyCampAndShipPlacementValidateTerrain passed all assertions");
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void colonyProtectionCallbackDeniesUnauthorizedTownHallAccess(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 256; offset <= 8192 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "Protection fixture could not find an unclaimed Town Hall position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final int townHallChunkX = townHall.getX() >> 4;
        final int townHallChunkZ = townHall.getZ() >> 4;
        level.setChunkForced(townHallChunkX, townHallChunkZ, true);
        level.getChunk(townHallChunkX, townHallChunkZ);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "Protection fixture Town Hall did not create a colony-building block entity");

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Protection GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Protection fixture colony was not created");
        helper.assertTrue(colony.getPermissions().hasPermission(owner, Action.ACCESS_HUTS),
          "Protection fixture owner did not receive Access Huts permission: uuid=" + owner.getUUID()
            + "; profile=" + owner.getGameProfile().getId()
            + "; rank=" + colony.getPermissions().getRank(owner).getName());
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(hut, level) != null,
          "Protection fixture Town Hall was not registered");
        helper.assertTrue(IColonyManager.getInstance().getIColony(level, townHall) == colony,
          "Protection fixture Town Hall resolved to a different colony after registration");

        final ServerPlayer stranger = makeNonCreativeServerPlayer(level);
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(townHall), Direction.UP, townHall, false);
        final InteractionResult denied = UseBlockCallback.EVENT.invoker().interact(
          stranger, level, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(denied == InteractionResult.FAIL,
          "Unauthorized Town Hall interaction was not denied by the Fabric protection callback: " + denied);

        final InteractionResult allowed = UseBlockCallback.EVENT.invoker().interact(
          owner, level, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(allowed != InteractionResult.FAIL,
          "Colony owner was incorrectly denied by the Fabric protection callback");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void mobConversionCallbackDispatchesRetainedEvent(final GameTestHelper helper)
    {
        final AtomicBoolean eventSeen = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(event ->
        {
            if (event instanceof com.minecolonies.fabric.event.entity.living.LivingConversionEvent.Pre)
            {
                eventSeen.set(true);
            }
        });

        final Mob previous = EntityType.ZOMBIE_VILLAGER.create(helper.getLevel());
        final Mob converted = EntityType.VILLAGER.create(helper.getLevel());
        helper.assertTrue(previous != null && converted != null, "Vanilla conversion fixtures could not be created");
        // The tavern fixture claims its own chunk in the same server-side
        // GameTest world.  Place this deliberately unrelated conversion well
        // outside that claim so the assertion tests event dispatch, not the
        // neighbouring colony's visitor rule.
        final BlockPos unrelatedConversionPos = helper.absolutePos(new BlockPos(256, 1, 256));
        previous.setPos(unrelatedConversionPos.getX() + 0.5, unrelatedConversionPos.getY(), unrelatedConversionPos.getZ() + 0.5);
        converted.setPos(previous.getX(), previous.getY(), previous.getZ());
        ServerLivingEntityEvents.MOB_CONVERSION.invoker().onConversion(previous, converted, true);
        helper.assertTrue(eventSeen.get(), "Fabric mob-conversion callback did not dispatch the retained event");
        helper.assertTrue(!converted.isRemoved(), "Unrelated conversion was canceled by the retained bridge");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void tavernConversionCreatesVisitorAndDiscardsVanillaCandidate(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        // Keep the conversion inside the GameTest entity-ticking area.  The
        // visitor manager intentionally defers spawns in simulation chunks
        // that are merely loaded but not ticking entities.
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeTavern = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos tavernPos = helper.absolutePos(relativeTavern);
        level.getChunkAt(townHall);
        level.getChunkAt(tavernPos);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeTavern, ModBlocks.blockHutTavern);

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        final BlockEntity tavernEntity = level.getBlockEntity(tavernPos);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "Visitor fixture Town Hall did not create a colony-building block entity");
        helper.assertTrue(tavernEntity instanceof TileEntityColonyBuilding,
          "Visitor fixture tavern did not create a colony-building block entity");

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Visitor GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Visitor fixture colony was not created");

        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);
        // A freshly placed level-one blueprint normally inherits the claim
        // made during the level-zero placement tick.  This direct fixture
        // creates the finished schematic in one call, so reproduce that claim
        // before resolving the conversion position through the colony manager.
        // The conversion handler resolves the colony through the chunk's
        // owning-colony entry, not merely through the list of nearby claims.
        // Reproduce the completed Town Hall claim with the same force-owner
        // path used by the in-game claim command.
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 0, level, true);

        final TileEntityColonyBuilding tavernHut = (TileEntityColonyBuilding) tavernEntity;
        tavernHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        tavernHut.setBlueprintPath("fundamentals/tavern1.blueprint");
        tavernHut.setSchematicName("tavern1");
        final IBuilding tavern = colony.getBuildingManager().addNewBuilding(tavernHut, level);
        helper.assertTrue(tavern != null && tavern.getBuildingLevel() >= 1,
          "Visitor fixture tavern was not registered at level one");
        helper.assertTrue(colony.hasBuilding("tavern", 1, false),
          "Visitor fixture colony did not expose its tavern to conversion logic");

        final BlockPos conversionPos = townHall.above(2);
        helper.assertTrue(IColonyManager.getInstance().getIColony(level, conversionPos) == colony,
          "Visitor conversion position did not resolve to the fixture colony");
        helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, conversionPos),
          "Visitor conversion position is not in an entity-ticking chunk");
        owner.teleportTo(conversionPos.getX() + 0.5, conversionPos.getY(), conversionPos.getZ() + 0.5);
        helper.runAfterDelay(1, () ->
        {
            final net.minecraft.world.entity.monster.ZombieVillager previous =
              EntityType.ZOMBIE_VILLAGER.create(level);
            final Mob converted = EntityType.VILLAGER.create(level);
            helper.assertTrue(previous != null && converted != null, "Visitor conversion entities could not be created");
            previous.setPos(conversionPos.getX() + 0.5, conversionPos.getY(), conversionPos.getZ() + 0.5);
            converted.setPos(previous.getX(), previous.getY(), previous.getZ());
            final Set<Integer> visitorsBefore = new HashSet<>(colony.getVisitorManager().getCivilianDataMap().keySet());
            helper.assertTrue(level.addFreshEntity(previous), "Zombie Villager could not be added to the conversion fixture");

            // Other GameTests share this server world and may finish their
            // direct colony setup after this fixture was initialized.  The
            // conversion handler resolves the colony from the owning-colony
            // chunk entry, so refresh this fixture's completed Town Hall claim
            // at the actual conversion boundary and verify that lookup before
            // dispatching the Fabric callback.
            ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 0, level, true);
            final IColony resolvedColony = IColonyManager.getInstance().getIColony(level, conversionPos);
            helper.assertTrue(resolvedColony == colony && resolvedColony.hasBuilding("tavern", 1, false),
              "Visitor conversion chunk no longer resolves to its tavern colony: " + resolvedColony);

            checkCureWithoutPrices(helper, previous, colony);
            final AtomicBoolean conversionCanceled = new AtomicBoolean(false);
            final Object conversionProbe = new Object()
            {
                @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
                public void observe(final LivingConversionEvent.Pre event)
                {
                    if (event.getEntity() == previous)
                    {
                        conversionCanceled.set(event.isCanceled());
                    }
                }
            };
            MinecraftForge.EVENT_BUS.register(conversionProbe);
            try
            {
                ServerLivingEntityEvents.MOB_CONVERSION.invoker().onConversion(previous, converted, true);
            }
            finally
            {
                MinecraftForge.EVENT_BUS.unregister(conversionProbe);
            }

            helper.assertTrue(conversionCanceled.get(), "Tavern conversion event was not canceled by the retained handler");
            helper.assertTrue(converted.isRemoved(), "Tavern conversion left the vanilla candidate alive");
            final Set<Integer> visitorsAfter = new HashSet<>(colony.getVisitorManager().getCivilianDataMap().keySet());
            visitorsAfter.removeAll(visitorsBefore);
            helper.assertTrue(visitorsAfter.size() == 1,
              "Tavern conversion did not create exactly one visitor: " + visitorsAfter);
            final int visitorId = visitorsAfter.iterator().next();
            final var visitorData = colony.getVisitorManager().getVisitor(visitorId);
            helper.assertTrue(visitorData != null && visitorData.getHomeBuilding() == tavern,
              "Converted visitor was not assigned to the registered tavern");
            helper.assertTrue(visitorData.getEntity().isPresent() && visitorData.getEntity().get() instanceof VisitorCitizen,
              "Tavern conversion did not spawn a VisitorCitizen entity");
            final var guests = colony.getVisitorManager();
            final var module = tavern.getModule(BuildingModules.TAVERN_VISITOR);
            final var visitor = visitorData.getEntity().orElseThrow();
            final ServerPlayer stranger = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "visitorprobe"));
            final float health = visitor.getHealth();
            helper.assertTrue(!colony.getPermissions().hasPermission(stranger, Action.HURT_VISITOR)
              && !visitor.hurt(level.damageSources().playerAttack(stranger), 4)
              && visitor.getHealth() == health && visitor.getLastHurtByMob() == null,
              "A denied attack injured or provoked a visitor");
            final var savedGuest = visitor.saveWithoutId(new CompoundTag());
            guests.spawnOrCreateCivilian(visitorData, level, conversionPos, true);
            helper.assertTrue(visitorData.getEntity().orElse(null) == visitor && visitor.isAlive(),
              "Double spawn replaced a live guest");
            visitor.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            helper.assertTrue(visitorData.getEntity().isEmpty(), "Section unload retained a guest");
            visitorData.updateEntityIfNecessary();
            final var replacement = visitorData.getEntity().orElseThrow();
            final var staleGuest = ModEntities.VISITOR.create(level);
            staleGuest.load(savedGuest);
            helper.assertTrue(staleGuest.isRemoved() && replacement.isAlive() && visitorData.getEntity().orElse(null) == replacement,
              "Loading a previous visit replaced a current guest");
            replacement.die(level.damageSources().generic());
            final var afterDeath = new CompoundTag();
            module.serializeNBT(afterDeath);
            helper.assertTrue(guests.getVisitor(visitorId) == null && !module.getExternalCitizens().contains(visitorId)
              && afterDeath.getInt("novisit") >= 30000, "Visitor death did not release the correct tavern slot and apply the delay");
            module.getExternalCitizens().add(visitorId);
            for (int i = 0; i < 2; i++)
            {
                final IVisitorData remaining = (IVisitorData) guests.createAndRegisterCivilianData();
                remaining.setHomeBuilding(tavern);
                module.getExternalCitizens().add(remaining.getId());
            }
            module.onDestroyed();
            helper.assertTrue(module.getExternalCitizens().isEmpty() && visitorsBefore.equals(guests.getCivilianDataMap().keySet()),
              "Destroying the tavern leaked a visitor or removed an unrelated one");
            helper.succeed();
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void checkCureWithoutPrices(final GameTestHelper helper, final Mob patient, final IColony colony)
    {
        final var catalog = IColonyManager.getInstance().getCompatibilityManager();
        final int guests = colony.getVisitorManager().getCivilianDataMap().size();
        try
        {
            final var field = catalog.getClass().getDeclaredField("recruitmentCostsWeights");
            field.setAccessible(true);
            final List costs = (List) field.get(catalog);
            final List saved = List.copyOf(costs);
            try
            {
                costs.clear();
                final var conversion = new LivingConversionEvent.Pre(patient, EntityType.VILLAGER);
                MinecraftForge.EVENT_BUS.post(conversion);
                helper.assertTrue(!conversion.isCanceled() && !patient.isRemoved()
                  && colony.getVisitorManager().getCivilianDataMap().size() == guests, "An empty price list blocked a normal cure");
            }
            finally
            {
                costs.clear();
                costs.addAll(saved);
            }
        }
        catch (final ReflectiveOperationException failure)
        {
            throw new IllegalStateException("Cannot isolate the recruitment catalog", failure);
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void pharaoScepterUseAndArrowLooseBridgePreserveForgeSemantics(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final ItemStack scepter = new ItemStack(ModItems.pharaoscepter);
        player.setItemInHand(InteractionHand.MAIN_HAND, scepter);

        final InteractionResultHolder<ItemStack> use = ModItems.pharaoscepter.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(use.getResult() == InteractionResult.CONSUME,
          "Pharao scepter use did not return CONSUME: " + use.getResult());
        helper.assertTrue(player.isUsingItem(),
          "Pharao scepter use was short-circuited before startUsingItem");
        player.stopUsingItem();

        helper.assertTrue(ForgeEventFactory.onArrowNock(scepter, level, player, InteractionHand.MAIN_HAND, true) == null,
          "ArrowNockEvent bridge changed Forge's neutral no-listener result");

        final AtomicBoolean nockSeen = new AtomicBoolean();
        final Object actionListener = new Object()
        {
            @SubscribeEvent
            public void overrideArrowNock(final ArrowNockEvent event)
            {
                helper.assertTrue(event.getEntity() == player, "ArrowNockEvent exposed the wrong player");
                helper.assertTrue(event.getBow() == scepter, "ArrowNockEvent exposed the wrong item stack");
                helper.assertTrue(event.getLevel() == level, "ArrowNockEvent exposed the wrong level");
                helper.assertTrue(event.getHand() == InteractionHand.MAIN_HAND, "ArrowNockEvent exposed the wrong hand");
                helper.assertTrue(event.hasAmmo(), "ArrowNockEvent lost the has-ammo flag");
                event.setAction(new InteractionResultHolder<>(InteractionResult.SUCCESS, event.getBow()));
                nockSeen.set(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(actionListener);
        try
        {
            final InteractionResultHolder<ItemStack> alternate = ForgeEventFactory.onArrowNock(
              scepter, level, player, InteractionHand.MAIN_HAND, true);
            helper.assertTrue(nockSeen.get(), "ArrowNockEvent bridge did not dispatch its event");
            helper.assertTrue(alternate != null && alternate.getResult() == InteractionResult.SUCCESS
                && alternate.getObject() == scepter,
              "ArrowNockEvent listener result was not returned to the caller");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(actionListener);
        }

        final Object cancelNock = new Object()
        {
            @SubscribeEvent
            public void cancelArrowNock(final ArrowNockEvent event)
            {
                event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(cancelNock);
        try
        {
            final InteractionResultHolder<ItemStack> canceled = ForgeEventFactory.onArrowNock(
              scepter, level, player, InteractionHand.MAIN_HAND, true);
            helper.assertTrue(canceled != null && canceled.getResult() == InteractionResult.FAIL
                && canceled.getObject() == scepter,
              "Canceled ArrowNockEvent did not return Forge's failure result");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(cancelNock);
        }

        final Object cancelListener = new Object()
        {
            @SubscribeEvent
            public void cancelArrowLoose(final ArrowLooseEvent event)
            {
                event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(cancelListener);
        try
        {
            final int charge = ForgeEventFactory.onArrowLoose(scepter, level, player, 20, true);
            helper.assertTrue(charge == -1,
              "Canceled ArrowLooseEvent did not stop the scepter shot: " + charge);
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(cancelListener);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void extendedMenuTypesPreserveOpeningBuffer(final GameTestHelper helper)
    {
        helper.assertTrue(ModContainers.citizenInv.get() instanceof ExtendedScreenHandlerType,
          "Citizen inventory menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.buildingInv.get() instanceof ExtendedScreenHandlerType,
          "Building inventory menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.rackInv.get() instanceof ExtendedScreenHandlerType,
          "Rack menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.graveInv.get() instanceof ExtendedScreenHandlerType,
          "Grave menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.craftingFurnace.get() instanceof ExtendedScreenHandlerType,
          "Furnace crafting menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.craftingGrid.get() instanceof ExtendedScreenHandlerType,
          "Crafting menu is not an extended Fabric screen handler type");
        helper.assertTrue(ModContainers.craftingBrewingstand.get() instanceof ExtendedScreenHandlerType,
          "Brewing menu is not an extended Fabric screen handler type");

        final MenuType<OpeningDataMenu> type = IForgeMenuType.create(
          (windowId, inventory, buffer) -> new OpeningDataMenu(windowId, buffer.readVarInt()));
        helper.assertTrue(type instanceof ExtendedScreenHandlerType,
          "IForgeMenuType did not create an extended screen handler type");

        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            buffer.writeVarInt(731);
            @SuppressWarnings("unchecked")
            final ExtendedScreenHandlerType<OpeningDataMenu> extendedType =
              (ExtendedScreenHandlerType<OpeningDataMenu>) (ExtendedScreenHandlerType<?>) type;
            final OpeningDataMenu menu = extendedType.create(4, player.getInventory(), buffer);
            helper.assertTrue(menu.openingData == 731,
              "Extended screen handler factory did not receive the opening buffer");
        }
        finally
        {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void gameplayMixinsPreserveCancellableForgeEvents(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer player = helper.makeMockServerPlayerInLevel();
        final CancellableGameplayEventsProbe probe = new CancellableGameplayEventsProbe();
        MinecraftForge.EVENT_BUS.register(probe);
        try
        {
            final ItemEntity pickedUp = new ItemEntity(level, player.getX(), player.getY(), player.getZ(),
              new ItemStack(net.minecraft.world.item.Items.DIRT));
            pickedUp.playerTouch(player);
            helper.assertTrue(probe.pickup, "ItemEntity.playerTouch did not dispatch EntityItemPickupEvent");
            helper.assertTrue(!pickedUp.isRemoved(), "Canceled item pickup removed the item entity");

            final ItemEntity tossed = player.drop(new ItemStack(net.minecraft.world.item.Items.DIRT), false, false);
            helper.assertTrue(probe.toss, "Player.drop did not dispatch ItemTossEvent");
            helper.assertTrue(tossed == null || tossed.isRemoved(),
              "Canceled item toss left a spawned item entity in the world");

            final BlockPos farmland = helper.absolutePos(new BlockPos(1, 1, 1));
            helper.setBlock(new BlockPos(1, 1, 1), Blocks.FARMLAND);
            ((FarmBlock) Blocks.FARMLAND).fallOn(level, level.getBlockState(farmland), farmland, player, 10.0F);
            helper.assertTrue(probe.trample, "FarmBlock.fallOn did not dispatch FarmlandTrampleEvent");
            helper.assertTrue(level.getBlockState(farmland).is(Blocks.FARMLAND),
              "Canceled farmland trample still converted farmland to dirt");

            final Mob hostile = EntityType.ZOMBIE.create(level);
            helper.assertTrue(hostile != null, "Mob spawn fixture could not create a zombie");
            hostile.setPos(player.getX(), player.getY(), player.getZ());
            final java.lang.reflect.Method spawnCheck = NaturalSpawner.class.getDeclaredMethod(
              "isValidPositionForMob", ServerLevel.class, Mob.class, double.class);
            spawnCheck.setAccessible(true);
            final boolean spawnAllowed = (boolean) spawnCheck.invoke(null, level, hostile, 0.0D);
            helper.assertTrue(probe.spawn, "NaturalSpawner did not dispatch MobSpawnEvent.PositionCheck");
            helper.assertTrue(!spawnAllowed, "Canceled mob position check allowed the hostile spawn");
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new AssertionError("Could not invoke the vanilla mob spawn position gate", exception);
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(probe);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void projectileImpactBridgePreservesCancellation(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Entity projectile = EntityType.ARROW.create(level);
        helper.assertTrue(projectile != null, "Projectile impact fixture could not create an arrow");
        final HitResult hitResult = new net.minecraft.world.phys.BlockHitResult(
          new net.minecraft.world.phys.Vec3(0.5D, 1.0D, 0.5D), Direction.UP, BlockPos.ZERO, false);
        final AtomicBoolean eventSeen = new AtomicBoolean();
        final Object cancelListener = new Object()
        {
            @SubscribeEvent
            public void observe(final ProjectileImpactEvent event)
            {
                helper.assertTrue(event.getProjectile() == projectile,
                  "Projectile impact event exposed the wrong projectile");
                helper.assertTrue(event.getHitResult() == hitResult,
                  "Projectile impact event exposed the wrong hit result");
                eventSeen.set(true);
                event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(cancelListener);
        try
        {
            helper.assertTrue(ForgeEventFactory.onProjectileImpact(projectile, hitResult),
              "Canceled projectile impact did not return true");
            helper.assertTrue(eventSeen.get(), "Projectile impact bridge did not dispatch its event");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(cancelListener);
            projectile.discard();
        }

        helper.assertTrue(!ForgeEventFactory.onProjectileImpact(projectile, hitResult),
          "Projectile impact bridge remained canceled after listener removal");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void fishingEventBridgePreservesRodDamageAndCancellation(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final NewBobberEntity hook = new NewBobberEntity(ModEntities.FISHHOOK, level);
        hook.setPos(helper.absolutePos(new BlockPos(1, 1, 1)).getCenter());
        final ItemStack fish = new ItemStack(Items.COD);
        final java.util.List<ItemStack> drops = java.util.List.of(fish);
        final AtomicBoolean eventSeen = new AtomicBoolean();
        final Object cancelListener = new Object()
        {
            @SubscribeEvent
            public void cancelFishing(final ItemFishedEvent event)
            {
                helper.assertTrue(event.getHookEntity() == hook, "ItemFishedEvent exposed the wrong hook");
                helper.assertTrue(event.getDrops().size() == 1 && event.getDrops().get(0) == fish,
                  "ItemFishedEvent did not preserve the generated drops");
                helper.assertTrue(event.getRodDamage() == 1, "ItemFishedEvent exposed the wrong default rod damage");
                event.damageRodBy(4);
                event.setCanceled(true);
                eventSeen.set(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(cancelListener);
        try
        {
            final ItemFishedEvent canceled = ForgeEventFactory.onPlayerFishedItem(drops, 1, hook);
            helper.assertTrue(eventSeen.get(), "ItemFishedEvent bridge did not dispatch its event");
            helper.assertTrue(canceled.isCanceled() && canceled.getRodDamage() == 4,
              "ItemFishedEvent did not preserve cancellation and modified rod damage");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(cancelListener);
            hook.discard();
        }

        final ItemFishedEvent neutral = ForgeEventFactory.onPlayerFishedItem(drops, 1, hook);
        helper.assertTrue(!neutral.isCanceled() && neutral.getRodDamage() == 1,
          "ItemFishedEvent bridge retained listener state after unregistering");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void explosionProtectionPoliciesPreserveStartAndDamageSemantics(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        level.getChunkAt(townHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "Explosion protection Town Hall did not create a colony-building block entity");

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric Explosion GameTest Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "Explosion protection colony was not created");
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony.getBuildingManager().addNewBuilding(hut, level);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 0, level, true);

        final Mob victim = EntityType.COW.create(level);
        helper.assertTrue(victim != null, "Explosion protection victim could not be created");
        victim.setPos(townHall.getX() + 0.5D, townHall.getY(), townHall.getZ() + 0.5D);
        final Explosions previousPolicy = MineColonies.getConfig().getServer().turnOffExplosionsInColonies.get();
        final boolean previousProtection = MineColonies.getConfig().getServer().enableColonyProtection.get();
        try
        {
            MineColonies.getConfig().getServer().enableColonyProtection.set(true);
            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(Explosions.DAMAGE_PLAYERS);
            final var explosionSource = level.damageSources().explosion(null);
            final boolean protectedVictim = ServerLivingEntityEvents.ALLOW_DAMAGE.invoker()
              .allowDamage(victim, explosionSource, 4.0F);
            helper.assertTrue(!protectedVictim,
              "DAMAGE_PLAYERS policy allowed explosion damage to a non-hostile colony entity");

            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(Explosions.DAMAGE_ENTITIES);
            final boolean allowedVictim = ServerLivingEntityEvents.ALLOW_DAMAGE.invoker()
              .allowDamage(victim, explosionSource, 4.0F);
            helper.assertTrue(allowedVictim,
              "DAMAGE_ENTITIES policy incorrectly blocked explosion damage to a colony entity");

            final BlockPos relativeFilteredBlock = new BlockPos(4, 1, 2);
            final BlockPos filteredBlock = helper.absolutePos(relativeFilteredBlock);
            helper.setBlock(relativeFilteredBlock, Blocks.STONE);
            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(Explosions.DAMAGE_ENTITIES);
            level.explode(null, filteredBlock.getX() + 0.5D, filteredBlock.getY() + 0.5D,
              filteredBlock.getZ() + 0.5D, 2.0F, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
            helper.assertTrue(level.getBlockState(filteredBlock).is(Blocks.STONE),
              "ExplosionEvent.Detonate did not filter a colony block under DAMAGE_ENTITIES");

            final BlockPos relativeProtectedItem = new BlockPos(8, 1, 2);
            final BlockPos protectedItemPos = helper.absolutePos(relativeProtectedItem);
            final ItemEntity protectedItem = new ItemEntity(level, protectedItemPos.getX() + 0.5D,
              protectedItemPos.getY(), protectedItemPos.getZ() + 0.5D,
              new ItemStack(Blocks.DIRT));
            level.addFreshEntity(protectedItem);
            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(Explosions.DAMAGE_PLAYERS);
            level.explode(null, protectedItemPos.getX() + 0.5D, protectedItemPos.getY() + 0.5D,
              protectedItemPos.getZ() + 0.5D, 2.0F, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
            helper.assertTrue(!protectedItem.isRemoved(),
              "ExplosionEvent.Detonate did not filter a non-living colony entity under DAMAGE_PLAYERS");

            final BlockPos relativeProtectedBlock = new BlockPos(6, 1, 2);
            final BlockPos protectedBlock = helper.absolutePos(relativeProtectedBlock);
            helper.setBlock(relativeProtectedBlock, Blocks.STONE);
            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(Explosions.DAMAGE_NOTHING);
            level.explode(null, protectedBlock.getX() + 0.5D, protectedBlock.getY() + 0.5D,
              protectedBlock.getZ() + 0.5D, 2.0F, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
            helper.assertTrue(level.getBlockState(protectedBlock).is(Blocks.STONE),
              "Canceled ExplosionEvent.Start still allowed a colony block explosion");
        }
        finally
        {
            MineColonies.getConfig().getServer().turnOffExplosionsInColonies.set(previousPolicy);
            MineColonies.getConfig().getServer().enableColonyProtection.set(previousProtection);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void networkCodecsAndSplitEnvelopeRoundTrip(final GameTestHelper helper)
    {
        final NetworkChannel channel = Network.getNetwork();
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(isMessageRegistered(channel, ServerUUIDMessage.class),
          "Server UUID message was not registered");
        helper.assertTrue(isMessageRegistered(channel, GlobalQuestSyncMessage.class),
          "Global quest message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, GlobalResearchTreeMessage.class),
          "Global research-tree message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, CustomRecipeManagerMessage.class),
          "Custom recipe-manager message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, UpdateClientWithCompatibilityMessage.class),
          "Compatibility-sync message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, ColonyListMessage.class),
          "Colony-list message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, OpenDecoBuildWindowMessage.class),
          "Build-window message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, OpenPlantationFieldBuildWindowMessage.class),
          "Plantation-field build-window message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, OpenSuggestionWindowMessage.class),
          "Suggestion-window message was not registered on the server");
        helper.assertTrue(isMessageRegistered(channel, SaveStructureNBTMessage.class),
          "Scan-save message was not registered on the server");

        final List<Class<? extends IMessage>> clientColonyMessages = List.of(
          ColonyViewMessage.class,
          ColonyViewCitizenViewMessage.class,
          ColonyViewRemoveCitizenMessage.class,
          ColonyViewBuildingViewMessage.class,
          ColonyViewRemoveBuildingMessage.class,
          ColonyViewFieldsUpdateMessage.class,
          PermissionsMessage.View.class,
          ColonyViewWorkOrderMessage.class,
          ColonyViewRemoveWorkOrderMessage.class,
          UpdateChunkCapabilityMessage.class,
          UpdateChunkRangeCapabilityMessage.class,
          ColonyVisitorViewDataMessage.class,
          ColonyViewResearchManagerViewMessage.class,
          ColonyViewRemoveMessage.class);
        for (final Class<? extends IMessage> messageClass : clientColonyMessages)
        {
            helper.assertTrue(isMessageRegistered(channel, messageClass),
              "Client-bound colony-view message was not registered: " + messageClass.getSimpleName());
        }
        final List<Class<? extends IMessage>> clientFeedbackMessages = List.of(
          BlockParticleEffectMessage.class,
          CompostParticleMessage.class,
          CircleParticleEffectMessage.class,
          ItemParticleEffectMessage.class,
          LocalizedParticleEffectMessage.class,
          StreamParticleEffectMessage.class,
          SleepingParticleMessage.class,
          VanillaParticleMessage.class,
          StopMusicMessage.class,
          PlayAudioMessage.class,
          PlayMusicAtPosMessage.class,
          PlaySoundForCitizenMessage.class);
        for (final Class<? extends IMessage> messageClass : clientFeedbackMessages)
        {
            helper.assertTrue(isMessageRegistered(channel, messageClass),
              "Client-bound feedback message was not registered: " + messageClass.getSimpleName());
        }

        final FriendlyByteBuf colonyViewPayload = new FriendlyByteBuf(Unpooled.buffer());
        final ColonyViewMessage colonyViewMessage;
        try
        {
            colonyViewPayload.writeUtf("fabric-colony-view-codec-fixture");
            colonyViewPayload.writeVarInt(3);
            colonyViewMessage = new ColonyViewMessage(731, level.dimension(), colonyViewPayload);
        }
        finally
        {
            colonyViewPayload.release();
        }
        colonyViewMessage.setIsNewSubscription(true);
        assertClientBoundBufferedRoundTrip(helper, colonyViewMessage, ColonyViewMessage::new,
          "colonyBuffer", "ColonyViewMessage");

        final EntityCitizen citizen = (EntityCitizen) ModEntities.CITIZEN.create(level);
        helper.assertTrue(citizen != null, "Fishing hook fixture could not create a citizen entity");
        level.addFreshEntity(citizen);
        final NewBobberEntity sourceHook = new NewBobberEntity(ModEntities.FISHHOOK, level);
        sourceHook.setAngler(citizen, 0, 0);
        final NewBobberEntity syncedHook = new NewBobberEntity(ModEntities.FISHHOOK, level);
        syncedHook.getEntityData().assignValues(sourceHook.getEntityData().getNonDefaultValues());
        helper.assertTrue(syncedHook.getAnglerId() == citizen.getId(),
          "Fabric fishing-hook spawn data did not preserve the angler entity id");
        citizen.discard();

        final OpenDecoBuildWindowMessage original = new OpenDecoBuildWindowMessage(
          new BlockPos(11, 64, -7), Constants.DEFAULT_STYLE, "fundamentals/townhall1.blueprint",
          Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        final byte[] encoded = encode(original);
        final OpenDecoBuildWindowMessage decoded = new OpenDecoBuildWindowMessage();
        final FriendlyByteBuf decodeBuffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(encoded));
        try
        {
            decoded.fromBytes(decodeBuffer);
        }
        finally
        {
            decodeBuffer.release();
        }
        helper.assertTrue(Arrays.equals(encoded, encode(decoded)),
          "OpenDecoBuildWindowMessage changed during codec round-trip");

        assertClientBoundRoundTrip(helper,
          new BlockParticleEffectMessage(new BlockPos(-17, 68, 23), Blocks.OAK_PLANKS.defaultBlockState(), 3),
          BlockParticleEffectMessage::new, "BlockParticleEffectMessage");
        assertClientBoundRoundTrip(helper,
          new CompostParticleMessage(new BlockPos(21, 70, -11)), CompostParticleMessage::new,
          "CompostParticleMessage");
        assertClientBoundRoundTrip(helper,
          new ItemParticleEffectMessage(new ItemStack(Items.APPLE, 3), -12.5D, 68.25D, 4.75D,
            -0.375D, 1.125D, 1.62D), ItemParticleEffectMessage::new, "ItemParticleEffectMessage");
        assertClientBoundRoundTrip(helper,
          new LocalizedParticleEffectMessage(new ItemStack(Items.REDSTONE, 4), new BlockPos(-14, 72, 9)),
          LocalizedParticleEffectMessage::new, "LocalizedParticleEffectMessage");
        assertClientBoundRoundTrip(helper,
          new StreamParticleEffectMessage(new Vec3(1.25D, 70.5D, -2.75D), new Vec3(-6.5D, 74.125D, 8.875D),
            ParticleTypes.HAPPY_VILLAGER, 2, 9), StreamParticleEffectMessage::new,
          "StreamParticleEffectMessage");
        assertClientBoundRoundTrip(helper,
          new SleepingParticleMessage(-3.125D, 64.5D, 18.75D), SleepingParticleMessage::new,
          "SleepingParticleMessage");
        assertClientBoundRoundTrip(helper,
          new CircleParticleEffectMessage(new Vec3(4.125D, 65.25D, -3.875D), ParticleTypes.CRIT, 7),
          CircleParticleEffectMessage::new, "CircleParticleEffectMessage");
        assertClientBoundRoundTrip(helper,
          new VanillaParticleMessage(-2.25D, 72.5D, 13.75D, ParticleTypes.HAPPY_VILLAGER),
          VanillaParticleMessage::new, "VanillaParticleMessage");
        assertClientBoundRoundTrip(helper, new StopMusicMessage(), StopMusicMessage::new,
          "StopMusicMessage");
        assertClientBoundRoundTrip(helper,
          new PlayAudioMessage(SoundEvents.MUSIC_DISC_CAT, SoundSource.MUSIC), PlayAudioMessage::new,
          "PlayAudioMessage");
        assertClientBoundRoundTrip(helper,
          new PlayMusicAtPosMessage(SoundEvents.MUSIC_DISC_13, new BlockPos(6, 70, -9), level, 0.625F, 1.25F),
          PlayMusicAtPosMessage::new, "PlayMusicAtPosMessage");
        assertClientBoundRoundTrip(helper,
          new PlaySoundForCitizenMessage(123, SoundEvents.MUSIC_DISC_CAT, SoundSource.MUSIC,
            new BlockPos(-9, 73, 5), level, 0.375F, 1.625F, 40, 3),
          PlaySoundForCitizenMessage::new, "PlaySoundForCitizenMessage");

        final FriendlyByteBuf questPayload = new FriendlyByteBuf(Unpooled.buffer());
        questPayload.writeInt(1);
        questPayload.writeResourceLocation(new ResourceLocation(Constants.MOD_ID, "test/quest"));
        questPayload.writeByteArray("{\"title\":\"Test quest\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        final GlobalQuestSyncMessage questMessage;
        try
        {
            questMessage = new GlobalQuestSyncMessage(questPayload);
        }
        finally
        {
            questPayload.release();
        }
        assertClientBoundBufferedRoundTrip(helper, questMessage, GlobalQuestSyncMessage::new,
          null, "GlobalQuestSyncMessage");

        final FriendlyByteBuf researchPayload = new FriendlyByteBuf(Unpooled.buffer());
        researchPayload.writeVarInt(2);
        researchPayload.writeUtf("research-tree-payload");
        final GlobalResearchTreeMessage researchMessage;
        try
        {
            researchMessage = new GlobalResearchTreeMessage(researchPayload);
        }
        finally
        {
            researchPayload.release();
        }
        assertClientBoundBufferedRoundTrip(helper, researchMessage, GlobalResearchTreeMessage::new,
          null, "GlobalResearchTreeMessage");

        final FriendlyByteBuf recipePayload = new FriendlyByteBuf(Unpooled.buffer());
        recipePayload.writeVarInt(1);
        recipePayload.writeUtf("custom-recipe-manager-payload");
        final CustomRecipeManagerMessage recipeMessage;
        try
        {
            recipeMessage = new CustomRecipeManagerMessage(recipePayload);
        }
        finally
        {
            recipePayload.release();
        }
        assertClientBoundBufferedRoundTrip(helper, recipeMessage, CustomRecipeManagerMessage::new,
          null, "CustomRecipeManagerMessage");

        assertClientBoundBufferedRoundTrip(helper, new UpdateClientWithCompatibilityMessage(true),
          UpdateClientWithCompatibilityMessage::new, null, "UpdateClientWithCompatibilityMessage");

        assertClientBoundRoundTrip(helper,
          new OpenSuggestionWindowMessage(Blocks.DIAMOND_BLOCK.defaultBlockState(),
            new BlockPos(-8, 71, 14), new ItemStack(Items.IRON_INGOT, 5)),
          OpenSuggestionWindowMessage::new, "OpenSuggestionWindowMessage");
        assertClientBoundRoundTrip(helper,
          new OpenPlantationFieldBuildWindowMessage(new BlockPos(13, 68, -4), "colonial",
            "fields/plantation", Rotation.CLOCKWISE_90, Mirror.FRONT_BACK),
          OpenPlantationFieldBuildWindowMessage::new, "OpenPlantationFieldBuildWindowMessage");
        final CompoundTag scanNbt = new CompoundTag();
        scanNbt.putString("fixture", "client-scan");
        scanNbt.putInt("paletteSize", 3);
        assertClientBoundRoundTrip(helper,
          new SaveStructureNBTMessage(scanNbt, "client-scan.nbt"), SaveStructureNBTMessage::new,
          "SaveStructureNBTMessage");

        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer colonyOwner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, colonyOwner, "Fabric S2C Codec Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C codec fixture colony was not created");

        final ColonyListMessage decodedColonyRequest = decode(encode(new ColonyListMessage()), ColonyListMessage::new);
        helper.assertTrue(decodedColonyRequest.getColonyInfo().isEmpty(),
          "Empty colony-map request unexpectedly decoded colony summaries");
        final ColonyListMessage decodedColonyList = decode(
          encode(new ColonyListMessage(List.of(colony))), ColonyListMessage::new);
        final List<ColonyListMessage.ColonyInfo> colonyInfo = decodedColonyList.getColonyInfo();
        helper.assertTrue(colonyInfo.size() == 1, "Colony-map response changed its entry count");
        final ColonyListMessage.ColonyInfo decodedColony = colonyInfo.get(0);
        helper.assertTrue(decodedColony.getId() == colony.getID()
          && decodedColony.getCenter().equals(colony.getCenter())
          && decodedColony.getName().equals(colony.getName())
          && decodedColony.getCitizencount() == colony.getCitizenManager().getCurrentCitizenCount()
          && decodedColony.getOwner().equals(colony.getPermissions().getOwnerName()),
          "Colony-map response changed its id, center, name, citizen count or owner");

        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(),
          "S2C codec fixture structure-pack discovery was interrupted");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "S2C codec fixture Town Hall did not create a colony-building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding townHallBuilding = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(townHallBuilding != null, "S2C codec fixture Town Hall was not registered");
        assertTownHallMapUpdates(helper, (BuildingTownHall) townHallBuilding);

        for (final boolean joining : new boolean[] {false, true})
        {
            final Colony source = (Colony) colony;
            final FriendlyByteBuf snapshot = new FriendlyByteBuf(Unpooled.buffer());
            final ColonyViewMessage legacy;
            try
            {
                ColonyView.serializeNetworkData(source, snapshot, joining);
                legacy = new ColonyViewMessage(source.getID(), source.getDimension(), snapshot);
                legacy.setIsNewSubscription(joining);
            }
            finally
            {
                snapshot.release();
            }
            try
            {
                final ColonyViewMessage direct = new ColonyViewMessage(source, joining);
                helper.assertTrue(Arrays.equals(encode(legacy), encode(direct)), "Direct and legacy colony payloads differ");
                assertClientBoundBufferedRoundTrip(helper, direct, ColonyViewMessage::new, "colonyBuffer", "ColonyViewMessage");
            }
            finally
            {
                releaseMessageBuffer(legacy, "colonyBuffer");
            }
        }

        final var townHallChunkCapability = com.minecolonies.fabric.capability.CapabilityHooks.getCapability(
          level.getChunkAt(townHall), IColony.CLOSE_COLONY_CAP, null).resolve().orElse(null);
        helper.assertTrue(townHallChunkCapability != null,
          "S2C codec fixture Town Hall chunk did not expose its colony capability");
        assertClientBoundRoundTrip(helper,
          new UpdateChunkCapabilityMessage(townHallChunkCapability, townHall.getX() >> 4, townHall.getZ() >> 4),
          UpdateChunkCapabilityMessage::new, "UpdateChunkCapabilityMessage");
        assertClientBoundRoundTrip(helper,
          new UpdateChunkRangeCapabilityMessage(level, townHall.getX() >> 4, townHall.getZ() >> 4, 0, true),
          UpdateChunkRangeCapabilityMessage::new, "UpdateChunkRangeCapabilityMessage");

        assertClientBoundBufferedRoundTrip(helper,
          new ColonyViewBuildingViewMessage(townHallBuilding), ColonyViewBuildingViewMessage::new,
          "buildingData", "ColonyViewBuildingViewMessage");

        final ICitizenData viewCitizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(viewCitizen != null, "S2C codec fixture could not create a citizen view");
        assertClientBoundBufferedRoundTrip(helper,
          new ColonyViewCitizenViewMessage((Colony) colony, viewCitizen), ColonyViewCitizenViewMessage::new,
          "citizenBuffer", "ColonyViewCitizenViewMessage");
        viewCitizen.getEntity().ifPresent(AbstractEntityCitizen::discard);

        final FarmField viewField = FarmField.create(new BlockPos(31, 68, -19));
        viewField.setSeed(new ItemStack(Items.WHEAT));
        viewField.setFieldStage(FarmField.Stage.PLANTED);
        viewField.setRadius(Direction.NORTH, 3);
        assertClientBoundRoundTrip(helper,
          new ColonyViewFieldsUpdateMessage(colony, Set.of(viewField)), ColonyViewFieldsUpdateMessage::new,
          "ColonyViewFieldsUpdateMessage");

        assertClientBoundBufferedRoundTrip(helper,
          new PermissionsMessage.View((Colony) colony, colony.getPermissions().getRankOwner()),
          PermissionsMessage.View::new, "data", "PermissionsMessage.View");
        final WorkOrderBuilding viewWorkOrder = WorkOrderBuilding.create(WorkOrderType.BUILD, townHallBuilding);
        assertClientBoundBufferedRoundTrip(helper,
          new ColonyViewWorkOrderMessage((Colony) colony, List.of(viewWorkOrder)),
          ColonyViewWorkOrderMessage::new, "workOrderBuffer", "ColonyViewWorkOrderMessage");
        assertClientBoundBufferedRoundTrip(helper,
          new ColonyViewResearchManagerViewMessage(colony, colony.getResearchManager()),
          ColonyViewResearchManagerViewMessage::new, "researchManagerData", "ColonyViewResearchManagerViewMessage");
        final IVisitorData viewVisitor = (IVisitorData) colony.getVisitorManager().createAndRegisterCivilianData();
        viewVisitor.setRecruitCosts(new ItemStack(Items.EMERALD, 2));
        viewVisitor.setSittingPosition(townHall.above());
        assertClientBoundBufferedRoundTrip(helper,
          new ColonyVisitorViewDataMessage(colony, Set.of(viewVisitor), true),
          ColonyVisitorViewDataMessage::new, "visitorBuf", "ColonyVisitorViewDataMessage");
        colony.getVisitorManager().removeCivilian(viewVisitor);

        assertClientBoundRoundTrip(helper,
          new ColonyViewRemoveMessage(colony.getID(), level.dimension()), ColonyViewRemoveMessage::new,
          "ColonyViewRemoveMessage");
        assertClientBoundRoundTrip(helper,
          new ColonyViewRemoveCitizenMessage((Colony) colony, 733), ColonyViewRemoveCitizenMessage::new,
          "ColonyViewRemoveCitizenMessage");
        assertClientBoundRoundTrip(helper,
          new ColonyViewRemoveBuildingMessage((Colony) colony, new BlockPos(17, 68, -22)),
          ColonyViewRemoveBuildingMessage::new, "ColonyViewRemoveBuildingMessage");
        assertClientBoundRoundTrip(helper,
          new ColonyViewRemoveWorkOrderMessage((Colony) colony, 941),
          ColonyViewRemoveWorkOrderMessage::new, "ColonyViewRemoveWorkOrderMessage");

        final Set<BlockPos> expectedReached = Set.of(new BlockPos(-12, 64, 9), new BlockPos(3, 70, -21));
        final byte[] reachedPayload = encode(new SyncPathReachedMessage(expectedReached));
        final SyncPathReachedMessage decodedReached = decode(reachedPayload, SyncPathReachedMessage::new);
        helper.assertTrue(decodedReached.reached.equals(expectedReached),
          "SyncPathReachedMessage changed its client-bound block positions during decode");
        helper.assertTrue(decodedReached.getExecutionSide() == LogicalSide.CLIENT,
          "SyncPathReachedMessage no longer targets the client logical side");

        final MNode visitedNode = new MNode(new MNode(new BlockPos(4, 64, 2), 1.0D),
          new BlockPos(5, 64, 2), 2.0D, 1.5D, 3.5D);
        visitedNode.setReachedByWorker(true);
        final MNode unvisitedNode = new MNode(new BlockPos(-3, 65, 8), 4.5D);
        final MNode pathNode = new MNode(new BlockPos(6, 64, 2), 0.5D);
        final byte[] pathPayload = encode(new SyncPathMessage(
          Set.of(visitedNode), Set.of(unvisitedNode), Set.of(pathNode)));
        final SyncPathMessage decodedPath = decode(pathPayload, SyncPathMessage::new);
        helper.assertTrue(decodedPath.getExecutionSide() == LogicalSide.CLIENT,
          "SyncPathMessage no longer targets the client logical side");
        helper.assertTrue(decodedPath.lastDebugNodesVisited.size() == 1
          && decodedPath.lastDebugNodesNotVisited.size() == 1
          && decodedPath.lastDebugNodesPath.size() == 1,
          "SyncPathMessage changed its visited, unvisited or chosen path node count");
        final MNode decodedVisitedNode = decodedPath.lastDebugNodesVisited.iterator().next();
        helper.assertTrue(decodedVisitedNode.pos.equals(visitedNode.pos)
          && decodedVisitedNode.parent != null && decodedVisitedNode.parent.pos.equals(visitedNode.parent.pos)
          && decodedVisitedNode.getCost() == visitedNode.getCost()
          && decodedVisitedNode.getHeuristic() == visitedNode.getHeuristic()
          && decodedVisitedNode.getScore() == visitedNode.getScore()
          && decodedVisitedNode.isReachedByWorker(),
          "SyncPathMessage changed the visited node's path metrics or parent state");
        helper.assertTrue(decodedPath.lastDebugNodesNotVisited.iterator().next().pos.equals(unvisitedNode.pos)
          && decodedPath.lastDebugNodesPath.iterator().next().pos.equals(pathNode.pos),
          "SyncPathMessage changed the unvisited node or selected path position");

        // The GameTest runner is a dedicated server, so exercise packet dispatch without loading the client renderer.
        final int syncPathMessageId = findMessageId(channel, SyncPathMessage.class);
        helper.assertTrue(syncPathMessageId > 0, "SyncPathMessage has no inner network id");
        final int pathCommunicationId = 0x4D4355A1;
        final List<Runnable> pathClientWork = new ArrayList<>();
        final FriendlyByteBuf pathEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(pathCommunicationId, 0, true, syncPathMessageId, pathPayload))));
        try
        {
            channel.getRawChannel().handleClient(pathEnvelope, pathClientWork::add);
        }
        finally
        {
            pathEnvelope.release();
        }

        helper.assertTrue(pathClientWork.size() == 1,
          "Completed S2C path-debug message did not enqueue exactly one client handler");
        helper.assertTrue(!channel.hasPendingMessage(pathCommunicationId),
          "Completed S2C path-debug packet was not removed from the cache");
        pathClientWork.remove(0).run();
        helper.assertTrue(pathClientWork.isEmpty(),
          "S2C path-debug client handler did not drain from the executor queue");

        final int syncPathReachedMessageId = findMessageId(channel, SyncPathReachedMessage.class);
        helper.assertTrue(syncPathReachedMessageId > 0, "SyncPathReachedMessage has no inner network id");
        final int reachedCommunicationId = 0x4D4355A2;
        final FriendlyByteBuf reachedEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(reachedCommunicationId, 0, true, syncPathReachedMessageId,
            encode(new SyncPathReachedMessage(Set.of(pathNode.pos)))))));
        try
        {
            channel.getRawChannel().handleClient(reachedEnvelope, pathClientWork::add);
        }
        finally
        {
            reachedEnvelope.release();
        }

        helper.assertTrue(pathClientWork.size() == 1,
          "Completed S2C reached-path message did not enqueue exactly one client handler");
        helper.assertTrue(!channel.hasPendingMessage(reachedCommunicationId),
          "Completed S2C reached-path packet was not removed from the cache");
        pathClientWork.remove(0).run();
        helper.assertTrue(pathClientWork.isEmpty(),
          "S2C reached-path client handler did not drain from the executor queue");

        final int serverUuidId = findMessageId(channel, ServerUUIDMessage.class);
        helper.assertTrue(serverUuidId > 0, "Server UUID message has no inner network id");
        helper.assertTrue(findMessageId(channel, OpenTownHallWindowRequestMessage.class) > 0,
          "Town Hall window request has no inner network id");
        final byte[] townHallRequestPayload = encode(new OpenTownHallWindowRequestMessage(townHall, false));
        final FriendlyByteBuf townHallRequestBuffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(townHallRequestPayload));
        final OpenTownHallWindowRequestMessage decodedTownHallRequest = new OpenTownHallWindowRequestMessage();
        try
        {
            decodedTownHallRequest.fromBytes(townHallRequestBuffer);
        }
        finally
        {
            townHallRequestBuffer.release();
        }
        helper.assertTrue(Arrays.equals(townHallRequestPayload, encode(decodedTownHallRequest)),
          "Town Hall window request did not survive a codec round trip");
        final UUID expected = UUID.fromString("11111111-2222-3333-4444-555555555555");
        final UUID previousServerUuid = IColonyManager.getInstance().getServerUUID();
        final UUID expectedServerUuid = expected.equals(previousServerUuid)
          ? UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
          : expected;
        final FriendlyByteBuf uuidBuffer = new FriendlyByteBuf(Unpooled.buffer());
        PacketUtils.writeUUID(uuidBuffer, expectedServerUuid);
        final byte[] uuidPayload = new byte[uuidBuffer.readableBytes()];
        uuidBuffer.getBytes(uuidBuffer.readerIndex(), uuidPayload);
        uuidBuffer.release();

        final int communicationId = 0x4D435446;
        final byte[] firstChunk = Arrays.copyOfRange(uuidPayload, 0, 7);
        final byte[] secondChunk = Arrays.copyOfRange(uuidPayload, 7, uuidPayload.length);
        final List<Runnable> clientWork = new ArrayList<>();
        final FriendlyByteBuf secondEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(communicationId, 1, false, serverUuidId, secondChunk))));
        try
        {
            channel.getRawChannel().handleClient(secondEnvelope, clientWork::add);
        }
        finally
        {
            secondEnvelope.release();
        }
        // Each envelope must pass the session guard before touching reassembly state.
        helper.assertTrue(clientWork.size() == 1 && !channel.hasPendingMessage(communicationId),
          "A fragment ran before the client accepted its session");
        clientWork.remove(0).run();
        helper.assertTrue(clientWork.isEmpty() && IColonyManager.getInstance().getServerUUID().equals(previousServerUuid),
          "A non-final S2C fragment ran the inner handler");
        helper.assertTrue(channel.hasPendingMessage(communicationId),
          "Out-of-order S2C split chunk was not retained for reassembly");

        final FriendlyByteBuf firstEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(communicationId, 0, true, serverUuidId, firstChunk))));
        try
        {
            channel.getRawChannel().handleClient(firstEnvelope, clientWork::add);
        }
        finally
        {
            firstEnvelope.release();
        }

        helper.assertTrue(clientWork.size() == 1,
          "Completed S2C split message did not enqueue exactly one client-side handler");
        helper.assertTrue(IColonyManager.getInstance().getServerUUID().equals(previousServerUuid),
          "S2C handler ran before the client executor drained its queue");
        helper.assertTrue(channel.hasPendingMessage(communicationId),
          "Fragment state changed before the client accepted the last envelope");
        clientWork.remove(0).run();
        helper.assertTrue(clientWork.isEmpty() && !channel.hasPendingMessage(communicationId),
          "Completed S2C split packet was not removed from the cache");
        helper.assertTrue(IColonyManager.getInstance().getServerUUID().equals(expectedServerUuid),
          "Fabric client receiver did not dispatch the reassembled ServerUUIDMessage");

        // Verify remaining client-targeted routes without executing callbacks that require a live client,
        // renderer, GUI or audio engine. Dedicated-server GameTests can prove scheduling and reassembly only.
        final List<IMessage> clientQueueFixtures = List.of(
          original,
          new OpenCitizenWindowMessage(1, 2, level.dimension()),
          new OpenTownHallWindowMessage(townHall, true, false),
          new OpenSuggestionWindowMessage(Blocks.DIAMOND_BLOCK.defaultBlockState(), townHall, new ItemStack(Items.IRON_INGOT)),
          new OpenPlantationFieldBuildWindowMessage(townHall, "colonial", "fields/plantation",
            Rotation.NONE, Mirror.NONE),
          new SaveStructureNBTMessage(scanNbt, "client-scan.nbt"),
          new ColonyListMessage(List.of(colony)),
          new UpdateChunkCapabilityMessage(townHallChunkCapability, townHall.getX() >> 4, townHall.getZ() >> 4),
          new UpdateChunkRangeCapabilityMessage(level, townHall.getX() >> 4, townHall.getZ() >> 4, 0, true),
          new BlockParticleEffectMessage(townHall, Blocks.OAK_PLANKS.defaultBlockState(), 3),
          new CompostParticleMessage(townHall),
          new ItemParticleEffectMessage(new ItemStack(Items.APPLE, 2), 1.25D, 70.5D, -2.75D,
            -0.25D, 0.5D, 0.75D),
          new LocalizedParticleEffectMessage(new ItemStack(Items.REDSTONE, 2), townHall),
          new StreamParticleEffectMessage(new Vec3(1.25D, 70.5D, -2.75D), new Vec3(3.5D, 72.0D, 4.25D),
            ParticleTypes.HAPPY_VILLAGER, 1, 3),
          new SleepingParticleMessage(1.25D, 70.5D, -2.75D),
          new CircleParticleEffectMessage(new Vec3(1.25D, 70.5D, -2.75D), ParticleTypes.CRIT, 3),
          new VanillaParticleMessage(1.25D, 70.5D, -2.75D, ParticleTypes.HAPPY_VILLAGER),
          new StopMusicMessage(),
          new PlayAudioMessage(SoundEvents.MUSIC_DISC_CAT, SoundSource.MUSIC),
          new PlayMusicAtPosMessage(SoundEvents.MUSIC_DISC_13, townHall, level, 0.625F, 1.25F),
          new PlaySoundForCitizenMessage(123, SoundEvents.MUSIC_DISC_CAT, SoundSource.MUSIC,
            townHall, level, 0.375F, 1.625F, 40, 3));
        int clientQueueCommunicationId = 0x4D435600;
        for (final IMessage message : clientQueueFixtures)
        {
            assertClientBoundDispatchQueued(helper, channel, message, clientQueueCommunicationId++);
        }
        helper.assertTrue(ClientMessageBridge.get() == null, "Dedicated server must not install client hooks");
        helper.succeed();
    }

    private static void assertTownHallMapUpdates(final GameTestHelper helper, final BuildingTownHall hall)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = hall.getID();
        final var view = ColonyView.createFromNetwork(hall.getColony().getID());
        final var inventory = hall.getTileEntity().getInventory();
        final ItemStack local = MapItem.create(level, pos.getX(), pos.getZ(), (byte) 0, true, false);
        final ItemStack adjacent = MapItem.create(level, pos.getX() + 128, pos.getZ(), (byte) 0, true, false);
        final ItemStack scaled = MapItem.create(level, pos.getX(), pos.getZ(), (byte) 1, true, false);
        final ItemStack remote = MapItem.create(level.getServer().getLevel(Level.NETHER), 0, 0, (byte) 0, true, false);
        final var data = MapItem.getSavedData(local, level);
        data.setColor(0, 0, (byte) 12);
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            inventory.setStackInSlot(0, local);
            inventory.setStackInSlot(1, local.copy());
            inventory.setStackInSlot(2, scaled);
            inventory.setStackInSlot(3, remote);
            inventory.setStackInSlot(4, adjacent);
            inventory.setStackInSlot(5, new ItemStack(Items.FILLED_MAP));
            hall.serializeToView(buffer);
            view.handleColonyBuildingViewMessage(pos, buffer);
            final BuildingTownHall.View client = (BuildingTownHall.View) view.getBuilding(pos);
            final var first = client.getMapDataList();
            helper.assertTrue(!buffer.isReadable() && first.size() == 2 && first.get(0).colors[0] == 12
                && first.get(0).centerX + 128 == first.get(1).centerX,
              "Map transfer included duplicates, stale maps, wrong scales or another dimension");

            data.setColor(0, 0, (byte) 16);
            inventory.setStackInSlot(4, ItemStack.EMPTY);
            hall.serializeToView(buffer);
            view.handleColonyBuildingViewMessage(pos, buffer);
            helper.assertTrue(!buffer.isReadable() && client.getMapDataList().size() == 1
                && client.getMapDataList().get(0).colors[0] == 16 && first.size() == 2 && first.get(0).colors[0] == 12,
              "Map updates lost colors or mutated the previously published snapshot");

            inventory.setStackInSlot(0, ItemStack.EMPTY);
            inventory.setStackInSlot(1, ItemStack.EMPTY);
            hall.serializeToView(buffer);
            view.handleColonyBuildingViewMessage(pos, buffer);
            helper.assertTrue(!buffer.isReadable() && client.getMapDataList().isEmpty(), "Removed maps remained visible");
        }
        finally
        {
            buffer.release();
            for (int slot = 0; slot < 6; ++slot) inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientColonyRemovalRunsOnClientExecutor(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C View Removal Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C view-removal fixture colony was not created");

        final int colonyId = colony.getID();
        final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            ColonyView.serializeNetworkData(colony, colonyViewData, false);
            manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, level.dimension());
        }
        finally
        {
            colonyViewData.release();
        }
        helper.assertTrue(manager.getColonyView(colonyId, level.dimension()) != null,
          "S2C view-removal fixture did not install its client-side colony view");

        final NetworkChannel channel = Network.getNetwork();
        final int removeMessageId = findMessageId(channel, ColonyViewRemoveMessage.class);
        helper.assertTrue(removeMessageId > 0, "Colony-view removal message has no inner network id");
        final int communicationId = 0x4D435447;
        final List<Runnable> clientWork = new ArrayList<>();
        final byte[] removePayload = encode(new ColonyViewRemoveMessage(colonyId, level.dimension()));
        final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(communicationId, 0, true, removeMessageId, removePayload))));
        try
        {
            channel.getRawChannel().handleClient(envelope, clientWork::add);
        }
        finally
        {
            envelope.release();
        }

        try
        {
            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C colony-view removal did not enqueue exactly one client handler");
            helper.assertTrue(manager.getColonyView(colonyId, level.dimension()) != null,
              "S2C colony-view removal ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C colony-view removal remained in the split-packet cache");
            clientWork.remove(0).run();
            helper.assertTrue(manager.getColonyView(colonyId, level.dimension()) == null,
              "S2C ColonyViewRemoveMessage did not remove the client colony view");

            final FriendlyByteBuf subscriptionData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, subscriptionData, false);
                final ColonyViewMessage subscriptionMessage = new ColonyViewMessage(
                  colonyId, level.dimension(), subscriptionData);
                subscriptionMessage.setIsNewSubscription(true);
                final int subscriptionMessageId = findMessageId(channel, ColonyViewMessage.class);
                helper.assertTrue(subscriptionMessageId > 0,
                  "Colony-view subscription message has no inner network id");
                final int subscriptionCommunicationId = 0x4D435458;
                final byte[] subscriptionPayload = encode(subscriptionMessage);
                final FriendlyByteBuf subscriptionEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
                  encode(new SplitPacketMessage(subscriptionCommunicationId, 0, true,
                    subscriptionMessageId, subscriptionPayload))));
                try
                {
                    channel.getRawChannel().handleClient(subscriptionEnvelope, clientWork::add);
                }
                finally
                {
                    subscriptionEnvelope.release();
                }
                helper.assertTrue(clientWork.size() == 1,
                  "Completed S2C colony-view subscription did not enqueue exactly one client handler");
                helper.assertTrue(manager.getColonyView(colonyId, level.dimension()) == null,
                  "S2C colony-view subscription ran before the client executor drained its queue");
                helper.assertTrue(!channel.hasPendingMessage(subscriptionCommunicationId),
                  "Completed S2C colony-view subscription remained in the split-packet cache");
                clientWork.clear();
            }
            finally
            {
                subscriptionData.release();
            }
        }
        finally
        {
            manager.removeColonyView(colonyId, level.dimension());
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientBuildingRemovalQueuesClientExecutor(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(),
          "S2C building-removal fixture structure-pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Building Removal Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C building-removal fixture colony was not created");
        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "S2C building-removal fixture Town Hall has no colony block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) blockEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IBuilding townHallBuilding = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(townHallBuilding != null,
          "S2C building-removal fixture did not register its Town Hall");

        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C building-removal fixture did not install its colony view");

            final NetworkChannel channel = Network.getNetwork();
            final int addMessageId = findMessageId(channel, ColonyViewBuildingViewMessage.class);
            helper.assertTrue(addMessageId > 0, "Colony building-view message has no inner network id");
            final int addCommunicationId = 0x4D435449;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] buildingPayload = encode(new ColonyViewBuildingViewMessage(townHallBuilding));
            final FriendlyByteBuf buildingEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(addCommunicationId, 0, true, addMessageId, buildingPayload))));
            try
            {
                channel.getRawChannel().handleClient(buildingEnvelope, clientWork::add);
            }
            finally
            {
                buildingEnvelope.release();
            }
            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C building-view update did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getBuilding(townHall) == null,
              "S2C building-view update ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(addCommunicationId),
              "Completed S2C building-view update remained in the split-packet cache");
            clientWork.remove(0).run();
            helper.assertTrue(colonyView.getBuilding(townHall) != null,
              "S2C ColonyViewBuildingViewMessage did not add the Town Hall view");

            final int messageId = findMessageId(channel, ColonyViewRemoveBuildingMessage.class);
            helper.assertTrue(messageId > 0, "Colony building-removal message has no inner network id");
            final int communicationId = 0x4D43544A;
            final byte[] payload = encode(new ColonyViewRemoveBuildingMessage(colony, townHall));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, payload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C building removal did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getBuilding(townHall) != null,
              "S2C building removal ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C building removal remained in the split-packet cache");

            helper.assertTrue(colonyView.getBuilding(townHall) != null,
              "S2C ColonyViewRemoveBuildingMessage changed server state before client executor dispatch");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientWorkOrderUpdateRunsOnClientExecutor(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(),
          "S2C work-order fixture structure-pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Work Order Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C work-order fixture colony was not created");

        final BlockEntity blockEntity = level.getBlockEntity(townHall);
        helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
          "S2C work-order fixture Town Hall has no colony block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) blockEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "S2C work-order fixture did not register its Town Hall");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C work-order fixture did not install its colony view");
            helper.assertTrue(colonyView.getWorkOrders().isEmpty(),
              "S2C work-order fixture unexpectedly started with client work orders");

            final WorkOrderBuilding workOrder = WorkOrderBuilding.create(WorkOrderType.BUILD, building);
            colony.getWorkManager().addWorkOrder(workOrder, false);
            helper.assertTrue(workOrder.getID() > 0, "S2C work-order fixture did not assign a persistent id");

            final NetworkChannel channel = Network.getNetwork();
            final int messageId = findMessageId(channel, ColonyViewWorkOrderMessage.class);
            helper.assertTrue(messageId > 0, "Colony work-order view message has no inner network id");
            final int communicationId = 0x4D43544B;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] payload = encode(new ColonyViewWorkOrderMessage(colony, List.of(workOrder)));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, payload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C work-order update did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getWorkOrders().isEmpty(),
              "S2C work-order update ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C work-order update remained in the split-packet cache");

            clientWork.remove(0).run();
            final var workOrdersAfterExecution = colonyView.getWorkOrders();
            helper.assertTrue(workOrdersAfterExecution.size() == 1
                && workOrdersAfterExecution.iterator().next().getId() == workOrder.getID(),
              "S2C ColonyViewWorkOrderMessage did not apply the work-order view");

            final int removeMessageId = findMessageId(channel, ColonyViewRemoveWorkOrderMessage.class);
            helper.assertTrue(removeMessageId > 0, "Colony work-order removal message has no inner network id");
            final int removeCommunicationId = 0x4D435555;
            final byte[] removePayload = encode(new ColonyViewRemoveWorkOrderMessage(colony, workOrder.getID()));
            final FriendlyByteBuf removeEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(removeCommunicationId, 0, true, removeMessageId, removePayload))));
            try
            {
                channel.getRawChannel().handleClient(removeEnvelope, clientWork::add);
            }
            finally
            {
                removeEnvelope.release();
            }
            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C work-order removal did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getWorkOrders().size() == 1,
              "S2C work-order removal ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
              "Completed S2C work-order removal remained in the split-packet cache");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientCitizenViewUpdateRunsOnClientExecutor(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(),
          "S2C citizen-view fixture structure-pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Citizen View Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C citizen-view fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "S2C citizen-view fixture Town Hall has no colony block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "S2C citizen-view fixture did not register its Town Hall");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null, "S2C citizen-view fixture did not create a citizen");
        final int citizenId = citizen.getId();
        final String expectedName = citizen.getName();
        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C citizen-view fixture did not install its colony view");
            helper.assertTrue(colonyView.getCitizen(citizenId) == null,
              "S2C citizen-view fixture unexpectedly started with the citizen view");

            final NetworkChannel channel = Network.getNetwork();
            final int messageId = findMessageId(channel, ColonyViewCitizenViewMessage.class);
            helper.assertTrue(messageId > 0, "Colony citizen-view message has no inner network id");
            final int communicationId = 0x4D43544C;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] payload = encode(new ColonyViewCitizenViewMessage(colony, citizen));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, payload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C citizen-view update did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getCitizen(citizenId) == null,
              "S2C citizen-view update ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C citizen-view update remained in the split-packet cache");

            clientWork.remove(0).run();
            final var citizenView = colonyView.getCitizen(citizenId);
            helper.assertTrue(citizenView != null && expectedName.equals(citizenView.getName()),
              "S2C ColonyViewCitizenViewMessage did not apply the citizen name and view");

            final int removeMessageId = findMessageId(channel, ColonyViewRemoveCitizenMessage.class);
            helper.assertTrue(removeMessageId > 0, "Colony citizen removal message has no inner network id");
            final int removeCommunicationId = 0x4D435556;
            final byte[] removePayload = encode(new ColonyViewRemoveCitizenMessage(colony, citizenId));
            final FriendlyByteBuf removeEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(removeCommunicationId, 0, true, removeMessageId, removePayload))));
            try
            {
                channel.getRawChannel().handleClient(removeEnvelope, clientWork::add);
            }
            finally
            {
                removeEnvelope.release();
            }
            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C citizen removal did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getCitizen(citizenId) == citizenView,
              "S2C citizen removal ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
              "Completed S2C citizen removal remained in the split-packet cache");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
            citizen.getEntity().ifPresent(AbstractEntityCitizen::discard);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientVisitorViewUpdateRunsOnClientExecutor(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(),
          "S2C visitor-view fixture structure-pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Visitor View Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C visitor-view fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "S2C visitor-view fixture Town Hall has no colony block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "S2C visitor-view fixture did not register its Town Hall");

        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        IVisitorData visitor = null;
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C visitor-view fixture did not install its colony view");

            visitor = (IVisitorData) colony.getVisitorManager().createAndRegisterCivilianData();
            visitor.setRecruitCosts(new ItemStack(Items.EMERALD, 132));
            final var price = visitor.serializeNBT();
            final var reloadedPrice = VisitorData.loadVisitorFromNBT(colony, price);
            helper.assertTrue(reloadedPrice.getRecruitCost().is(Items.EMERALD) && reloadedPrice.getRecruitCost().getCount() == 132,
              "Large recruitment price was truncated on save");
            price.getCompound("rcost").putByte("Count", (byte) 132);
            final var oldPrice = VisitorData.loadVisitorFromNBT(colony, price);
            helper.assertTrue(oldPrice.getRecruitCost().is(Items.EMERALD) && oldPrice.getRecruitCost().getCount() == 132,
              "An old price with a wrapped byte was lost");
            visitor.setSittingPosition(townHall.above());
            final int visitorId = visitor.getId();
            helper.assertTrue(colonyView.getVisitor(visitorId) == null,
              "S2C visitor-view fixture unexpectedly started with the visitor view");

            final NetworkChannel channel = Network.getNetwork();
            final int messageId = findMessageId(channel, ColonyVisitorViewDataMessage.class);
            helper.assertTrue(messageId > 0, "Colony visitor-view message has no inner network id");
            final int communicationId = 0x4D43544D;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] payload = encode(new ColonyVisitorViewDataMessage(colony, Set.of(visitor), true));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, payload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C visitor-view update did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getVisitor(visitorId) == null,
              "S2C visitor-view update ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C visitor-view update remained in the split-packet cache");

            clientWork.remove(0).run();
            final var visitorView = colonyView.getVisitor(visitorId);
            helper.assertTrue(visitorView instanceof IVisitorViewData
                && visitor.getName().equals(visitorView.getName())
                && ((IVisitorViewData) visitorView).getRecruitCost().is(Items.EMERALD)
                && ((IVisitorViewData) visitorView).getRecruitCost().getCount() == 132,
              "S2C ColonyVisitorViewDataMessage did not apply the visitor name and recruitment cost");

            final int refreshCommunicationId = 0x4D435557;
            final byte[] refreshPayload = encode(new ColonyVisitorViewDataMessage(colony, Set.of(), true));
            final FriendlyByteBuf refreshEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(refreshCommunicationId, 0, true, messageId, refreshPayload))));
            try
            {
                channel.getRawChannel().handleClient(refreshEnvelope, clientWork::add);
            }
            finally
            {
                refreshEnvelope.release();
            }
            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C visitor refresh did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getVisitor(visitorId) == visitorView,
              "S2C visitor refresh ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(refreshCommunicationId),
              "Completed S2C visitor refresh remained in the split-packet cache");
            clientWork.remove(0).run();
            helper.assertTrue(colonyView.getVisitor(visitorId) == null,
              "S2C visitor refresh did not remove visitors absent from the refreshed payload");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
            if (visitor != null)
            {
                colony.getVisitorManager().removeCivilian(visitor);
            }
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientResearchManagerUpdateRunsOnClientExecutor(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Research View Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C research-view fixture colony was not created");

        final ResourceLocation branch = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation researchId = new ResourceLocation(Constants.MOD_ID, "civilian/ambition");
        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C research-view fixture did not install its colony view");
            helper.assertTrue(colonyView.getResearchManager().getResearchTree().getResearch(branch, researchId) == null,
              "S2C research-view fixture unexpectedly started with local research");

            final IGlobalResearch research = IGlobalResearchTree.getInstance().getResearch(branch, researchId);
            helper.assertTrue(research != null
                && research.canResearch(1, colony.getResearchManager().getResearchTree()),
              "S2C research-view fixture entry is unavailable to a fresh colony");
            final Player player = makeNonCreativeResearchPlayer(level, townHall);
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
            colony.getResearchManager().getResearchTree().attemptBeginResearch(player, colony, research);
            final ILocalResearch serverResearch = colony.getResearchManager().getResearchTree().getResearch(branch, researchId);
            helper.assertTrue(serverResearch != null && serverResearch.getState() == ResearchState.IN_PROGRESS,
              "S2C research-view fixture did not create server research state");

            final NetworkChannel channel = Network.getNetwork();
            final int messageId = findMessageId(channel, ColonyViewResearchManagerViewMessage.class);
            helper.assertTrue(messageId > 0, "Colony research-manager message has no inner network id");
            final int communicationId = 0x4D43544E;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] payload = encode(new ColonyViewResearchManagerViewMessage(colony, colony.getResearchManager()));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, payload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C research-manager update did not enqueue exactly one client handler");
            helper.assertTrue(colonyView.getResearchManager().getResearchTree().getResearch(branch, researchId) == null,
              "S2C research-manager update ran before the client executor drained its queue");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C research-manager update remained in the split-packet cache");

            clientWork.remove(0).run();
            final ILocalResearch viewResearch = colonyView.getResearchManager().getResearchTree()
              .getResearch(branch, researchId);
            helper.assertTrue(viewResearch != null
                && viewResearch.getState() == ResearchState.IN_PROGRESS
                && viewResearch.getProgress() == serverResearch.getProgress(),
              "S2C ColonyViewResearchManagerViewMessage did not apply the research state and progress");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void serverToClientFarmFieldUpdateRunsOnClientExecutor(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final IColonyManager manager = IColonyManager.getInstance();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final Colony colony = (Colony) manager.createColony(
          level, townHall, owner, "Fabric S2C Farm Field Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "S2C farm-field fixture colony was not created");

        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        try
        {
            final FriendlyByteBuf colonyViewData = new FriendlyByteBuf(Unpooled.buffer());
            try
            {
                ColonyView.serializeNetworkData(colony, colonyViewData, false);
                manager.handleColonyViewMessage(colonyId, colonyViewData, level, false, dimension);
            }
            finally
            {
                colonyViewData.release();
            }
            final var colonyView = manager.getColonyView(colonyId, dimension);
            helper.assertTrue(colonyView != null, "S2C farm-field fixture did not install its colony view");

            final BlockPos fieldPosition = helper.absolutePos(new BlockPos(9, 1, 9));
            final BlockPos staleFieldPosition = helper.absolutePos(new BlockPos(10, 1, 9));
            final FarmField existingField = FarmField.create(fieldPosition);
            existingField.setSeed(new ItemStack(Items.WHEAT));
            existingField.setFieldStage(FarmField.Stage.HOED);
            existingField.setRadius(Direction.NORTH, 1);
            final FarmField staleField = FarmField.create(staleFieldPosition);
            staleField.setSeed(new ItemStack(Items.POTATO));
            staleField.setFieldStage(FarmField.Stage.HOED);
            staleField.setRadius(Direction.EAST, 2);
            colonyView.handleColonyFieldViewUpdateMessage(Set.of(existingField, staleField));

            final FarmField updatedField = FarmField.create(fieldPosition);
            updatedField.setSeed(new ItemStack(Items.CARROT));
            updatedField.setFieldStage(FarmField.Stage.PLANTED);
            updatedField.setRadius(Direction.NORTH, 4);
            final FarmField addedField = FarmField.create(helper.absolutePos(new BlockPos(11, 1, 9)));
            addedField.setSeed(new ItemStack(Items.BEETROOT_SEEDS));
            addedField.setFieldStage(FarmField.Stage.PLANTED);
            addedField.setRadius(Direction.SOUTH, 3);
            final NetworkChannel channel = Network.getNetwork();
            final int messageId = findMessageId(channel, ColonyViewFieldsUpdateMessage.class);
            helper.assertTrue(messageId > 0, "Colony farm-field update message has no inner network id");
            final int communicationId = 0x4D435448;
            final List<Runnable> clientWork = new ArrayList<>();
            final byte[] fieldPayload = encode(new ColonyViewFieldsUpdateMessage(
              colony, Set.of(updatedField, addedField)));
            final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
              encode(new SplitPacketMessage(communicationId, 0, true, messageId, fieldPayload))));
            try
            {
                channel.getRawChannel().handleClient(envelope, clientWork::add);
            }
            finally
            {
                envelope.release();
            }

            helper.assertTrue(clientWork.size() == 1,
              "Completed S2C farm-field update did not enqueue exactly one client handler");
            final var fieldsBeforeExecution = colonyView.getFields(field -> true);
            helper.assertTrue(fieldsBeforeExecution.size() == 2
                && fieldsBeforeExecution.stream().anyMatch(field -> field instanceof FarmField farmField
                  && farmField.getPosition().equals(fieldPosition)
                  && farmField.getSeed().is(Items.WHEAT)
                  && farmField.getFieldStage() == FarmField.Stage.HOED
                  && farmField.getRadius(Direction.NORTH) == 1)
                && fieldsBeforeExecution.stream().anyMatch(field -> field instanceof FarmField farmField
                  && farmField.getPosition().equals(staleFieldPosition)
                  && farmField.getSeed().is(Items.POTATO)
                  && farmField.getFieldStage() == FarmField.Stage.HOED
                  && farmField.getRadius(Direction.EAST) == 2),
              "S2C farm-field update changed the client view before executor dispatch");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "Completed S2C farm-field update remained in the split-packet cache");

            clientWork.remove(0).run();
            final var fieldsAfterExecution = colonyView.getFields(field -> true);
            helper.assertTrue(fieldsAfterExecution.size() == 2
                && fieldsAfterExecution.stream().anyMatch(field -> field instanceof FarmField farmField
                  && farmField.getPosition().equals(fieldPosition)
                  && farmField.getSeed().is(Items.CARROT)
                  && farmField.getFieldStage() == FarmField.Stage.PLANTED
                  && farmField.getRadius(Direction.NORTH) == 4)
                && fieldsAfterExecution.stream().anyMatch(field -> field instanceof FarmField farmField
                  && farmField.getPosition().equals(addedField.getPosition())
                  && farmField.getSeed().is(Items.BEETROOT_SEEDS)
                  && farmField.getFieldStage() == FarmField.Stage.PLANTED
                  && farmField.getRadius(Direction.SOUTH) == 3)
                && fieldsAfterExecution.stream().noneMatch(field -> field.getPosition().equals(staleFieldPosition)),
              "S2C ColonyViewFieldsUpdateMessage did not update, add and remove fields correctly");
        }
        finally
        {
            manager.removeColonyView(colonyId, dimension);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerEnvelopeReachesColonyHandler(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Envelope Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S fixture colony was not created");
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S fixture has no running server");

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TownHallRenameMessage.class);
        helper.assertTrue(messageId > 0, "Town Hall rename message was not registered");
        final TownHallRenameMessage original = new TownHallRenameMessage(
          colony.getDimension(), colony.getID(), "C2S Routed Colony");
        final int communicationId = 0x43525348;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue("C2S Routed Colony".equals(colony.getName()),
              "C2S envelope did not execute the Town Hall rename handler: " + colony.getName());
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "C2S envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerHutRenameMessageRenamesBuilding(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Hut Rename Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S hut rename fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S hut rename fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding registeredTownHall = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(registeredTownHall != null && colony.hasTownHall(),
          "C2S hut rename fixture Town Hall was not registered");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S hut rename fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, HutRenameMessage.class);
        helper.assertTrue(messageId > 0, "HutRename message was not registered");
        final HutRenameMessage original = new HutRenameMessage(
          colony.getDimension(), colony.getID(), townHall, "C2S Renamed Town Hall");
        final int communicationId = 0x4852544E;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(1, () ->
        {
            final IBuilding renamedTownHall = colony.getBuildingManager().getBuilding(townHall);
            helper.assertTrue(renamedTownHall != null
              && "C2S Renamed Town Hall".equals(renamedTownHall.getCustomName()),
              "HutRename message did not rename the resolved building: "
                + (renamedTownHall == null ? null : renamedTownHall.getCustomName()));
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "HutRename envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerColonyStyleMessagesUpdateStyles(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Style Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S colony-style fixture colony was not created");
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S colony-style fixture has no running server");

        final NetworkChannel channel = Network.getNetwork();
        final int nameStyleId = findMessageId(channel, ColonyNameStyleMessage.class);
        final int structureStyleId = findMessageId(channel, ColonyStructureStyleMessage.class);
        final int textureStyleId = findMessageId(channel, ColonyTextureStyleMessage.class);
        helper.assertTrue(nameStyleId > 0, "ColonyNameStyle message was not registered");
        helper.assertTrue(structureStyleId > 0, "ColonyStructureStyle message was not registered");
        helper.assertTrue(textureStyleId > 0, "ColonyTextureStyle message was not registered");

        final int nameCommunicationId = 0x43534E4D;
        final int structureCommunicationId = 0x4353534D;
        final int textureCommunicationId = 0x4353544D;
        dispatchServerMessage(channel, server, owner, nameStyleId, nameCommunicationId,
          new ColonyNameStyleMessage(colony.getDimension(), colony.getID(), "c2s_name_style"));
        dispatchServerMessage(channel, server, owner, structureStyleId, structureCommunicationId,
          new ColonyStructureStyleMessage(colony.getDimension(), colony.getID(), "c2s_structure_style"));
        dispatchServerMessage(channel, server, owner, textureStyleId, textureCommunicationId,
          new ColonyTextureStyleMessage(colony.getDimension(), colony.getID(), "c2s_texture_style"));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue("c2s_name_style".equals(colony.getNameStyle()),
              "ColonyNameStyle message did not update the colony name style: " + colony.getNameStyle());
            helper.assertTrue("c2s_structure_style".equals(colony.getStructurePack()),
              "ColonyStructureStyle message did not update the structure pack: " + colony.getStructurePack());
            helper.assertTrue("c2s_texture_style".equals(colony.getTextureStyleId()),
              "ColonyTextureStyle message did not update the texture style: " + colony.getTextureStyleId());
            helper.assertTrue(!channel.hasPendingMessage(nameCommunicationId),
              "ColonyNameStyle envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(structureCommunicationId),
              "ColonyStructureStyle envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(textureCommunicationId),
              "ColonyTextureStyle envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerColonyManagementMessagesUpdateAllocationAndFlag(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Colony Management Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S colony-management fixture colony was not created");
        colony.setManualHousing(false);
        colony.setManualHiring(false);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S colony-management fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int housingId = findMessageId(channel, ToggleHousingMessage.class);
        final int jobId = findMessageId(channel, ToggleJobMessage.class);
        final int flagId = findMessageId(channel, ColonyFlagChangeMessage.class);
        helper.assertTrue(housingId > 0, "ToggleHousing message was not registered");
        helper.assertTrue(jobId > 0, "ToggleJob message was not registered");
        helper.assertTrue(flagId > 0, "ColonyFlagChange message was not registered");

        final ListTag patterns = new ListTag();
        final CompoundTag pattern = new CompoundTag();
        pattern.putString("Pattern", "bs");
        pattern.putInt("Color", 1);
        patterns.add(pattern);

        final int housingCommunicationId = 0x43484F55;
        final int jobCommunicationId = 0x43484F4A;
        final int flagCommunicationId = 0x43484F46;
        dispatchServerMessage(channel, server, owner, housingId, housingCommunicationId,
          new ToggleHousingMessage(colony.getDimension(), colony.getID(), true));
        dispatchServerMessage(channel, server, owner, jobId, jobCommunicationId,
          new ToggleJobMessage(colony.getDimension(), colony.getID(), true));
        dispatchServerMessage(channel, server, owner, flagId, flagCommunicationId,
          new ColonyFlagChangeMessage(colony.getDimension(), colony.getID(), patterns));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(colony.isManualHousing(),
              "ToggleHousing message did not enable manual housing allocation");
            helper.assertTrue(colony.isManualHiring(),
              "ToggleJob message did not enable manual hiring allocation");
            helper.assertTrue(colony.getColonyFlag().equals(patterns),
              "ColonyFlagChange message did not preserve the selected banner patterns: "
                + colony.getColonyFlag());
            helper.assertTrue(!channel.hasPendingMessage(housingCommunicationId),
              "ToggleHousing envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(jobCommunicationId),
              "ToggleJob envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(flagCommunicationId),
              "ColonyFlagChange envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void permissionChangePersistsAndSyncsToClientView(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Permission Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S permission fixture colony was not created");

        final IColonyManager manager = IColonyManager.getInstance();
        final int colonyId = colony.getID();
        final var dimension = level.dimension();
        final FriendlyByteBuf initialViewData = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            ColonyView.serializeNetworkData((Colony) colony, initialViewData, false);
            manager.handleColonyViewMessage(colonyId, initialViewData, level, false, dimension);
        }
        finally
        {
            initialViewData.release();
        }
        final var colonyView = manager.getColonyView(colonyId, dimension);
        helper.assertTrue(colonyView != null, "Permission-sync fixture did not install a colony view");
        helper.assertTrue(colonyView.getPermissions().getRanks().isEmpty(),
          "Permission-sync colony view unexpectedly started with rank data");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S permission fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, PermissionsMessage.Permission.class);
        helper.assertTrue(messageId > 0, "Permission message was not registered");

        final var permissions = colony.getPermissions();
        final var targetRank = permissions.getRankNeutral();
        final Action targetAction = Action.ACCESS_HUTS;
        final boolean expectedPermission = !permissions.hasPermission(targetRank, targetAction);
        final int communicationId = 0x5045524D;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new PermissionsMessage.Permission(colony, expectedPermission, targetRank, targetAction));

        helper.runAfterDelay(1, () ->
        {
            try
            {
                helper.assertTrue(permissions.hasPermission(targetRank, targetAction) == expectedPermission,
                  "Permission envelope did not change ACCESS_HUTS for the selected rank");
                helper.assertTrue(!channel.hasPendingMessage(communicationId),
                  "Permission envelope remained in the split-packet cache");

                final int viewMessageId = findMessageId(channel, PermissionsMessage.View.class);
                helper.assertTrue(viewMessageId > 0, "Permissions view message has no inner network id");
                final int viewCommunicationId = 0x50455256;
                final List<Runnable> clientWork = new ArrayList<>();
                final byte[] viewPayload = encode(new PermissionsMessage.View(
                  (Colony) colony, permissions.getRankOwner()));
                final FriendlyByteBuf viewEnvelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
                  encode(new SplitPacketMessage(viewCommunicationId, 0, true, viewMessageId, viewPayload))));
                try
                {
                    channel.getRawChannel().handleClient(viewEnvelope, clientWork::add);
                }
                finally
                {
                    viewEnvelope.release();
                }
                helper.assertTrue(clientWork.size() == 1,
                  "Completed S2C permissions update did not enqueue exactly one client handler");
                helper.assertTrue(colonyView.getPermissions().getRanks().isEmpty(),
                  "S2C permissions update ran before the client executor drained its queue");
                helper.assertTrue(!channel.hasPendingMessage(viewCommunicationId),
                  "Completed S2C permissions update remained in the split-packet cache");
                clientWork.remove(0).run();
                final var clientNeutralRank = colonyView.getPermissions().getRankNeutral();
                helper.assertTrue(clientNeutralRank != null
                    && colonyView.getPermissions().hasPermission(clientNeutralRank, targetAction) == expectedPermission,
                  "S2C PermissionsMessage.View did not apply the updated target-rank permission");

                final Colony reloaded = Colony.loadColony(colony.getColonyTag().copy(), level);
                helper.assertTrue(reloaded != null, "C2S permission colony NBT could not be reloaded");
                helper.assertTrue(reloaded.getPermissions().hasPermission(
                    reloaded.getPermissions().getRankNeutral(), targetAction) == expectedPermission,
                  "C2S permission change did not persist through the colony NBT round-trip");
                helper.succeed();
            }
            finally
            {
                manager.removeColonyView(colonyId, dimension);
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerPermissionManagementMessagesRespectAuthorization(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level, "PermOwner");
        final ServerPlayer outsider = makeNonCreativeServerPlayer(level, "PermOutsider");
        final ServerPlayer invitee = makeNonCreativeServerPlayer(level, "PermInvitee");
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Permission Management Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S permission-management fixture colony was not created");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S permission-management fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int addPlayerId = findMessageId(channel, PermissionsMessage.AddPlayer.class);
        final int addPlayerOrFakePlayerId = findMessageId(channel, PermissionsMessage.AddPlayerOrFakePlayer.class);
        final int addRankId = findMessageId(channel, PermissionsMessage.AddRank.class);
        final int changePlayerRankId = findMessageId(channel, PermissionsMessage.ChangePlayerRank.class);
        final int removePlayerId = findMessageId(channel, PermissionsMessage.RemovePlayer.class);
        final int removeRankId = findMessageId(channel, PermissionsMessage.RemoveRank.class);
        final int editRankTypeId = findMessageId(channel, PermissionsMessage.EditRankType.class);
        final int setSubscriberId = findMessageId(channel, PermissionsMessage.SetSubscriber.class);
        helper.assertTrue(addPlayerId > 0, "AddPlayer message was not registered");
        helper.assertTrue(addPlayerOrFakePlayerId > 0, "AddPlayerOrFakePlayer message was not registered");
        helper.assertTrue(addRankId > 0, "AddRank message was not registered");
        helper.assertTrue(changePlayerRankId > 0, "ChangePlayerRank message was not registered");
        helper.assertTrue(removePlayerId > 0, "RemovePlayer message was not registered");
        helper.assertTrue(removeRankId > 0, "RemoveRank message was not registered");
        helper.assertTrue(editRankTypeId > 0, "EditRankType message was not registered");
        helper.assertTrue(setSubscriberId > 0, "SetSubscriber message was not registered");

        final var permissions = colony.getPermissions();
        helper.assertTrue(permissions.hasPermission(owner, Action.EDIT_PERMISSIONS),
          "Colony owner should be allowed to edit permissions");
        helper.assertTrue(!permissions.hasPermission(outsider, Action.EDIT_PERMISSIONS),
          "Unranked player unexpectedly has permission to edit colony permissions");

        final String deniedRankName = "Unauthorized C2S Rank";
        final int deniedRankCommunicationId = 0x504D1001;
        dispatchServerMessage(channel, server, outsider, addRankId, deniedRankCommunicationId,
          new PermissionsMessage.AddRank(colony, deniedRankName));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(permissions.getRanks().values().stream().noneMatch(rank -> rank.getName().equals(deniedRankName)),
              "Unauthorized AddRank envelope created a colony rank");
            helper.assertTrue(!channel.hasPendingMessage(deniedRankCommunicationId),
              "Denied AddRank envelope remained in the split-packet cache");

            final String rankName = "Automated C2S Rank";
            final int addRankCommunicationId = 0x504D1002;
            dispatchServerMessage(channel, server, owner, addRankId, addRankCommunicationId,
              new PermissionsMessage.AddRank(colony, rankName));

            helper.startSequence().thenExecuteAfter(1, () ->
            {
                final var testRank = permissions.getRanks().values().stream()
                  .filter(rank -> rank.getName().equals(rankName)).findFirst().orElse(null);
                helper.assertTrue(testRank != null, "Authorized AddRank envelope did not create the requested rank");
                helper.assertTrue(!channel.hasPendingMessage(addRankCommunicationId),
                  "AddRank envelope remained in the split-packet cache");

                final UUID fakePlayerId = UUID.randomUUID();
                final int addPlayerCommunicationId = 0x504D1003;
                final int addFakePlayerCommunicationId = 0x504D1004;
                dispatchServerMessage(channel, server, owner, addPlayerId, addPlayerCommunicationId,
                  new PermissionsMessage.AddPlayer(colony, invitee.getGameProfile().getName()));
                dispatchServerMessage(channel, server, owner, addPlayerOrFakePlayerId, addFakePlayerCommunicationId,
                  new PermissionsMessage.AddPlayerOrFakePlayer(colony, "C2S Fake Player", fakePlayerId));

                helper.startSequence().thenExecuteAfter(1, () ->
                {
                    helper.assertTrue(permissions.getPlayers().containsKey(invitee.getUUID()),
                      "Authorized AddPlayer envelope did not add the online player");
                    helper.assertTrue(permissions.getPlayers().containsKey(fakePlayerId),
                      "Authorized AddPlayerOrFakePlayer envelope did not add the fake player");
                    helper.assertTrue(permissions.getRank(invitee).getId() == permissions.getRankNeutral().getId(),
                      "New AddPlayer entry did not start at the neutral rank");
                    helper.assertTrue(!channel.hasPendingMessage(addPlayerCommunicationId),
                      "AddPlayer envelope remained in the split-packet cache");
                    helper.assertTrue(!channel.hasPendingMessage(addFakePlayerCommunicationId),
                      "AddPlayerOrFakePlayer envelope remained in the split-packet cache");

                    final int changeRankCommunicationId = 0x504D1005;
                    dispatchServerMessage(channel, server, owner, changePlayerRankId, changeRankCommunicationId,
                      new PermissionsMessage.ChangePlayerRank(colony, invitee.getUUID(), testRank));

                    helper.startSequence().thenExecuteAfter(1, () ->
                    {
                        helper.assertTrue(permissions.getRank(invitee).getId() == testRank.getId(),
                          "ChangePlayerRank envelope did not assign the requested rank");
                        helper.assertTrue(!channel.hasPendingMessage(changeRankCommunicationId),
                          "ChangePlayerRank envelope remained in the split-packet cache");

                        final boolean subscriber = !testRank.isSubscriber();
                        final int setSubscriberCommunicationId = 0x504D1006;
                        final int editRankTypeCommunicationId = 0x504D1007;
                        dispatchServerMessage(channel, server, owner, setSubscriberId, setSubscriberCommunicationId,
                          new PermissionsMessage.SetSubscriber(colony, testRank, subscriber));
                        dispatchServerMessage(channel, server, owner, editRankTypeId, editRankTypeCommunicationId,
                          new PermissionsMessage.EditRankType(colony, testRank, 1));

                        helper.startSequence().thenExecuteAfter(1, () ->
                        {
                            helper.assertTrue(testRank.isSubscriber() == subscriber,
                              "SetSubscriber envelope did not update the rank subscription state");
                            helper.assertTrue(testRank.isHostile() && !testRank.isColonyManager(),
                              "EditRankType envelope did not convert the rank to hostile");
                            helper.assertTrue(!channel.hasPendingMessage(setSubscriberCommunicationId),
                              "SetSubscriber envelope remained in the split-packet cache");
                            helper.assertTrue(!channel.hasPendingMessage(editRankTypeCommunicationId),
                              "EditRankType envelope remained in the split-packet cache");

                            final Colony reloaded = Colony.loadColony(colony.getColonyTag().copy(), level);
                            helper.assertTrue(reloaded != null, "Permission-management colony NBT could not be reloaded");
                            final var reloadedPermissions = reloaded.getPermissions();
                            final var reloadedRank = reloadedPermissions.getRanks().values().stream()
                              .filter(rank -> rank.getName().equals(rankName)).findFirst().orElse(null);
                            helper.assertTrue(reloadedRank != null && reloadedRank.isSubscriber() == subscriber
                                && reloadedRank.isHostile() && !reloadedRank.isColonyManager(),
                              "Rank name, subscriber or type did not persist through colony NBT");
                            helper.assertTrue(reloadedPermissions.getPlayers().containsKey(invitee.getUUID())
                                && reloadedPermissions.getRank(invitee.getUUID()).getId() == testRank.getId()
                                && reloadedPermissions.getPlayers().containsKey(fakePlayerId),
                              "Permission-managed player entries did not persist through colony NBT");

                            final int removeInviteeCommunicationId = 0x504D1008;
                            final int removeFakePlayerCommunicationId = 0x504D1009;
                            dispatchServerMessage(channel, server, owner, removePlayerId, removeInviteeCommunicationId,
                              new PermissionsMessage.RemovePlayer(colony, invitee.getUUID()));
                            dispatchServerMessage(channel, server, owner, removePlayerId, removeFakePlayerCommunicationId,
                              new PermissionsMessage.RemovePlayer(colony, fakePlayerId));

                            helper.startSequence().thenExecuteAfter(1, () ->
                            {
                                helper.assertTrue(!permissions.getPlayers().containsKey(invitee.getUUID()),
                                  "RemovePlayer envelope did not remove the hostile-ranked online player");
                                helper.assertTrue(!permissions.getPlayers().containsKey(fakePlayerId),
                                  "RemovePlayer envelope did not remove the neutral fake player");
                                helper.assertTrue(!channel.hasPendingMessage(removeInviteeCommunicationId),
                                  "RemovePlayer envelope for the online player remained in the split-packet cache");
                                helper.assertTrue(!channel.hasPendingMessage(removeFakePlayerCommunicationId),
                                  "RemovePlayer envelope for the fake player remained in the split-packet cache");

                                final int removeRankCommunicationId = 0x504D1010;
                                dispatchServerMessage(channel, server, owner, removeRankId, removeRankCommunicationId,
                                  new PermissionsMessage.RemoveRank(colony, testRank));

                                helper.startSequence().thenExecuteAfter(1, () ->
                                {
                                    helper.assertTrue(!permissions.getRanks().containsKey(testRank.getId()),
                                      "RemoveRank envelope did not remove the non-initial rank");
                                    helper.assertTrue(!channel.hasPendingMessage(removeRankCommunicationId),
                                      "RemoveRank envelope remained in the split-packet cache");
                                    helper.succeed();
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerColonyControlMessagesUpdateColorHelpAndSpies(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().add(new ItemStack(Items.GOLD_INGOT, 5));
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Colony Control Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S colony-control fixture colony was not created");
        final boolean initialPrintProgress = colony.getProgressManager().isPrintingProgress();
        final ChatFormatting targetColor = ChatFormatting.AQUA;

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S colony-control fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int helpId = findMessageId(channel, ToggleHelpMessage.class);
        final int colorId = findMessageId(channel, TeamColonyColorChangeMessage.class);
        final int spiesId = findMessageId(channel, HireSpiesMessage.class);
        helper.assertTrue(helpId > 0, "ToggleHelp message was not registered");
        helper.assertTrue(colorId > 0, "TeamColonyColorChange message was not registered");
        helper.assertTrue(spiesId > 0, "HireSpies message was not registered");

        final int helpCommunicationId = 0x434F4C48;
        final int colorCommunicationId = 0x434F4C43;
        final int spiesCommunicationId = 0x434F4C53;
        dispatchServerMessage(channel, server, owner, helpId, helpCommunicationId,
          new ToggleHelpMessage(colony.getDimension(), colony.getID()));
        dispatchServerMessage(channel, server, owner, colorId, colorCommunicationId,
          new TeamColonyColorChangeMessage(colony.getDimension(), colony.getID(), targetColor.ordinal()));
        dispatchServerMessage(channel, server, owner, spiesId, spiesCommunicationId,
          new HireSpiesMessage(colony.getDimension(), colony.getID()));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(colony.getProgressManager().isPrintingProgress() != initialPrintProgress,
              "ToggleHelp message did not toggle colony progress notifications");
            helper.assertTrue(colony.getTeamColonyColor() == targetColor,
              "TeamColonyColorChange message did not update the colony team color");
            helper.assertTrue(colony.getRaiderManager().areSpiesEnabled(),
              "HireSpies message did not enable colony spies");
            helper.assertTrue(owner.getInventory().countItem(Items.GOLD_INGOT) == 0,
              "HireSpies message did not consume the gold cost");
            helper.assertTrue(!channel.hasPendingMessage(helpCommunicationId),
              "ToggleHelp envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(colorCommunicationId),
              "TeamColonyColorChange envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(spiesCommunicationId),
              "HireSpies envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerChangeFreeToInteractMessageUpdatesPermissions(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos freePosition = helper.absolutePos(new BlockPos(7, 1, 7));
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        helper.assertTrue(!owner.isCreative(), "C2S free-interaction fixture owner remained creative");
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Free Interaction Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S free-interaction fixture colony was not created");
        helper.assertTrue(colony instanceof Colony, "C2S free-interaction fixture used an unexpected colony implementation");
        final Colony colonyData = (Colony) colony;

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S free-interaction fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ChangeFreeToInteractBlockMessage.class);
        helper.assertTrue(messageId > 0, "ChangeFreeToInteractBlock message was not registered");
        final int addBlockCommunicationId = 0x46524942;
        final int addPositionCommunicationId = 0x46524950;
        dispatchServerMessage(channel, server, owner, messageId, addBlockCommunicationId,
          new ChangeFreeToInteractBlockMessage(colony.getDimension(), colony.getID(),
            Blocks.CHEST, ChangeFreeToInteractBlockMessage.MessageType.ADD_BLOCK));
        dispatchServerMessage(channel, server, owner, messageId, addPositionCommunicationId,
          new ChangeFreeToInteractBlockMessage(colony.getDimension(), colony.getID(),
            freePosition, ChangeFreeToInteractBlockMessage.MessageType.ADD_BLOCK));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(colonyData.getFreeBlocks().contains(Blocks.CHEST),
              "ChangeFreeToInteractBlock message did not add the free block");
            helper.assertTrue(colonyData.getFreePositions().contains(freePosition),
              "ChangeFreeToInteractBlock message did not add the free position");
            helper.assertTrue(!channel.hasPendingMessage(addBlockCommunicationId),
              "ChangeFreeToInteractBlock block-add envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(addPositionCommunicationId),
              "ChangeFreeToInteractBlock position-add envelope remained in the split-packet cache");
            final int removeBlockCommunicationId = 0x46524952;
            final int removePositionCommunicationId = 0x46524953;
            dispatchServerMessage(channel, server, owner, messageId, removeBlockCommunicationId,
              new ChangeFreeToInteractBlockMessage(colony.getDimension(), colony.getID(),
                Blocks.CHEST, ChangeFreeToInteractBlockMessage.MessageType.REMOVE_BLOCK));
            dispatchServerMessage(channel, server, owner, messageId, removePositionCommunicationId,
              new ChangeFreeToInteractBlockMessage(colony.getDimension(), colony.getID(),
                freePosition, ChangeFreeToInteractBlockMessage.MessageType.REMOVE_BLOCK));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!colonyData.getFreeBlocks().contains(Blocks.CHEST),
                  "ChangeFreeToInteractBlock message did not remove the free block");
                helper.assertTrue(!colonyData.getFreePositions().contains(freePosition),
                  "ChangeFreeToInteractBlock message did not remove the free position");
                helper.assertTrue(!channel.hasPendingMessage(removeBlockCommunicationId),
                  "ChangeFreeToInteractBlock block-remove envelope remained in the split-packet cache");
                helper.assertTrue(!channel.hasPendingMessage(removePositionCommunicationId),
                  "ChangeFreeToInteractBlock position-remove envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerChangeDeliveryPriorityMessageUpdatesBuilder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Delivery Priority Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S delivery-priority fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S delivery-priority fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S delivery-priority fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S delivery-priority fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding builder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(builder instanceof BuildingBuilder,
          "C2S delivery-priority fixture registered the wrong building: " + builder);
        helper.assertTrue(builder.hasModule(WorkerBuildingModule.class),
          "C2S delivery-priority fixture Builder has no worker module");
        final int initialPriority = builder.getPickUpPriority();

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S delivery-priority fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ChangeDeliveryPriorityMessage.class);
        helper.assertTrue(messageId > 0, "ChangeDeliveryPriority message was not registered");
        final int increaseCommunicationId = 0x43504455;
        final int decreaseCommunicationId = 0x43504444;
        dispatchServerMessage(channel, server, owner, messageId, increaseCommunicationId,
          new ChangeDeliveryPriorityMessage(colony.getDimension(), colony.getID(), builderPos, true));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(builder.getPickUpPriority() == initialPriority + 1,
              "ChangeDeliveryPriority message did not increase the Builder priority: "
                + builder.getPickUpPriority());
            helper.assertTrue(!channel.hasPendingMessage(increaseCommunicationId),
              "ChangeDeliveryPriority increase envelope remained in the split-packet cache");
            dispatchServerMessage(channel, server, owner, messageId, decreaseCommunicationId,
              new ChangeDeliveryPriorityMessage(colony.getDimension(), colony.getID(), builderPos, false));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(builder.getPickUpPriority() == initialPriority,
                  "ChangeDeliveryPriority message did not decrease the Builder priority: "
                    + builder.getPickUpPriority());
                helper.assertTrue(!channel.hasPendingMessage(decreaseCommunicationId),
                  "ChangeDeliveryPriority decrease envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTransferItemsRequestMovesItemsToBuilder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        helper.assertTrue(!owner.isCreative(), "C2S transfer-items fixture owner remained creative");
        owner.getInventory().clearContent();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Transfer Items Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S transfer-items fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S transfer-items fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S transfer-items fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S transfer-items fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding builder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(builder instanceof BuildingBuilder,
          "C2S transfer-items fixture registered the wrong building: " + builder);
        helper.assertTrue(builderHut.getInventory().getSlots() > 0,
          "C2S transfer-items fixture Builder has no inventory slots");

        final int quantity = 8;
        final ItemStack transferStack = new ItemStack(Items.COBBLESTONE, quantity);
        helper.assertTrue(owner.getInventory().add(transferStack.copy()),
          "C2S transfer-items fixture could not seed the owner inventory");
        helper.assertTrue(owner.getInventory().countItem(Items.COBBLESTONE) == quantity,
          "C2S transfer-items fixture did not seed the requested item quantity");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S transfer-items fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TransferItemsRequestMessage.class);
        helper.assertTrue(messageId > 0, "TransferItemsRequest message was not registered");
        final int communicationId = 0x54495251;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new TransferItemsRequestMessage(colony.getDimension(), colony.getID(), builderPos,
            transferStack, quantity, false));

        helper.runAfterDelay(1, () ->
        {
            int storedCount = 0;
            for (int slot = 0; slot < builderHut.getInventory().getSlots(); slot++)
            {
                final ItemStack storedStack = builderHut.getInventory().getStackInSlot(slot);
                if (storedStack.is(Items.COBBLESTONE))
                {
                    storedCount += storedStack.getCount();
                }
            }
            helper.assertTrue(storedCount == quantity,
              "TransferItemsRequest message did not move the requested items into the Builder inventory: "
                + storedCount);
            helper.assertTrue(owner.getInventory().countItem(Items.COBBLESTONE) == 0,
              "TransferItemsRequest message did not remove the transferred items from the owner");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "TransferItemsRequest envelope remained in the split-packet cache");

            final var inventory = builderHut.getInventory();
            for (int slot = 1; slot < inventory.getSlots(); ++slot)
            {
                inventory.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
            }
            inventory.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 62));
            owner.getInventory().add(transferStack.copy());
            dispatchServerMessage(channel, server, owner, messageId, communicationId + 1,
              new TransferItemsRequestMessage(colony.getDimension(), colony.getID(), builderPos, transferStack, quantity, false));
            helper.runAfterDelay(1, () -> {
                helper.assertTrue(inventory.getStackInSlot(0).getCount() == 64 && owner.getInventory().countItem(Items.COBBLESTONE) == quantity - 2,
                  "Partial builder transfer lost or duplicated the remainder");
                dispatchServerMessage(channel, server, owner, messageId, communicationId + 2,
                  new TransferItemsRequestMessage(colony.getDimension(), colony.getID(), builderPos, transferStack, Integer.MAX_VALUE, false));
                helper.runAfterDelay(1, () -> {
                    helper.assertTrue(inventory.getStackInSlot(0).getCount() == 64 && owner.getInventory().countItem(Items.COBBLESTONE) == quantity - 2,
                      "Full builder transfer did not preserve both inventories");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerMinimumStockMessagesUpdateBuilderModule(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Minimum Stock Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S minimum-stock fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S minimum-stock fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S minimum-stock fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S minimum-stock fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding builder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(builder instanceof BuildingBuilder,
          "C2S minimum-stock fixture registered the wrong building: " + builder);
        final IMinimumStockModule stockModule = builder.getModule(BuildingModules.MIN_STOCK);
        helper.assertTrue(stockModule != null,
          "C2S minimum-stock fixture Builder did not register the minimum-stock module");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S minimum-stock fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int addMessageId = findMessageId(channel, AddMinimumStockToBuildingModuleMessage.class);
        final int removeMessageId = findMessageId(channel, RemoveMinimumStockFromBuildingModuleMessage.class);
        helper.assertTrue(addMessageId > 0, "AddMinimumStock message was not registered");
        helper.assertTrue(removeMessageId > 0, "RemoveMinimumStock message was not registered");
        final ItemStack stockStack = new ItemStack(Items.OAK_PLANKS, 1);
        final int addCommunicationId = 0x4D535441;
        dispatchServerMessage(channel, server, owner, addMessageId, addCommunicationId,
          new AddMinimumStockToBuildingModuleMessage(colony.getDimension(), colony.getID(), builderPos,
            stockStack, 3));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(stockModule.isStocked(stockStack),
              "AddMinimumStock message did not register the Builder minimum-stock item");
            helper.assertTrue(!channel.hasPendingMessage(addCommunicationId),
              "AddMinimumStock envelope remained in the split-packet cache");
            final int removeCommunicationId = 0x4D535452;
            dispatchServerMessage(channel, server, owner, removeMessageId, removeCommunicationId,
              new RemoveMinimumStockFromBuildingModuleMessage(colony.getDimension(), colony.getID(), builderPos,
                stockStack, BuildingModules.MIN_STOCK.getRuntimeID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!stockModule.isStocked(stockStack),
                  "RemoveMinimumStock message did not remove the Builder minimum-stock item");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "RemoveMinimumStock envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerWorkOrderChangeMessageUpdatesAndRemovesOrder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Work Order Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S work-order fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S work-order fixture did not create a Town Hall block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "C2S work-order fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);
        final WorkOrderBuilding order = WorkOrderBuilding.create(WorkOrderType.BUILD, building);
        colony.getWorkManager().addWorkOrder(order, false);
        helper.assertTrue(order.getID() > 0, "C2S work-order fixture did not assign an order id");
        helper.assertTrue(colony.getWorkManager().getWorkOrder(order.getID()) == order,
          "C2S work-order fixture did not register the order");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S work-order fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, WorkOrderChangeMessage.class);
        helper.assertTrue(messageId > 0, "WorkOrderChange message was not registered");
        final int priorityCommunicationId = 0x574F5050;
        dispatchServerMessage(channel, server, owner, messageId, priorityCommunicationId,
          new WorkOrderChangeMessage(colony.getDimension(), colony.getID(), order.getID(), false, 7));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(colony.getWorkManager().getWorkOrder(order.getID()) == order,
              "WorkOrderChange priority update removed the work order");
            helper.assertTrue(order.getPriority() == 7,
              "WorkOrderChange message did not update the work-order priority");
            helper.assertTrue(!channel.hasPendingMessage(priorityCommunicationId),
              "WorkOrderChange priority envelope remained in the split-packet cache");
            final int removeCommunicationId = 0x574F524D;
            dispatchServerMessage(channel, server, owner, messageId, removeCommunicationId,
              new WorkOrderChangeMessage(colony.getDimension(), colony.getID(), order.getID(), true, 0));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(colony.getWorkManager().getWorkOrder(order.getID()) == null,
                  "WorkOrderChange remove message did not remove the work order");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "WorkOrderChange remove envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerBuildingSetStyleMessageUpdatesDeconstructedBuilding(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Building Style Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S building-style fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S building-style fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "C2S building-style fixture Town Hall was not registered");
        building.setDeconstructed();

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S building-style fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, BuildingSetStyleMessage.class);
        helper.assertTrue(messageId > 0, "BuildingSetStyle message was not registered");
        final int communicationId = 0x42535459;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new BuildingSetStyleMessage(colony.getDimension(), colony.getID(), townHall, "Urban Savanna"));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue("Urban Savanna".equals(building.getStructurePack()),
              "BuildingSetStyle message did not update the deconstructed building style: "
                + building.getStructurePack());
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "BuildingSetStyle envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerFarmFieldMessagesConfigureField(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeField = new BlockPos(12, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Farm Field Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S farm-field fixture colony was not created");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);
        helper.assertTrue(colony.isCoordInColony(level, fieldPos), "Scarecrow must be in a claimed chunk");
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S farm-field fixture has no running server");

        final NetworkChannel channel = Network.getNetwork();
        final int registrationId = findMessageId(channel, FarmFieldRegistrationMessage.class);
        final int seedId = findMessageId(channel, FarmFieldUpdateSeedMessage.class);
        final int resizeId = findMessageId(channel, FarmFieldPlotResizeMessage.class);
        helper.assertTrue(registrationId > 0, "FarmFieldRegistration message was not registered");
        helper.assertTrue(seedId > 0, "FarmFieldUpdateSeed message was not registered");
        helper.assertTrue(resizeId > 0, "FarmFieldPlotResize message was not registered");

        final int registrationCommunicationId = 0x46465247;
        final int seedCommunicationId = 0x46465344;
        final int resizeCommunicationId = 0x4646525A;
        dispatchServerMessage(channel, server, owner, registrationId, registrationCommunicationId,
          new FarmFieldRegistrationMessage(colony.getDimension(), colony.getID(), fieldPos));
        dispatchServerMessage(channel, server, owner, seedId, seedCommunicationId,
          new FarmFieldUpdateSeedMessage(colony.getDimension(), colony.getID(), new ItemStack(Items.CARROT), fieldPos));
        dispatchServerMessage(channel, server, owner, resizeId, resizeCommunicationId,
          new FarmFieldPlotResizeMessage(colony.getDimension(), colony.getID(), 3, Direction.EAST, fieldPos));

        helper.runAfterDelay(1, () ->
        {
            final FarmField field = colony.getBuildingManager().getField(candidate -> candidate.getPosition().equals(fieldPos))
              .map(candidate -> (FarmField) candidate)
              .orElse(null);
            helper.assertTrue(field != null, "FarmFieldRegistration message did not create the field");
            helper.assertTrue(field.getSeed().is(Items.CARROT),
              "FarmFieldUpdateSeed message did not update the seed: " + field.getSeed());
            helper.assertTrue(field.getRadius(Direction.EAST) == 3,
              "FarmFieldPlotResize message did not update the east radius: " + field.getRadius(Direction.EAST));
            helper.assertTrue(!channel.hasPendingMessage(registrationCommunicationId),
              "FarmFieldRegistration envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(seedCommunicationId),
              "FarmFieldUpdateSeed envelope remained in the split-packet cache");
            helper.assertTrue(!channel.hasPendingMessage(resizeCommunicationId),
              "FarmFieldPlotResize envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerFarmerFieldMessagesControlAssignment(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(10, 1, 2);
        final BlockPos relativeField = new BlockPos(15, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        for (int x = 0; x <= 18; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);
        helper.setBlock(relativeField, ModBlocks.blockScarecrow);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Farmer Fields Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S farmer-fields fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S farmer-fields fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "C2S farmer-fields fixture did not create a Farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding farmerBuilding = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(farmerBuilding instanceof BuildingFarmer,
          "C2S farmer-fields fixture registered the wrong building: " + farmerBuilding);
        final BuildingFarmer farmer = (BuildingFarmer) farmerBuilding;
        helper.assertTrue(farmer.getBuildingLevel() >= 1,
          "C2S farmer-fields fixture did not resolve its level-one blueprint");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final FarmField field = FarmField.create(fieldPos);
        field.setSeed(new ItemStack(Items.WHEAT_SEEDS));
        helper.assertTrue(field.isValidPlacement(colony),
          "C2S farmer-fields fixture field does not have a valid scarecrow placement");
        helper.assertTrue(colony.getBuildingManager().addField(field),
          "C2S farmer-fields fixture field was not registered in the colony");
        final BuildingFarmer.FarmerFieldsModule fields = farmer.getFirstModuleOccurance(
          BuildingFarmer.FarmerFieldsModule.class);
        helper.assertTrue(fields != null, "C2S farmer-fields fixture did not register its fields module");
        final int moduleId = BuildingModules.FARMER_FIELDS.getRuntimeID();
        helper.assertTrue(farmer.getModule(moduleId) == fields,
          "C2S farmer-fields fixture runtime module id did not resolve its fields module");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S farmer-fields fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int modeId = findMessageId(channel, AssignmentModeMessage.class);
        final int assignId = findMessageId(channel, AssignFieldMessage.class);
        helper.assertTrue(modeId > 0, "AssignmentMode message was not registered");
        helper.assertTrue(assignId > 0, "AssignField message was not registered");

        final int modeCommunicationId = 0x46414D4D;
        final int assignCommunicationId = 0x46415347;
        final int freeCommunicationId = 0x46414652;
        dispatchServerMessage(channel, server, owner, modeId, modeCommunicationId,
          new AssignmentModeMessage(colony.getDimension(), colony.getID(), farmerPos, true, moduleId));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(fields.assignManually(),
              "AssignmentMode message did not enable manual Farmer field assignment");
            helper.assertTrue(!channel.hasPendingMessage(modeCommunicationId),
              "AssignmentMode envelope remained in the split-packet cache");
            dispatchServerMessage(channel, server, owner, assignId, assignCommunicationId,
              new AssignFieldMessage(colony.getDimension(), colony.getID(), farmerPos, field, true, moduleId));

            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(fields.getOwnedFields().contains(field),
                  "AssignField message did not assign the FarmField to the Farmer");
                helper.assertTrue(farmer.getID().equals(field.getBuildingId()),
                  "AssignField message stored the wrong Farmer owner: " + field.getBuildingId());
                helper.assertTrue(!channel.hasPendingMessage(assignCommunicationId),
                  "AssignField envelope remained in the split-packet cache");
                dispatchServerMessage(channel, server, owner, assignId, freeCommunicationId,
                  new AssignFieldMessage(colony.getDimension(), colony.getID(), farmerPos, field, false, moduleId));

                helper.startSequence().thenExecuteAfter(1, () ->
                {
                    helper.assertTrue(fields.getOwnedFields().isEmpty() && !field.isTaken(),
                      "AssignField message did not free the FarmField");
                    helper.assertTrue(!channel.hasPendingMessage(freeCommunicationId),
                      "AssignField free envelope remained in the split-packet cache");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTriggerSettingMessageUpdatesFarmer(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Farmer Settings Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S farmer-settings fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S farmer-settings fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        colony.getBuildingManager().addNewBuilding(townHallHut, level);

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "C2S farmer-settings fixture did not create a Farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "C2S farmer-settings fixture registered the wrong building: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        helper.assertTrue(farmer.requestFertilizer(),
          "C2S farmer-settings fixture did not start with fertilizer requests enabled");
        final int settingsModuleId = BuildingModules.FARMER_SETTINGS.getRuntimeID();
        helper.assertTrue(farmer.getModule(settingsModuleId) != null,
          "C2S farmer-settings fixture runtime module id did not resolve its settings module");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S farmer-settings fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TriggerSettingMessage.class);
        helper.assertTrue(messageId > 0, "TriggerSetting message was not registered");
        final int communicationId = 0x46525447;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new TriggerSettingMessage(colony.getDimension(), colony.getID(), farmerPos,
            BuildingFarmer.FERTILIZE, new BoolSetting(false), settingsModuleId));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(!farmer.requestFertilizer(),
              "TriggerSetting message did not disable Farmer fertilizer requests");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "TriggerSetting envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerReactivateBuildingMessageRestoresDeactivatedHut(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Reactivate Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S reactivate fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S reactivate fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S reactivate fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S reactivate fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final Map<BlockPos, java.util.List<String>> tags = new java.util.HashMap<>();
        tags.put(BlockPos.ZERO, new java.util.ArrayList<>(java.util.List.of(Constants.DEFAULT_STYLE, "deactivated")));
        builderHut.setPositionedTags(tags);
        helper.assertTrue(colony.getBuildingManager().getBuilding(builderPos) == null,
          "C2S reactivate fixture hut was unexpectedly registered before the message");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S reactivate fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ReactivateBuildingMessage.class);
        helper.assertTrue(messageId > 0, "ReactivateBuilding message was not registered");
        final int communicationId = 0x52454143;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new ReactivateBuildingMessage(builderPos));

        helper.runAfterDelay(160, () ->
        {
            final IBuilding restored = colony.getBuildingManager().getBuilding(builderPos);
            helper.assertTrue(restored instanceof BuildingBuilder,
              "ReactivateBuilding message did not register the Builder: " + restored);
            helper.assertTrue(!builderHut.getPositionedTags().getOrDefault(BlockPos.ZERO, java.util.List.of())
                .contains("deactivated"),
              "ReactivateBuilding message left the hut marked as deactivated");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "ReactivateBuilding envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerAssignFilterableEntityMessageUpdatesGuardList(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeGuardTower = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos guardTowerPos = helper.absolutePos(relativeGuardTower);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeGuardTower, ModBlocks.blockHutGuardTower);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Guard Entity Filter Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S guard-entity-filter fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S guard-entity-filter fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S guard-entity-filter fixture Town Hall was not registered");

        final BlockEntity guardTowerEntity = level.getBlockEntity(guardTowerPos);
        helper.assertTrue(guardTowerEntity instanceof TileEntityColonyBuilding,
          "C2S guard-entity-filter fixture did not create a guard-tower block entity");
        final TileEntityColonyBuilding guardTowerHut = (TileEntityColonyBuilding) guardTowerEntity;
        guardTowerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        guardTowerHut.setBlueprintPath("military/guardtower1.blueprint");
        guardTowerHut.setSchematicName("guardtower1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(guardTowerHut, level);
        helper.assertTrue(registered instanceof BuildingGuardTower,
          "C2S guard-entity-filter fixture registered the wrong building: " + registered);
        final EntityListModule entityList = registered.getModule(BuildingModules.GUARD_ENTITY_LIST);
        helper.assertTrue(entityList != null,
          "C2S guard-entity-filter fixture did not register the guard entity list module");
        final ResourceLocation entity = new ResourceLocation("minecraft", "zombie");
        helper.assertTrue(!entityList.isEntityInList(entity),
          "C2S guard-entity-filter fixture entity list was not initially empty");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S guard-entity-filter fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, AssignFilterableEntityMessage.class);
        helper.assertTrue(messageId > 0, "AssignFilterableEntity message was not registered");
        final int assignCommunicationId = 0x45464C41;
        dispatchServerMessage(channel, server, owner, messageId, assignCommunicationId,
          new AssignFilterableEntityMessage(colony.getDimension(), colony.getID(), guardTowerPos,
            BuildingModules.GUARD_ENTITY_LIST.getRuntimeID(), entity, true));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(entityList.isEntityInList(entity),
              "AssignFilterableEntity message did not add the guard entity filter");
            helper.assertTrue(!channel.hasPendingMessage(assignCommunicationId),
              "AssignFilterableEntity add envelope remained in the split-packet cache");
            final int removeCommunicationId = 0x45464C52;
            dispatchServerMessage(channel, server, owner, messageId, removeCommunicationId,
              new AssignFilterableEntityMessage(colony.getDimension(), colony.getID(), guardTowerPos,
                BuildingModules.GUARD_ENTITY_LIST.getRuntimeID(), entity, false));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!entityList.isEntityInList(entity),
                  "AssignFilterableEntity message did not remove the guard entity filter");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "AssignFilterableEntity remove envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerFilterableItemMessagesUpdateSmelteryOreList(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeSmeltery = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos smelteryPos = helper.absolutePos(relativeSmeltery);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeSmeltery, ModBlocks.blockHutSmeltery);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Item Filter Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S item-filter fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S item-filter fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S item-filter fixture Town Hall was not registered");

        final BlockEntity smelteryEntity = level.getBlockEntity(smelteryPos);
        helper.assertTrue(smelteryEntity instanceof TileEntityColonyBuilding,
          "C2S item-filter fixture did not create a Smeltery block entity");
        final TileEntityColonyBuilding smelteryHut = (TileEntityColonyBuilding) smelteryEntity;
        smelteryHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        smelteryHut.setBlueprintPath("craftsmanship/metallurgy/smeltery1.blueprint");
        smelteryHut.setSchematicName("smeltery1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(smelteryHut, level);
        helper.assertTrue(registered != null, "C2S item-filter fixture Smeltery was not registered");
        final ItemListModule oreList = registered.getModule(BuildingModules.ITEMLIST_ORE);
        helper.assertTrue(oreList != null, "C2S item-filter fixture did not register the ore list module");
        final ItemStorage ore = new ItemStorage(new ItemStack(Items.IRON_ORE));
        helper.assertTrue(!oreList.isItemInList(ore), "C2S item-filter fixture ore list was not initially empty");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S item-filter fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int assignMessageId = findMessageId(channel, AssignFilterableItemMessage.class);
        final int resetMessageId = findMessageId(channel, ResetFilterableItemMessage.class);
        helper.assertTrue(assignMessageId > 0, "AssignFilterableItem message was not registered");
        helper.assertTrue(resetMessageId > 0, "ResetFilterableItem message was not registered");

        final int addCommunicationId = 0x49464C41;
        dispatchServerMessage(channel, server, owner, assignMessageId, addCommunicationId,
          new AssignFilterableItemMessage(colony.getDimension(), colony.getID(), smelteryPos,
            BuildingModules.ITEMLIST_ORE.getRuntimeID(), ore, true));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(oreList.isItemInList(ore),
              "AssignFilterableItem message did not add the smeltery ore filter");
            helper.assertTrue(!channel.hasPendingMessage(addCommunicationId),
              "AssignFilterableItem add envelope remained in the split-packet cache");
            final int removeCommunicationId = 0x49464C52;
            dispatchServerMessage(channel, server, owner, assignMessageId, removeCommunicationId,
              new AssignFilterableItemMessage(colony.getDimension(), colony.getID(), smelteryPos,
                BuildingModules.ITEMLIST_ORE.getRuntimeID(), ore, false));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!oreList.isItemInList(ore),
                  "AssignFilterableItem message did not remove the smeltery ore filter");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "AssignFilterableItem remove envelope remained in the split-packet cache");
                final int readdCommunicationId = 0x49464C53;
                dispatchServerMessage(channel, server, owner, assignMessageId, readdCommunicationId,
                  new AssignFilterableItemMessage(colony.getDimension(), colony.getID(), smelteryPos,
                    BuildingModules.ITEMLIST_ORE.getRuntimeID(), ore, true));
                helper.startSequence().thenExecuteAfter(1, () ->
                {
                    helper.assertTrue(oreList.isItemInList(ore),
                      "AssignFilterableItem message did not restore the smeltery ore filter before reset");
                    helper.assertTrue(!channel.hasPendingMessage(readdCommunicationId),
                      "AssignFilterableItem re-add envelope remained in the split-packet cache");
                    final int resetCommunicationId = 0x49464C5A;
                    dispatchServerMessage(channel, server, owner, resetMessageId, resetCommunicationId,
                      new ResetFilterableItemMessage(colony.getDimension(), colony.getID(), smelteryPos,
                        BuildingModules.ITEMLIST_ORE.getRuntimeID()));
                    helper.startSequence().thenExecuteAfter(1, () ->
                    {
                        helper.assertTrue(!oreList.isItemInList(ore),
                          "ResetFilterableItem message did not restore the smeltery ore-list defaults");
                        helper.assertTrue(!channel.hasPendingMessage(resetCommunicationId),
                          "ResetFilterableItem envelope remained in the split-packet cache");
                        helper.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerCraftingMessagesUpdateSmeltery(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeSmeltery = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos smelteryPos = helper.absolutePos(relativeSmeltery);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeSmeltery, ModBlocks.blockHutStoneSmeltery);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Crafting Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S crafting fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S crafting fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S crafting fixture Town Hall was not registered");

        final BlockEntity smelteryEntity = level.getBlockEntity(smelteryPos);
        helper.assertTrue(smelteryEntity instanceof TileEntityColonyBuilding,
          "C2S crafting fixture did not create a Smeltery block entity");
        final TileEntityColonyBuilding smelteryHut = (TileEntityColonyBuilding) smelteryEntity;
        smelteryHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        smelteryHut.setBlueprintPath("craftsmanship/masonry/stonesmeltery1.blueprint");
        smelteryHut.setSchematicName("stonesmeltery1");
        final IBuilding smeltery = colony.getBuildingManager().addNewBuilding(smelteryHut, level);
        helper.assertTrue(smeltery != null, "C2S crafting fixture Smeltery was not registered");
        final AbstractCraftingBuildingModule craftingModule = smeltery.getModulesByType(AbstractCraftingBuildingModule.class).stream()
          .filter(module -> module.canLearn(com.minecolonies.api.crafting.ModCraftingTypes.SMELTING.get()))
          .findFirst()
          .orElse(null);
        helper.assertTrue(craftingModule != null, "C2S crafting fixture found no Smeltery smelting module");
        final int moduleId = craftingModule.getProducer().getRuntimeID();
        final int initialRecipeCount = craftingModule.getRecipes().size();

        final IToken<?> firstToken = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        final IRecipeStorage firstRecipe = StandardFactoryController.getInstance().getNewInstance(
          TypeConstants.RECIPE, firstToken, List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE))), 1,
          new ItemStack(Items.STONE), Blocks.FURNACE);
        final IToken<?> secondToken = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        final IRecipeStorage secondRecipe = StandardFactoryController.getInstance().getNewInstance(
          TypeConstants.RECIPE, secondToken, List.of(new ItemStorage(new ItemStack(Items.DEEPSLATE))), 1,
          new ItemStack(Items.POLISHED_DEEPSLATE), Blocks.FURNACE);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S crafting fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int addRecipeMessageId = findMessageId(channel, AddRemoveRecipeMessage.class);
        final int changePriorityMessageId = findMessageId(channel, ChangeRecipePriorityMessage.class);
        final int toggleRecipeMessageId = findMessageId(channel, ToggleRecipeMessage.class);
        final int openCraftingMessageId = findMessageId(channel, OpenCraftingGUIMessage.class);
        helper.assertTrue(addRecipeMessageId > 0, "AddRemoveRecipe message was not registered");
        helper.assertTrue(changePriorityMessageId > 0, "ChangeRecipePriority message was not registered");
        helper.assertTrue(toggleRecipeMessageId > 0, "ToggleRecipe message was not registered");
        helper.assertTrue(openCraftingMessageId > 0, "OpenCraftingGUI message was not registered");

        final int firstAddCommunicationId = 0x43524131;
        dispatchServerMessage(channel, server, owner, addRecipeMessageId, firstAddCommunicationId,
          new AddRemoveRecipeMessage(colony.getDimension(), colony.getID(), smelteryPos, false, firstRecipe, moduleId));
        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(craftingModule.getRecipes().size() == initialRecipeCount + 1,
              "AddRemoveRecipe message did not add the first Smeltery recipe");
            helper.assertTrue(!channel.hasPendingMessage(firstAddCommunicationId),
              "AddRemoveRecipe first envelope remained in the split-packet cache");
            final int secondAddCommunicationId = 0x43524132;
            dispatchServerMessage(channel, server, owner, addRecipeMessageId, secondAddCommunicationId,
              new AddRemoveRecipeMessage(colony.getDimension(), colony.getID(), smelteryPos, false, secondRecipe, moduleId));
            helper.startSequence().thenExecuteAfter(2, () ->
            {
                helper.assertTrue(craftingModule.getRecipes().size() == initialRecipeCount + 2,
                  "AddRemoveRecipe message did not add the second Smeltery recipe");
                helper.assertTrue(!channel.hasPendingMessage(secondAddCommunicationId),
                  "AddRemoveRecipe second envelope remained in the split-packet cache");
                final IToken<?> secondStoredToken = craftingModule.getRecipes().get(initialRecipeCount + 1);
                final int priorityCommunicationId = 0x43525031;
                dispatchServerMessage(channel, server, owner, changePriorityMessageId, priorityCommunicationId,
                  new ChangeRecipePriorityMessage(colony.getDimension(), colony.getID(), smelteryPos,
                    initialRecipeCount + 1, true, moduleId, false));
                helper.startSequence().thenExecuteAfter(2, () ->
                {
                    helper.assertTrue(craftingModule.getRecipes().get(initialRecipeCount).equals(secondStoredToken),
                      "ChangeRecipePriority message did not move the second Smeltery recipe up");
                    helper.assertTrue(!channel.hasPendingMessage(priorityCommunicationId),
                      "ChangeRecipePriority envelope remained in the split-packet cache");
                    final int toggleCommunicationId = 0x43525431;
                    dispatchServerMessage(channel, server, owner, toggleRecipeMessageId, toggleCommunicationId,
                      new ToggleRecipeMessage(colony.getDimension(), colony.getID(), smelteryPos, initialRecipeCount, moduleId));
                    helper.startSequence().thenExecuteAfter(2, () ->
                    {
                        final IToken<?> toggledToken = craftingModule.getRecipes().get(initialRecipeCount);
                        helper.assertTrue(craftingModule.isDisabled(toggledToken),
                          "ToggleRecipe message did not disable the selected Smeltery recipe");
                        helper.assertTrue(!channel.hasPendingMessage(toggleCommunicationId),
                          "ToggleRecipe disable envelope remained in the split-packet cache");
                        final int untoggleCommunicationId = 0x43525432;
                        dispatchServerMessage(channel, server, owner, toggleRecipeMessageId, untoggleCommunicationId,
                          new ToggleRecipeMessage(colony.getDimension(), colony.getID(), smelteryPos, initialRecipeCount, moduleId));
                        helper.startSequence().thenExecuteAfter(2, () ->
                        {
                            helper.assertTrue(!craftingModule.isDisabled(toggledToken),
                              "ToggleRecipe message did not re-enable the selected Smeltery recipe");
                            helper.assertTrue(!channel.hasPendingMessage(untoggleCommunicationId),
                              "ToggleRecipe enable envelope remained in the split-packet cache");
                            final int openCommunicationId = 0x43524731;
                            dispatchServerMessage(channel, server, owner, openCraftingMessageId, openCommunicationId,
                              new OpenCraftingGUIMessage(colony.getDimension(), colony.getID(), smelteryPos, moduleId));
                            helper.startSequence().thenExecuteAfter(2, () ->
                            {
                                helper.assertTrue(owner.containerMenu instanceof ContainerCraftingFurnace,
                                  "OpenCraftingGUI message did not open the Fabric furnace crafting menu");
                                helper.assertTrue(!channel.hasPendingMessage(openCommunicationId),
                                  "OpenCraftingGUI envelope remained in the split-packet cache");
                                owner.closeContainer();
                                helper.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerGiveToolMessageBindsToolToBuilding(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Give Tool Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S give-tool fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S give-tool fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S give-tool fixture Town Hall was not registered");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S give-tool fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, GiveToolMessage.class);
        helper.assertTrue(messageId > 0, "GiveTool message was not registered");
        final int communicationId = 0x47544F4C;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new GiveToolMessage(colony.getDimension(), colony.getID(), townHall, Items.COMPASS));

        helper.runAfterDelay(1, () ->
        {
            final ItemStack tool = owner.getMainHandItem();
            helper.assertTrue(tool.getItem() == Items.COMPASS,
              "GiveTool message did not select the requested tool in the hotbar");
            final CompoundTag toolTag = tool.getTag();
            helper.assertTrue(toolTag != null, "GiveTool message did not attach tool metadata");
            helper.assertTrue(townHall.equals(BlockPosUtil.read(toolTag, "pos")),
              "GiveTool message stored the wrong building position");
            helper.assertTrue(toolTag.getInt("id") == colony.getID(),
              "GiveTool message stored the wrong colony id");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "GiveTool envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerOpenInventoryMessageOpensCitizenMenu(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Open Inventory Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S open-inventory fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S open-inventory fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S open-inventory fixture Town Hall was not registered");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S open-inventory fixture could not create a live citizen");
        final AbstractEntityCitizen citizenEntity = citizen.getEntity().get();

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S open-inventory fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, OpenInventoryMessage.class);
        helper.assertTrue(messageId > 0, "OpenInventory message was not registered");
        final int communicationId = 0x4F50494E;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new OpenInventoryMessage(colony.getDimension(), colony.getID(), "C2S Citizen Inventory", citizenEntity.getId()));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(owner.containerMenu instanceof ContainerCitizenInventory,
              "OpenInventory message did not open the citizen inventory menu");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "OpenInventory envelope remained in the split-packet cache");
            final ContainerCitizenInventory openedCitizen = (ContainerCitizenInventory) owner.containerMenu;
            final var inventory = citizen.getInventory();
            final int slots = inventory.getSlots();
            final int firstPlayer = slots + 4;
            helper.assertTrue(openedCitizen.stillValid(owner) && openedCitizen.slots.size() == firstPlayer + 36
              && openedCitizen.quickMoveStack(owner, -1).isEmpty() && openedCitizen.quickMoveStack(owner, firstPlayer + 36).isEmpty(),
              "Citizen menu shape or stale indices");
            final int initialArmor = citizenEntity.getArmorValue();
            inventory.forceArmorStackToSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            helper.assertTrue(openedCitizen.getSlot(slots).getItem().is(Items.IRON_HELMET)
              && citizenEntity.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && citizenEntity.getArmorValue() > initialArmor,
              "Live armor was not visible to the open menu and tracking clients");
            helper.assertTrue(openedCitizen.quickMoveStack(owner, slots).is(Items.IRON_HELMET)
              && owner.getInventory().getItem(8).is(Items.IRON_HELMET) && inventory.getArmorInSlot(EquipmentSlot.HEAD).isEmpty()
              && openedCitizen.getSlot(slots).getItem().isEmpty() && openedCitizen.quickMoveStack(owner, slots).isEmpty()
              && citizenEntity.getArmorValue() == initialArmor, "Shift-click duplicated armor, kept modifiers or missed the player");
            inventory.setStackInSlot(0, new ItemStack(Items.STONE, 62));
            for (int i = 1; i < slots; ++i) inventory.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
            owner.getInventory().setItem(9, new ItemStack(Items.STONE, 5));
            helper.assertTrue(openedCitizen.quickMoveStack(owner, firstPlayer).getCount() == 5
              && owner.getInventory().getItem(9).getCount() == 3 && inventory.getStackInSlot(0).getCount() == 64
              && openedCitizen.quickMoveStack(owner, firstPlayer).isEmpty(), "Partial citizen inventory transfer lost items");
            final var mirror = InventoryCitizen.menuMirror(54);
            mirror.setStackInSlot(53, new ItemStack(Items.BRICK, 2));
            helper.assertTrue(mirror.getSlots() == 54 && mirror.getStackInSlot(53).getCount() == 2, "Menu mirror lost research slots");
            owner.closeContainer();
            // A delayed citizen packet may refer to another kind of entity.
            final var cow = helper.spawn(EntityType.COW, new BlockPos(1, 1, 1));
            dispatchServerMessage(channel, server, owner, messageId, communicationId + 1,
              new OpenInventoryMessage(colony.getDimension(), colony.getID(), "stale", cow.getId()));
            final BlockPos rackPos = townHall.east();
            level.setBlockAndUpdate(rackPos, ModBlocks.blockRack.defaultBlockState());
            dispatchServerMessage(channel, server, owner, messageId, communicationId + 2,
              new OpenInventoryMessage(colony.getDimension(), colony.getID(), rackPos));
            helper.runAfterDelay(2, () ->
            {
                helper.assertTrue(owner.containerMenu == owner.inventoryMenu, "Unregistered rack opened as a remote hut");
                for (int i = 0; i < slots; ++i) inventory.setStackInSlot(i, ItemStack.EMPTY);
                inventory.setStackInSlot(2, new ItemStack(Items.BRICK, 7));
                inventory.forceArmorStackToSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                final BlockPos burial = townHall.south();
                level.setBlockAndUpdate(burial.below(), Blocks.STONE.defaultBlockState());
                colony.getGraveManager().createCitizenGrave(level, burial, citizen);
                helper.assertTrue(colony.getGraveManager().getGraves().size() == 1, "Missing grave fixture");
                final BlockPos markerPos = colony.getGraveManager().getGraves().keySet().iterator().next();
                final TileEntityGrave marker = (TileEntityGrave) level.getBlockEntity(markerPos);
                final TileEntityGrave reloaded = new TileEntityGrave(markerPos, marker.getBlockState());
                reloaded.load(marker.saveWithFullMetadata());
                final InventoryCitizen resurrected = InventoryCitizen.menuMirror(slots);
                resurrected.read(reloaded.getGraveData().getCitizenDataNBT());
                helper.assertTrue(inventory.isEmpty() && inventory.getArmorInSlot(EquipmentSlot.CHEST).isEmpty()
                  && resurrected.isEmpty() && resurrected.getArmorInSlot(EquipmentSlot.CHEST).isEmpty(),
                  "Resurrection duplicated buried equipment");
                int bricks = 0;
                int armor = 0;
                for (int i = 0; i < reloaded.getInventory().getSlots(); ++i)
                {
                    final ItemStack stored = reloaded.getInventory().getStackInSlot(i);
                    if (stored.is(Items.BRICK)) bricks += stored.getCount();
                    if (stored.is(Items.CHAINMAIL_CHESTPLATE)) armor += stored.getCount();
                }
                helper.assertTrue(bricks == 7 && armor == 1, "Missing or duplicated buried items");
                final TileEntityGrave summary = new TileEntityGrave(markerPos, marker.getBlockState());
                summary.load(marker.getUpdateTag());
                helper.assertTrue(summary.getGraveData().getCitizenDataNBT() == null && summary.isEmpty()
                  && citizen.getName().equals(summary.getGraveData().getCitizenName()), "Grave leaked server-only data or lost its label");
                inventory.forceArmorStackToSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
                inventory.transferOnDeath(null, level, burial);
                helper.assertTrue(inventory.getArmorInSlot(EquipmentSlot.FEET).isEmpty()
                  && level.getEntitiesOfClass(ItemEntity.class, new AABB(burial).inflate(1), e -> e.getItem().is(Items.GOLDEN_BOOTS)).size() == 1,
                  "Death without a grave lost or duplicated equipped armor");
                colony.getGraveManager().removeGrave(markerPos);
                level.removeBlock(markerPos, false);
                citizenEntity.discard();
                helper.assertTrue(!openedCitizen.stillValid(owner) && openedCitizen.quickMoveStack(owner, 0).isEmpty(),
                  "A stale menu modified a discarded citizen");
                owner.setPos(townHall.getX() + 25.5, townHall.getY(), townHall.getZ() + 0.5);
                dispatchServerMessage(channel, server, owner, messageId, communicationId + 3,
                  new OpenInventoryMessage(colony.getDimension(), colony.getID(), townHall));
                helper.runAfterDelay(2, () ->
                {
                    helper.assertTrue(owner.containerMenu instanceof ContainerBuildingInventory menu && menu.stillValid(owner)
                      && menu.getRackSlots() == townHallHut.getInventory().getSlots(), "Registered remote hut inventory did not open");
                    final var opened = owner.containerMenu;
                    level.removeBlock(townHall, false);
                    helper.assertTrue(!opened.stillValid(owner), "Removed hut retained an active menu");
                    owner.closeContainer();
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerUpdateRequestStateMessageUpdatesRequest(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Request State Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S request-state fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S request-state fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "C2S request-state fixture Town Hall was not registered");

        final IToken<?> requestToken = colony.getRequestManager().createRequest(
          building.getRequester(), new Stack(new ItemStack(Items.COBBLESTONE)));
        helper.assertTrue(requestToken != null, "Request manager did not create the request token");
        helper.assertTrue(colony.getRequestManager().getRequestForToken(requestToken) != null,
          "Request manager did not retain the created request");
        helper.assertTrue(colony.getRequestManager().getRequestForToken(requestToken).getState() == RequestState.CREATED,
          "Fixture request did not start in CREATED state");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S request-state fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, UpdateRequestStateMessage.class);
        helper.assertTrue(messageId > 0, "UpdateRequestState message was not registered");
        final int communicationId = 0x55525354;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new UpdateRequestStateMessage(colony.getDimension(), colony.getID(), requestToken,
            RequestState.IN_PROGRESS, ItemStack.EMPTY));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(colony.getRequestManager().getRequestForToken(requestToken).getState() == RequestState.IN_PROGRESS,
              "UpdateRequestState message did not update the request state");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "UpdateRequestState envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerBuildPickUpMessageReturnsBuildingItem(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(262144, 1, 262144);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final int townHallChunkX = townHall.getX() >> 4;
        final int townHallChunkZ = townHall.getZ() >> 4;
        for (int chunkX = townHallChunkX - 2; chunkX <= townHallChunkX + 2; chunkX++)
        {
            for (int chunkZ = townHallChunkZ - 2; chunkZ <= townHallChunkZ + 2; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
                level.getChunk(chunkX, chunkZ);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Build Pickup Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S build-pickup fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S build-pickup fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "C2S build-pickup fixture Town Hall was not registered");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S build-pickup fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, BuildPickUpMessage.class);
        helper.assertTrue(messageId > 0, "BuildPickUp message was not registered");
        final int communicationId = 0x42505550;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new BuildPickUpMessage(colony.getDimension(), colony.getID(), townHall));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(level.getBlockState(townHall).isAir(),
              "BuildPickUp message did not remove the Town Hall block");
            helper.assertTrue(colony.getBuildingManager().getBuilding(townHall) == null,
              "BuildPickUp message did not remove the Town Hall from the building manager");
            final ItemStack pickedUp = owner.getInventory().items.stream()
              .filter(stack -> stack.getItem() == ModBlocks.blockHutTownHall.asItem())
              .findFirst().orElse(ItemStack.EMPTY);
            helper.assertTrue(!pickedUp.isEmpty(),
              "BuildPickUp message did not return the Town Hall item to the owner");
            helper.assertTrue(pickedUp.getTag() != null && pickedUp.getTag().getInt("colony") == colony.getID(),
              "BuildPickUp message returned an item without the colony binding");
            helper.assertTrue(pickedUp.getTag().getInt("otherLevel") == building.getBuildingLevel(),
              "BuildPickUp message returned an item without the building level");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "BuildPickUp envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerForcePickupMessageCreatesPickupRequest(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Force Pickup Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S force-pickup fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S force-pickup fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding building = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(building != null, "C2S force-pickup fixture Town Hall was not registered");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S force-pickup fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ForcePickupMessage.class);
        helper.assertTrue(messageId > 0, "ForcePickup message was not registered");
        final int communicationId = 0x46505550;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new ForcePickupMessage(colony.getDimension(), colony.getID(), townHall));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(building.getOpenRequestsByRequestableType().containsKey(TypeConstants.PICKUP),
              "ForcePickup message did not register a pickup request type");
            helper.assertTrue(!building.getOpenRequestsByRequestableType().get(TypeConstants.PICKUP).isEmpty(),
              "ForcePickup message did not create an open pickup request");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "ForcePickup envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerWarehouseMessagesUpdateStorage(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeWarehouse = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();
        owner.getInventory().add(new ItemStack(Blocks.EMERALD_BLOCK));
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Warehouse Messages Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S warehouse fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S warehouse fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S warehouse fixture Town Hall was not registered");

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "C2S warehouse fixture did not create a warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(registered instanceof BuildingWareHouse,
          "C2S warehouse fixture registered the wrong building: " + registered);
        final BuildingWareHouse warehouse = (BuildingWareHouse) registered;
        warehouse.setBuildingLevel(3);
        final WarehouseModule storage = warehouse.getFirstModuleOccurance(WarehouseModule.class);
        helper.assertTrue(storage != null && storage.getStorageUpgrade() == 0,
          "C2S warehouse fixture did not initialize its storage module");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S warehouse fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int sortMessageId = findMessageId(channel, SortWarehouseMessage.class);
        final int upgradeMessageId = findMessageId(channel, UpgradeWarehouseMessage.class);
        helper.assertTrue(sortMessageId > 0, "SortWarehouse message was not registered");
        helper.assertTrue(upgradeMessageId > 0, "UpgradeWarehouse message was not registered");
        final int sortCommunicationId = 0x57534F52;
        dispatchServerMessage(channel, server, owner, sortMessageId, sortCommunicationId,
          new SortWarehouseMessage(colony.getDimension(), colony.getID(), warehousePos));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(!channel.hasPendingMessage(sortCommunicationId),
              "SortWarehouse envelope remained in the split-packet cache");
            final int upgradeCommunicationId = 0x57555047;
            dispatchServerMessage(channel, server, owner, upgradeMessageId, upgradeCommunicationId,
              new UpgradeWarehouseMessage(colony.getDimension(), colony.getID(), warehousePos));
            helper.startSequence().thenExecuteAfter(2, () ->
            {
                helper.assertTrue(storage.getStorageUpgrade() == 1,
                  "UpgradeWarehouse message did not increment the storage upgrade");
                helper.assertTrue(owner.getInventory().countItem(Blocks.EMERALD_BLOCK.asItem()) == 0,
                  "UpgradeWarehouse message did not consume the emerald block");
                helper.assertTrue(!channel.hasPendingMessage(upgradeCommunicationId),
                  "UpgradeWarehouse envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerEnchanterWorkerSetMessageUpdatesStations(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeEnchanter = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos enchanterPos = helper.absolutePos(relativeEnchanter);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeEnchanter, ModBlocks.blockHutEnchanter);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Enchanter Stations Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S enchanter fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S enchanter fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S enchanter fixture Town Hall was not registered");

        final BlockEntity enchanterEntity = level.getBlockEntity(enchanterPos);
        helper.assertTrue(enchanterEntity instanceof TileEntityColonyBuilding,
          "C2S enchanter fixture did not create an Enchanter block entity");
        final TileEntityColonyBuilding enchanterHut = (TileEntityColonyBuilding) enchanterEntity;
        enchanterHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        enchanterHut.setBlueprintPath("mystic/enchanterstower1.blueprint");
        enchanterHut.setSchematicName("enchanterstower1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(enchanterHut, level);
        helper.assertTrue(registered instanceof BuildingEnchanter,
          "C2S enchanter fixture registered the wrong building: " + registered);
        final BuildingEnchanter enchanter = (BuildingEnchanter) registered;
        final EnchanterStationsModule stations = enchanter.getFirstModuleOccurance(EnchanterStationsModule.class);
        helper.assertTrue(stations != null && stations.getBuildingsToGatherFrom().isEmpty(),
          "C2S enchanter fixture did not initialize its station module");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S enchanter fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, EnchanterWorkerSetMessage.class);
        helper.assertTrue(messageId > 0, "EnchanterWorkerSet message was not registered");
        final int addCommunicationId = 0x454E4131;
        dispatchServerMessage(channel, server, owner, messageId, addCommunicationId,
          new EnchanterWorkerSetMessage(colony.getDimension(), colony.getID(), enchanterPos, townHall, true));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(stations.getBuildingsToGatherFrom().contains(townHall),
              "EnchanterWorkerSet add message did not register the target building");
            helper.assertTrue(!channel.hasPendingMessage(addCommunicationId),
              "EnchanterWorkerSet add envelope remained in the split-packet cache");
            final int removeCommunicationId = 0x454E4132;
            dispatchServerMessage(channel, server, owner, messageId, removeCommunicationId,
              new EnchanterWorkerSetMessage(colony.getDimension(), colony.getID(), enchanterPos, townHall, false));
            helper.startSequence().thenExecuteAfter(2, () ->
            {
                helper.assertTrue(!stations.getBuildingsToGatherFrom().contains(townHall),
                  "EnchanterWorkerSet remove message did not clear the target building");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "EnchanterWorkerSet remove envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerPostBoxRequestMessageCreatesStackRequest(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativePostBox = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos postBoxPos = helper.absolutePos(relativePostBox);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativePostBox, ModBlocks.blockPostBox);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Postbox Request Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S postbox fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S postbox fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S postbox fixture Town Hall was not registered");

        final BlockEntity postBoxEntity = level.getBlockEntity(postBoxPos);
        helper.assertTrue(postBoxEntity instanceof TileEntityColonyBuilding,
          "C2S postbox fixture did not create a Postbox block entity");
        final TileEntityColonyBuilding postBoxHut = (TileEntityColonyBuilding) postBoxEntity;
        postBoxHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        postBoxHut.setBlueprintPath("");
        postBoxHut.setSchematicName("postbox");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(postBoxHut, level);
        helper.assertTrue(registered instanceof PostBox,
          "C2S postbox fixture registered the wrong building: " + registered);
        final PostBox postBox = (PostBox) registered;

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S postbox fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, PostBoxRequestMessage.class);
        helper.assertTrue(messageId > 0, "PostBoxRequest message was not registered");
        final int communicationId = 0x50425251;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new PostBoxRequestMessage(colony.getDimension(), colony.getID(), postBoxPos,
            new ItemStack(Items.COBBLESTONE), 3, false));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(postBox.getOpenRequests(-1).size() == 1,
              "PostBoxRequest message did not create the postbox request");
            final Stack request = (Stack) postBox.getOpenRequests(-1).iterator().next().getRequest();
            helper.assertTrue(request.getCount() == 3 && request.getMinimumCount() == 3,
              "PostBoxRequest message created the wrong Stack request quantities");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "PostBoxRequest envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerRestartCitizenMessageSchedulesRestart(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Citizen Restart Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S citizen-restart fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S citizen-restart fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S citizen-restart fixture Town Hall was not registered");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S citizen-restart fixture could not create a live citizen");
        helper.assertTrue(!citizen.shouldRestart(),
          "C2S citizen-restart fixture citizen was already marked for restart");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S citizen-restart fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, RestartCitizenMessage.class);
        helper.assertTrue(messageId > 0, "RestartCitizen message was not registered");
        final int communicationId = 0x52435354;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new RestartCitizenMessage(colony.getDimension(), colony.getID(), citizen.getId()));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(citizen.shouldRestart(),
              "RestartCitizen message did not schedule the citizen restart");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "RestartCitizen envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerResourceScrollSnapshotMessageUpdatesScroll(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos builderPos = helper.absolutePos(new BlockPos(8, 1, 2));
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();

        final ItemStack scroll = new ItemStack(ModItems.resourceScroll);
        BlockPosUtil.write(scroll.getOrCreateTag(), NbtTagConstants.TAG_BUILDER, builderPos);
        owner.getInventory().setItem(0, scroll);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S resource-scroll fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ResourceScrollSaveWarehouseSnapshotMessage.class);
        helper.assertTrue(messageId > 0, "ResourceScrollSaveWarehouseSnapshot message was not registered");
        final int communicationId = 0x52534353;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new ResourceScrollSaveWarehouseSnapshotMessage(builderPos,
            Map.of("minecraft:cobblestone", 12, "minecraft:oak_planks", 4), "wo-test-hash"));

        helper.runAfterDelay(2, () ->
        {
            final CompoundTag tag = owner.getInventory().getItem(0).getTag();
            helper.assertTrue(tag != null && tag.contains(NbtTagConstants.TAG_WAREHOUSE_SNAPSHOT),
              "ResourceScrollSaveWarehouseSnapshot message did not write the warehouse snapshot");
            final CompoundTag snapshot = tag.getCompound(NbtTagConstants.TAG_WAREHOUSE_SNAPSHOT);
            helper.assertTrue(snapshot.getInt("minecraft:cobblestone") == 12
                && snapshot.getInt("minecraft:oak_planks") == 4,
              "ResourceScrollSaveWarehouseSnapshot message wrote incorrect resource quantities");
            helper.assertTrue("wo-test-hash".equals(tag.getString(NbtTagConstants.TAG_WAREHOUSE_SNAPSHOT_WO_HASH)),
              "ResourceScrollSaveWarehouseSnapshot message did not preserve the work-order hash");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "ResourceScrollSaveWarehouseSnapshot envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerSwitchBuildingWithToolMessageSwapsInventory(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();
        final int stackCount = 7;
        owner.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, stackCount));
        owner.getInventory().setItem(9,
          new ItemStack(com.ldtteam.structurize.items.ModItems.buildTool.get()));

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S build-tool fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, SwitchBuildingWithToolMessage.class);
        helper.assertTrue(messageId > 0, "SwitchBuildingWithTool message was not registered");
        final int communicationId = 0x53575443;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new SwitchBuildingWithToolMessage(new ItemStack(Items.COBBLESTONE)));

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(owner.getInventory().getItem(0).getItem()
                == com.ldtteam.structurize.items.ModItems.buildTool.get(),
              "SwitchBuildingWithTool message did not move the build tool to the selected slot");
            helper.assertTrue(owner.getInventory().getItem(9).getItem() == Items.COBBLESTONE
                && owner.getInventory().getItem(9).getCount() == stackCount,
              "SwitchBuildingWithTool message did not move the selected stack to the build-tool slot");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "SwitchBuildingWithTool envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 600)
    public void clientToServerPlantationFieldBuildRequestCreatesAndRemovesWorkOrder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(98304, 1, 98304);
        final BlockPos relativeField = relativeTownHall.offset(8, 0, 0);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos fieldPos = helper.absolutePos(relativeField);
        final int fieldChunkX = fieldPos.getX() >> 4;
        final int fieldChunkZ = fieldPos.getZ() >> 4;
        for (int chunkX = fieldChunkX - 4; chunkX <= fieldChunkX + 4; chunkX++)
        {
            for (int chunkZ = fieldChunkZ - 4; chunkZ <= fieldChunkZ + 4; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
                level.getChunk(chunkX, chunkZ);
            }
        }
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 12; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Plantation Field Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S plantation-field fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S plantation-field fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S plantation-field fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, fieldPos, 4, level, true);
        helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromDim(level.dimension(), fieldPos) == colony,
          "C2S plantation-field fixture target was not claimed by the owner colony");
        helper.assertTrue(colony.getPermissions().hasPermission(owner, Action.MANAGE_HUTS),
          "C2S plantation-field fixture owner did not receive Manage Huts permission");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S plantation-field fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, PlantationFieldBuildRequestMessage.class);
        helper.assertTrue(messageId > 0, "PlantationFieldBuildRequest message was not registered");
        final String blueprintPath = "agriculture/horticulture/plantation1.blueprint";
        helper.assertTrue(StructurePacks.getBlueprint(Constants.DEFAULT_STYLE, blueprintPath) != null,
          "C2S plantation-field fixture could not synchronously resolve its blueprint");
        final PlantationFieldBuildRequestMessage original = new PlantationFieldBuildRequestMessage(
          WorkOrderType.BUILD, fieldPos, Constants.DEFAULT_STYLE, blueprintPath,
          level.dimension(), Rotation.CLOCKWISE_90, true, BlockPos.ZERO);
        final int communicationId = 0x504C4131;
        dispatchServerMessage(channel, server, owner, messageId, communicationId, original);

        helper.runAfterDelay(400, () ->
        {
            final WorkOrderPlantationField order = colony.getWorkManager()
              .getWorkOrdersOfType(WorkOrderPlantationField.class).stream()
              .filter(candidate -> candidate.getLocation().equals(fieldPos))
              .findFirst().orElse(null);
            helper.assertTrue(order != null,
              "PlantationFieldBuildRequest message did not create the field work order");
            helper.assertTrue(order.getMeasuredBounds() != null && !order.getMeasuredBounds().getA().equals(order.getMeasuredBounds().getB()),
              "The loaded work order discarded its measured footprint");
            helper.assertTrue(order.getWorkOrderType() == WorkOrderType.BUILD,
              "PlantationFieldBuildRequest message created the wrong work-order type");
            helper.assertTrue(Constants.DEFAULT_STYLE.equals(order.getStructurePack())
                && blueprintPath.equals(order.getStructurePath()),
              "PlantationFieldBuildRequest message stored the wrong pack or blueprint path");
            helper.assertTrue(order.getRotation() == Rotation.CLOCKWISE_90.ordinal() && order.isMirrored(),
              "PlantationFieldBuildRequest message lost rotation or mirror state");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "PlantationFieldBuildRequest envelope remained in the split-packet cache");

            final int removeCommunicationId = 0x504C4132;
            dispatchServerMessage(channel, server, owner, messageId, removeCommunicationId, original);
            helper.startSequence().thenExecuteAfter(2, () ->
            {
                helper.assertTrue(colony.getWorkManager().getWorkOrdersOfType(WorkOrderPlantationField.class)
                    .stream().noneMatch(candidate -> candidate.getLocation().equals(fieldPos)),
                  "PlantationFieldBuildRequest message did not remove the existing field work order");
                helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                  "PlantationFieldBuildRequest removal envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerRallyBannerMessagesUpdateGuardRallyState(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(196608, 1, 196608);
        final BlockPos relativeGuardTower = relativeTownHall.offset(8, 0, 0);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos guardTowerPos = helper.absolutePos(relativeGuardTower);
        final int guardChunkX = guardTowerPos.getX() >> 4;
        final int guardChunkZ = guardTowerPos.getZ() >> 4;
        for (int chunkX = guardChunkX - 4; chunkX <= guardChunkX + 4; chunkX++)
        {
            for (int chunkZ = guardChunkZ - 4; chunkZ <= guardChunkZ + 4; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
                level.getChunk(chunkX, chunkZ);
            }
        }
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 14; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeGuardTower, ModBlocks.blockHutGuardTower);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Rally Banner Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S rally-banner fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S rally-banner fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S rally-banner fixture Town Hall was not registered");

        final BlockEntity guardTowerEntity = level.getBlockEntity(guardTowerPos);
        helper.assertTrue(guardTowerEntity instanceof TileEntityColonyBuilding,
          "C2S rally-banner fixture did not create a guard-tower block entity");
        final TileEntityColonyBuilding guardTowerHut = (TileEntityColonyBuilding) guardTowerEntity;
        guardTowerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        guardTowerHut.setBlueprintPath("military/guardtower1.blueprint");
        guardTowerHut.setSchematicName("guardtower1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(guardTowerHut, level);
        helper.assertTrue(registered instanceof BuildingGuardTower,
          "C2S rally-banner fixture registered the wrong building: " + registered);
        final BuildingGuardTower guardTower = (BuildingGuardTower) registered;
        final StaticLocation guardLocation = new StaticLocation(guardTower.getID(), level.dimension());
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 1, level, true);
        owner.teleportTo(townHall.getX() + 0.5D, townHall.getY() + 1.0D, townHall.getZ() + 0.5D);
        final EntityLocation ownerLocation = new EntityLocation(owner.getUUID());
        helper.assertTrue(ownerLocation.getPlayerEntity() == owner,
          "C2S rally-banner fixture could not resolve the owner through EntityLocation");
        helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromDim(level.dimension(), owner.blockPosition()) == colony,
          "C2S rally-banner fixture owner was not inside a claimed colony chunk: " + owner.blockPosition());
        helper.assertTrue(colony.getPermissions().hasPermission(owner, Action.RALLY_GUARDS),
          "C2S rally-banner fixture owner did not receive Rally Guards permission");
        helper.assertTrue(ItemBannerRallyGuards.getGuardBuilding(level, guardLocation.getInDimensionLocation()) == guardTower,
          "C2S rally-banner fixture could not resolve the registered guard tower from its location");
        final ItemStack banner = new ItemStack(ModItems.bannerRallyGuards);
        final CompoundTag bannerTag = ItemBannerRallyGuards.checkForCompound(banner);
        bannerTag.getList(NbtTagConstants.TAG_RALLIED_GUARDTOWERS, Constants.TAG_COMPOUND)
          .add(StandardFactoryController.getInstance().serialize(guardLocation));
        owner.getInventory().clearContent();
        owner.getInventory().setItem(0, banner);
        final ILocation serializedGuardLocation = ItemBannerRallyGuards.getGuardTowerLocations(banner).get(0);
        helper.assertTrue(ItemBannerRallyGuards.getGuardBuilding(level, serializedGuardLocation.getInDimensionLocation()) == guardTower,
          "C2S rally-banner fixture could not resolve the guard tower after banner serialization");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S rally-banner fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int toggleMessageId = findMessageId(channel, ToggleBannerRallyGuardsMessage.class);
        final int removeMessageId = findMessageId(channel, RemoveFromRallyingListMessage.class);
        helper.assertTrue(toggleMessageId > 0, "ToggleBannerRallyGuards message was not registered");
        helper.assertTrue(removeMessageId > 0, "RemoveFromRallyingList message was not registered");
        final int activateCommunicationId = 0x52414C31;
        dispatchServerMessage(channel, server, owner, toggleMessageId, activateCommunicationId,
          new ToggleBannerRallyGuardsMessage(banner.copy()));

        helper.runAfterDelay(2, () ->
        {
            final ItemStack activeBanner = owner.getInventory().getItem(0);
            final EntityLocation ownerRallyLocation = new EntityLocation(owner.getUUID());
            helper.assertTrue(ownerRallyLocation.getPlayerEntity() == owner,
              "C2S rally-banner fixture lost the owner before validating the rally location");
            helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromDim(level.dimension(), ownerRallyLocation.getInDimensionLocation()) == colony,
              "C2S rally-banner fixture owner left the claimed colony before validating the rally location: "
                + ownerRallyLocation.getInDimensionLocation());
            helper.assertTrue(ItemBannerRallyGuards.isActive(activeBanner),
              "ToggleBannerRallyGuards message did not activate the banner");
            helper.assertTrue(((ItemBannerRallyGuards) ModItems.bannerRallyGuards).isActiveForGuardTower(activeBanner, guardTower),
              "ToggleBannerRallyGuards message did not retain the registered guard tower in the active banner");
            helper.assertTrue(guardTower.getRallyLocation() != null,
              "ToggleBannerRallyGuards message did not assign the guard rally location");
            helper.assertTrue(!channel.hasPendingMessage(activateCommunicationId),
              "ToggleBannerRallyGuards activation envelope remained in the split-packet cache");

            final int deactivateCommunicationId = 0x52414C32;
            dispatchServerMessage(channel, server, owner, toggleMessageId, deactivateCommunicationId,
              new ToggleBannerRallyGuardsMessage(activeBanner.copy()));
            helper.startSequence().thenExecuteAfter(2, () ->
            {
                helper.assertTrue(!ItemBannerRallyGuards.isActive(owner.getInventory().getItem(0)),
                  "ToggleBannerRallyGuards message did not deactivate the banner");
                helper.assertTrue(guardTower.getRallyLocation() == null,
                  "ToggleBannerRallyGuards message did not clear the guard rally location");
                helper.assertTrue(!channel.hasPendingMessage(deactivateCommunicationId),
                  "ToggleBannerRallyGuards deactivation envelope remained in the split-packet cache");

                final int removeCommunicationId = 0x52414C33;
                dispatchServerMessage(channel, server, owner, removeMessageId, removeCommunicationId,
                  new RemoveFromRallyingListMessage(owner.getInventory().getItem(0).copy(),
                    guardLocation));
                helper.startSequence().thenExecuteAfter(2, () ->
                {
                    helper.assertTrue(ItemBannerRallyGuards.getGuardTowerLocations(owner.getInventory().getItem(0)).isEmpty(),
                      "RemoveFromRallyingList message did not remove the guard tower");
                    helper.assertTrue(!channel.hasPendingMessage(removeCommunicationId),
                      "RemoveFromRallyingList envelope remained in the split-packet cache");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTransferItemsToCitizenMovesInventory(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.getInventory().clearContent();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Citizen Inventory Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S citizen-inventory fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S citizen-inventory fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S citizen-inventory fixture Town Hall was not registered");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S citizen-inventory fixture could not create a live citizen");
        final AbstractEntityCitizen citizenEntity = citizen.getEntity().get();
        final int quantity = 7;
        final ItemStack transferStack = new ItemStack(Items.COBBLESTONE, quantity);
        helper.assertTrue(owner.getInventory().add(transferStack.copy()),
          "C2S citizen-inventory fixture could not seed the owner inventory");
        helper.assertTrue(owner.getInventory().countItem(Items.COBBLESTONE) == quantity,
          "C2S citizen-inventory fixture did not seed the requested item quantity");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S citizen-inventory fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TransferItemsToCitizenRequestMessage.class);
        helper.assertTrue(messageId > 0, "TransferItemsToCitizenRequest message was not registered");
        final int communicationId = 0x54434954;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new TransferItemsToCitizenRequestMessage(colony.getDimension(), colony.getID(), citizen.getId(),
            transferStack, quantity));

        helper.runAfterDelay(1, () ->
        {
            int storedCount = 0;
            for (int slot = 0; slot < citizenEntity.getInventoryCitizen().getSlots(); slot++)
            {
                final ItemStack storedStack = citizenEntity.getInventoryCitizen().getStackInSlot(slot);
                if (storedStack.is(Items.COBBLESTONE))
                {
                    storedCount += storedStack.getCount();
                }
            }
            helper.assertTrue(storedCount == quantity,
              "TransferItemsToCitizenRequest message did not move the requested items into the citizen inventory: "
                + storedCount);
            helper.assertTrue(owner.getInventory().countItem(Items.COBBLESTONE) == 0,
              "TransferItemsToCitizenRequest message did not remove the transferred items from the owner");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "TransferItemsToCitizenRequest envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerRecallSingleCitizenTeleportsToBuilding(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        for (int x = 0; x <= 8; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Recall Citizen Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S recall-citizen fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S recall-citizen fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S recall-citizen fixture Town Hall was not registered");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S recall-citizen fixture could not create a live citizen");
        final AbstractEntityCitizen citizenEntity = citizen.getEntity().get();
        citizenEntity.setNoAi(true);
        final BlockPos expectedSpawn = EntityUtils.getSpawnPoint(level, townHall);
        helper.assertTrue(expectedSpawn != null, "C2S recall-citizen fixture found no valid Town Hall spawn point");
        final BlockPos away = townHall.offset(12, 0, 12);
        citizenEntity.moveTo(away.getX() + 0.5D, away.getY(), away.getZ() + 0.5D, 0.0F, 0.0F);
        helper.assertTrue(!citizenEntity.blockPosition().equals(expectedSpawn),
          "C2S recall-citizen fixture citizen was not moved away before the packet route");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S recall-citizen fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, RecallSingleCitizenMessage.class);
        helper.assertTrue(messageId > 0, "RecallSingleCitizen message was not registered");
        final int communicationId = 0x5253434C;
        dispatchServerMessage(channel, server, owner, messageId, communicationId + 1,
          new RecallSingleCitizenMessage(colony.getDimension(), colony.getID(), townHall, Integer.MAX_VALUE));
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new RecallSingleCitizenMessage(colony.getDimension(), colony.getID(), townHall, citizen.getId()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(citizen.getLastPosition().equals(townHall),
              "RecallSingleCitizen message did not update the citizen last position");
            helper.assertTrue(citizenEntity.blockPosition().equals(expectedSpawn),
              "RecallSingleCitizen message did not teleport the citizen to the Town Hall spawn point: "
                + citizenEntity.blockPosition() + " expected " + expectedSpawn);
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "RecallSingleCitizen envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerRecallCitizenMessagesTeleportAssignedBuilder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeBuilder);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeBuilder, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Recall Assigned Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S recall-assigned fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S recall-assigned fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S recall-assigned fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S recall-assigned fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding builder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(builder instanceof BuildingBuilder,
          "C2S recall-assigned fixture registered the wrong building: " + builder);
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null, "C2S recall-assigned fixture Builder worker module was not registered");

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, builderPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S recall-assigned fixture could not create a live citizen");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "C2S recall-assigned fixture Builder rejected the citizen assignment");
        final AbstractEntityCitizen citizenEntity = citizen.getEntity().get();
        citizenEntity.setNoAi(true);
        final BlockPos away = builderPos.offset(12, 0, 8);
        citizenEntity.moveTo(away.getX() + 0.5D, away.getY(), away.getZ() + 0.5D, 0.0F, 0.0F);
        helper.assertTrue(citizenEntity.blockPosition().equals(away),
          "C2S recall-assigned fixture citizen was not moved to the away position before the packet route");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S recall-assigned fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int recallMessageId = findMessageId(channel, RecallCitizenMessage.class);
        final int hutRecallMessageId = findMessageId(channel, RecallCitizenHutMessage.class);
        helper.assertTrue(recallMessageId > 0, "RecallCitizen message was not registered");
        helper.assertTrue(hutRecallMessageId > 0, "RecallCitizenHut message was not registered");
        final int recallCommunicationId = 0x5243414C;
        final var originalJob = citizen.getJob();
        for (int i = 1; i <= 2; i++)
        {
            dispatchServerMessage(channel, server, owner, recallMessageId, recallCommunicationId + 10 + i,
              new RecallCitizenMessage(colony.getDimension(), colony.getID(), builderPos));
        }
        helper.assertTrue(citizen.getEntity().orElse(null) == citizenEntity && citizenEntity.isAlive() && citizen.getJob() == originalJob,
          "Repeated recall replaced a new worker or lost their job");
        // Let the newly spawned citizen tick before the packet exercises the recall path.
        helper.runAfterDelay(5, () ->
        {
            final AbstractEntityCitizen readyCitizen = citizen.getEntity().orElse(null);
            helper.assertTrue(readyCitizen == citizenEntity && citizen.getJob() == originalJob && readyCitizen.getTicksExisted() > 0,
              "C2S recall-assigned fixture citizen was not alive long enough for a stable recall route");
            readyCitizen.setNoAi(true);
            readyCitizen.setPos(away.getX() + 0.5D, away.getY(), away.getZ() + 0.5D);
            final BlockPos expectedSpawn = EntityUtils.getSpawnPoint(level, builderPos);
            helper.assertTrue(expectedSpawn != null, "C2S recall-assigned fixture found no valid Builder spawn point");
            dispatchServerMessage(channel, server, owner, recallMessageId, recallCommunicationId,
              new RecallCitizenMessage(colony.getDimension(), colony.getID(), builderPos));

            helper.startSequence().thenExecuteAfter(2, () ->
            {
                final AbstractEntityCitizen firstRecalledCitizen = citizen.getEntity().orElse(null);
                helper.assertTrue(firstRecalledCitizen != null && firstRecalledCitizen.blockPosition().equals(expectedSpawn),
                  "RecallCitizen message did not teleport the assigned citizen to the Builder spawn point: "
                    + (firstRecalledCitizen == null ? "entity missing" : firstRecalledCitizen.blockPosition())
                    + " expected " + expectedSpawn);
                helper.assertTrue(!channel.hasPendingMessage(recallCommunicationId),
                  "RecallCitizen envelope remained in the split-packet cache");
                helper.assertTrue(builder.getAllAssignedCitizen().contains(citizen),
                  "RecallCitizen message unexpectedly removed the citizen from the Builder assignment");
                final AbstractEntityCitizen hutCitizenEntity = citizen.getEntity().orElse(null);
                helper.assertTrue(hutCitizenEntity != null, "Assigned citizen entity was missing before RecallCitizenHut message");
                hutCitizenEntity.setNoAi(true);
                hutCitizenEntity.setPos(away.getX() + 0.5D, away.getY(), away.getZ() + 0.5D);
                helper.assertTrue(!hutCitizenEntity.blockPosition().equals(expectedSpawn),
                  "C2S recall-assigned fixture citizen could not be moved away for the hut recall");
                final BlockPos hutExpectedSpawn = EntityUtils.getSpawnPoint(level, builderPos);
                helper.assertTrue(hutExpectedSpawn != null,
                  "C2S recall-assigned fixture found no valid Builder spawn point for the hut recall");
                final int hutRecallCommunicationId = 0x52434854;
                dispatchServerMessage(channel, server, owner, hutRecallMessageId, hutRecallCommunicationId,
                  new RecallCitizenHutMessage(colony.getDimension(), colony.getID(), builderPos));
                helper.startSequence().thenExecuteAfter(2, () ->
                {
                    final AbstractEntityCitizen recalledCitizen = citizen.getEntity().orElse(null);
                    helper.assertTrue(recalledCitizen != null && recalledCitizen.blockPosition().equals(hutExpectedSpawn),
                      "RecallCitizenHut message did not teleport the assigned citizen to the Builder spawn point: "
                        + (recalledCitizen == null ? "entity missing" : recalledCitizen.blockPosition()) + " expected " + hutExpectedSpawn
                        + " assigned=" + builder.getAllAssignedCitizen().size());
                    helper.assertTrue(!channel.hasPendingMessage(hutRecallCommunicationId),
                      "RecallCitizenHut envelope remained in the split-packet cache");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerMinerSetLevelMessageUpdatesMiner(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Miner Level Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S miner-level fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S miner-level fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S miner-level fixture Town Hall was not registered");

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "C2S miner-level fixture did not create a Miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        minerHut.setPositionedTags(new java.util.HashMap<>(Map.of(
          BlockPos.ZERO, List.of("cobble"), new BlockPos(1, 0, 0), List.of("ladder"))));
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registered instanceof BuildingMiner,
          "C2S miner-level fixture registered the wrong building: " + registered);
        final BuildingMiner miner = (BuildingMiner) registered;
        final MinerLevelManagementModule levels = miner.getModule(BuildingModules.MINER_LEVELS);
        helper.assertTrue(levels != null, "C2S miner-level fixture did not register the level module");
        levels.setCurrentLevel(-1);
        levels.repairLevel(0);
        helper.assertTrue(levels.getCurrentLevel() == null && levels.getActiveNode() == null, "An empty mine gained a phantom level");
        for (int i = 0; i < 3; ++i) levels.addLevel(new MinerLevel(miner, level.getMinBuildHeight() + 20 - 6 * i, null));
        final CompoundTag before = new CompoundTag();
        levels.serializeNBT(before);
        helper.assertTrue(before.getInt("currentLevel") == 0,
          "C2S miner-level fixture did not start at level zero");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S miner-level fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, MinerSetLevelMessage.class);
        helper.assertTrue(messageId > 0, "MinerSetLevel message was not registered");
        final int communicationId = 0x4D4C564C;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new MinerSetLevelMessage(colony.getDimension(), colony.getID(), minerPos, 2));

        helper.runAfterDelay(1, () ->
        {
            final CompoundTag after = new CompoundTag();
            levels.serializeNBT(after);
            helper.assertTrue(after.getInt("currentLevel") == 2,
              "MinerSetLevel message did not persist the selected level");
            final var selected = levels.getCurrentLevel();
            levels.setCurrentLevel(-1);
            levels.setCurrentLevel(3);
            levels.repairLevel(-1);
            levels.repairLevel(3);
            helper.assertTrue(selected != null && selected == levels.getCurrentLevel(), "Stale selections changed the active level");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "MinerSetLevel envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerMinerRepairLevelMessageCreatesWorkOrder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Miner Repair Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S miner-repair fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S miner-repair fixture Town Hall did not create a block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S miner-repair fixture Town Hall was not registered");

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "C2S miner-repair fixture did not create a Miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        final Map<BlockPos, java.util.List<String>> tags = new java.util.HashMap<>();
        tags.put(BlockPos.ZERO, java.util.List.of("cobble"));
        tags.put(new BlockPos(1, 0, 0), java.util.List.of("ladder"));
        minerHut.setPositionedTags(tags);
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registered instanceof BuildingMiner,
          "C2S miner-repair fixture registered the wrong building: " + registered);
        final BuildingMiner miner = (BuildingMiner) registered;
        final MinerLevelManagementModule levels = miner.getModule(BuildingModules.MINER_LEVELS);
        helper.assertTrue(levels != null, "C2S miner-repair fixture did not register the level module");
        levels.addLevel(new MinerLevel(miner, level.getMinBuildHeight() + 10, null));
        helper.assertTrue(levels.getNumberOfLevels() == 1,
          "C2S miner-repair fixture could not create a repairable mine level");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final int workOrdersBefore = colony.getWorkManager().getOrderedList(WorkOrderMiner.class, minerPos).size();
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S miner-repair fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, MinerRepairLevelMessage.class);
        helper.assertTrue(messageId > 0, "MinerRepairLevel message was not registered");
        final int communicationId = 0x4D52504C;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new MinerRepairLevelMessage(colony.getDimension(), colony.getID(), minerPos, 0));

        helper.runAfterDelay(1, () ->
        {
            final java.util.List<WorkOrderMiner> workOrders =
              colony.getWorkManager().getOrderedList(WorkOrderMiner.class, minerPos);
            helper.assertTrue(workOrders.size() == workOrdersBefore + 1,
              "MinerRepairLevel message did not create a shaft repair work order");
            helper.assertTrue(workOrders.stream().anyMatch(order -> minerPos.equals(order.getMinerBuilding())),
              "MinerRepairLevel repair order was not associated with the Miner");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "MinerRepairLevel envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerGuardSetMinePosMessageUpdatesPatrolMine(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos relativeGuardTower = new BlockPos(14, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        final BlockPos guardTowerPos = helper.absolutePos(relativeGuardTower);
        for (int x = 0; x <= 16; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockHutMiner);
        helper.setBlock(relativeGuardTower, ModBlocks.blockHutGuardTower);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Guard Mine Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S guard-mine fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S guard-mine fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S guard-mine fixture Town Hall was not registered");

        final BlockEntity minerEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(minerEntity instanceof TileEntityColonyBuilding,
          "C2S guard-mine fixture did not create a Miner block entity");
        final TileEntityColonyBuilding minerHut = (TileEntityColonyBuilding) minerEntity;
        minerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        minerHut.setBlueprintPath("fundamentals/mine1.blueprint");
        minerHut.setSchematicName("mine1");
        final IBuilding registeredMiner = colony.getBuildingManager().addNewBuilding(minerHut, level);
        helper.assertTrue(registeredMiner instanceof BuildingMiner,
          "C2S guard-mine fixture registered the wrong miner: " + registeredMiner);

        final BlockEntity guardTowerEntity = level.getBlockEntity(guardTowerPos);
        helper.assertTrue(guardTowerEntity instanceof TileEntityColonyBuilding,
          "C2S guard-mine fixture did not create a Guard Tower block entity");
        final TileEntityColonyBuilding guardTowerHut = (TileEntityColonyBuilding) guardTowerEntity;
        guardTowerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        guardTowerHut.setBlueprintPath("military/guardtower1.blueprint");
        guardTowerHut.setSchematicName("guardtower1");
        final IBuilding registeredGuard = colony.getBuildingManager().addNewBuilding(guardTowerHut, level);
        helper.assertTrue(registeredGuard instanceof BuildingGuardTower,
          "C2S guard-mine fixture registered the wrong guard tower: " + registeredGuard);
        final BuildingGuardTower guardTower = (BuildingGuardTower) registeredGuard;
        helper.assertTrue(guardTower.getMinePos() == null,
          "C2S guard-mine fixture unexpectedly started with an assigned mine");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S guard-mine fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, GuardSetMinePosMessage.class);
        helper.assertTrue(messageId > 0, "GuardSetMinePos message was not registered");
        final int setCommunicationId = 0x474D5345;
        dispatchServerMessage(channel, server, owner, messageId, setCommunicationId,
          new GuardSetMinePosMessage(colony.getDimension(), colony.getID(), guardTowerPos, minerPos));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(minerPos.equals(guardTower.getMinePos()),
              "GuardSetMinePos message did not assign the Miner as patrol target");
            helper.assertTrue(!channel.hasPendingMessage(setCommunicationId),
              "GuardSetMinePos assignment envelope remained in the split-packet cache");
            final int clearCommunicationId = 0x474D434C;
            dispatchServerMessage(channel, server, owner, messageId, clearCommunicationId,
              new GuardSetMinePosMessage(colony.getDimension(), colony.getID(), guardTowerPos));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(guardTower.getMinePos() == null,
                  "GuardSetMinePos clear message did not remove the patrol target");
                helper.assertTrue(!channel.hasPendingMessage(clearCommunicationId),
                  "GuardSetMinePos clear envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 160)
    public void clientToServerMarkBuildingDirtyMessageMarksTownHall(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Dirty Building Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S dirty-building fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S dirty-building fixture did not create a Town Hall block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(registered != null, "C2S dirty-building fixture Town Hall was not registered");
        registered.clearDirty();
        helper.assertTrue(!registered.isDirty(), "C2S dirty-building fixture could not clear initial dirty state");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S dirty-building fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, MarkBuildingDirtyMessage.class);
        helper.assertTrue(messageId > 0, "MarkBuildingDirty message was not registered");
        final int communicationId = 0x44495254;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new MarkBuildingDirtyMessage(colony.getDimension(), colony.getID(), townHall));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(registered.isDirty(),
              "MarkBuildingDirty message did not mark the Town Hall dirty");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "MarkBuildingDirty envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 160)
    public void clientToServerToggleMoveInMessageUpdatesColony(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Move In Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S move-in fixture colony was not created");
        helper.assertTrue(colony.canMoveIn(), "C2S move-in fixture did not start enabled");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S move-in fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ToggleMoveInMessage.class);
        helper.assertTrue(messageId > 0, "ToggleMoveIn message was not registered");
        final int disableCommunicationId = 0x4D4F4646;
        dispatchServerMessage(channel, server, owner, messageId, disableCommunicationId,
          new ToggleMoveInMessage(colony.getDimension(), colony.getID(), false));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(!colony.canMoveIn(), "ToggleMoveIn message did not disable move-in");
            helper.assertTrue(!channel.hasPendingMessage(disableCommunicationId),
              "ToggleMoveIn disable envelope remained in the split-packet cache");
            final int enableCommunicationId = 0x4D4F4E;
            dispatchServerMessage(channel, server, owner, messageId, enableCommunicationId,
              new ToggleMoveInMessage(colony.getDimension(), colony.getID(), true));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(colony.canMoveIn(), "ToggleMoveIn message did not re-enable move-in");
                helper.assertTrue(!channel.hasPendingMessage(enableCommunicationId),
                  "ToggleMoveIn enable envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerPauseCitizenMessageTogglesCitizenPauseState(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Pause Citizen Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S pause-citizen fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S pause-citizen fixture did not create a Town Hall block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S pause-citizen fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S pause-citizen fixture could not create a live citizen");
        helper.assertTrue(!citizen.isPaused(), "C2S pause-citizen fixture started paused");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S pause-citizen fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, PauseCitizenMessage.class);
        helper.assertTrue(messageId > 0, "PauseCitizen message was not registered");
        final int pauseCommunicationId = 0x50415553;
        dispatchServerMessage(channel, server, owner, messageId, pauseCommunicationId,
          new PauseCitizenMessage(colony.getDimension(), colony.getID(), citizen.getId()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(citizen.isPaused(), "PauseCitizen message did not pause the citizen");
            helper.assertTrue(!channel.hasPendingMessage(pauseCommunicationId),
              "PauseCitizen pause envelope remained in the split-packet cache");
            final int resumeCommunicationId = 0x50415552;
            dispatchServerMessage(channel, server, owner, messageId, resumeCommunicationId,
              new PauseCitizenMessage(colony.getDimension(), colony.getID(), citizen.getId()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!citizen.isPaused(), "PauseCitizen message did not resume the citizen");
                helper.assertTrue(!channel.hasPendingMessage(resumeCommunicationId),
                  "PauseCitizen resume envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerHireFireMessageUpdatesFarmerWorker(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Hire Fire Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S hire-fire fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S hire-fire fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S hire-fire fixture Town Hall was not registered");

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "C2S hire-fire fixture did not create a Farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "C2S hire-fire fixture registered the wrong building: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "C2S hire-fire Farmer worker module was not registered");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, farmerPos.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S hire-fire fixture could not create a live citizen");
        helper.assertTrue(!workerModule.hasAssignedCitizen(citizen),
          "C2S hire-fire fixture citizen was assigned before the message");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S hire-fire fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, HireFireMessage.class);
        helper.assertTrue(messageId > 0, "HireFire message was not registered");
        final int hireCommunicationId = 0x48495245;
        dispatchServerMessage(channel, server, owner, messageId, hireCommunicationId,
          new HireFireMessage(colony.getDimension(), colony.getID(), farmerPos, true, citizen.getId(),
            BuildingModules.FARMER_CRAFT.getRuntimeID()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(workerModule.hasAssignedCitizen(citizen),
              "HireFire message did not assign the Farmer citizen");
            helper.assertTrue(citizen.getJob() instanceof JobFarmer,
              "HireFire message did not create the Farmer job");
            helper.assertTrue(!channel.hasPendingMessage(hireCommunicationId),
              "HireFire hire envelope remained in the split-packet cache");
            final int fireCommunicationId = 0x46495245;
            dispatchServerMessage(channel, server, owner, messageId, fireCommunicationId,
              new HireFireMessage(colony.getDimension(), colony.getID(), farmerPos, false, citizen.getId(),
                BuildingModules.FARMER_CRAFT.getRuntimeID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(!workerModule.hasAssignedCitizen(citizen),
                  "HireFire message did not remove the Farmer citizen");
                helper.assertTrue(!channel.hasPendingMessage(fireCommunicationId),
                  "HireFire fire envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerBuildingHiringModeMessageUpdatesFarmer(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeFarmer = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos farmerPos = helper.absolutePos(relativeFarmer);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeFarmer, ModBlocks.blockHutFarmer);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Hiring Mode Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S hiring-mode fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S hiring-mode fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S hiring-mode fixture Town Hall was not registered");

        final BlockEntity farmerEntity = level.getBlockEntity(farmerPos);
        helper.assertTrue(farmerEntity instanceof TileEntityColonyBuilding,
          "C2S hiring-mode fixture did not create a Farmer block entity");
        final TileEntityColonyBuilding farmerHut = (TileEntityColonyBuilding) farmerEntity;
        farmerHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        farmerHut.setBlueprintPath("agriculture/horticulture/farm1.blueprint");
        farmerHut.setSchematicName("farm1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(farmerHut, level);
        helper.assertTrue(registered instanceof BuildingFarmer,
          "C2S hiring-mode fixture registered the wrong building: " + registered);
        final BuildingFarmer farmer = (BuildingFarmer) registered;
        final WorkerBuildingModule workerModule = farmer.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.farmer.get());
        helper.assertTrue(workerModule != null, "C2S hiring-mode Farmer worker module was not registered");
        helper.assertTrue(workerModule.getHiringMode() == HiringMode.DEFAULT,
          "C2S hiring-mode fixture did not start in DEFAULT mode");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S hiring-mode fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, BuildingHiringModeMessage.class);
        helper.assertTrue(messageId > 0, "BuildingHiringMode message was not registered");
        final int autoCommunicationId = 0x484D4155;
        dispatchServerMessage(channel, server, owner, messageId, autoCommunicationId,
          new BuildingHiringModeMessage(colony.getDimension(), colony.getID(), farmerPos,
            HiringMode.AUTO, BuildingModules.FARMER_CRAFT.getRuntimeID()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(workerModule.getHiringMode() == HiringMode.AUTO,
              "BuildingHiringMode message did not enable AUTO mode");
            helper.assertTrue(!channel.hasPendingMessage(autoCommunicationId),
              "BuildingHiringMode AUTO envelope remained in the split-packet cache");
            final int defaultCommunicationId = 0x484D4445;
            dispatchServerMessage(channel, server, owner, messageId, defaultCommunicationId,
              new BuildingHiringModeMessage(colony.getDimension(), colony.getID(), farmerPos,
                HiringMode.DEFAULT, BuildingModules.FARMER_CRAFT.getRuntimeID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(workerModule.getHiringMode() == HiringMode.DEFAULT,
                  "BuildingHiringMode message did not restore DEFAULT mode");
                helper.assertTrue(!channel.hasPendingMessage(defaultCommunicationId),
                  "BuildingHiringMode DEFAULT envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerCourierHiringModeMessageUpdatesWarehouse(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeWarehouse = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos warehousePos = helper.absolutePos(relativeWarehouse);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeWarehouse, ModBlocks.blockHutWareHouse);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Courier Hiring Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S courier-hiring fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S courier-hiring fixture Town Hall did not create a block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S courier-hiring fixture Town Hall was not registered");

        final BlockEntity warehouseEntity = level.getBlockEntity(warehousePos);
        helper.assertTrue(warehouseEntity instanceof TileEntityColonyBuilding,
          "C2S courier-hiring fixture did not create a warehouse block entity");
        final TileEntityColonyBuilding warehouseHut = (TileEntityColonyBuilding) warehouseEntity;
        warehouseHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        warehouseHut.setBlueprintPath("craftsmanship/storage/warehouse1.blueprint");
        warehouseHut.setSchematicName("warehouse1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(warehouseHut, level);
        helper.assertTrue(registered instanceof BuildingWareHouse,
          "C2S courier-hiring fixture registered the wrong building: " + registered);
        final BuildingWareHouse warehouse = (BuildingWareHouse) registered;
        final CourierAssignmentModule courierModule = warehouse.getFirstModuleOccurance(CourierAssignmentModule.class);
        helper.assertTrue(courierModule != null,
          "C2S courier-hiring fixture did not register the warehouse courier module");
        helper.assertTrue(courierModule.getHiringMode() == HiringMode.DEFAULT,
          "C2S courier-hiring fixture did not start in DEFAULT mode");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S courier-hiring fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, CourierHiringModeMessage.class);
        helper.assertTrue(messageId > 0, "CourierHiringMode message was not registered");
        final int autoCommunicationId = 0x43484155;
        dispatchServerMessage(channel, server, owner, messageId, autoCommunicationId,
          new CourierHiringModeMessage(colony.getDimension(), colony.getID(), warehousePos,
            HiringMode.AUTO, BuildingModules.WAREHOUSE_COURIERS.getRuntimeID()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(courierModule.getHiringMode() == HiringMode.AUTO,
              "CourierHiringMode message did not enable AUTO mode");
            helper.assertTrue(!channel.hasPendingMessage(autoCommunicationId),
              "CourierHiringMode AUTO envelope remained in the split-packet cache");
            final int defaultCommunicationId = 0x43484144;
            dispatchServerMessage(channel, server, owner, messageId, defaultCommunicationId,
              new CourierHiringModeMessage(colony.getDimension(), colony.getID(), warehousePos,
                HiringMode.DEFAULT, BuildingModules.WAREHOUSE_COURIERS.getRuntimeID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(courierModule.getHiringMode() == HiringMode.DEFAULT,
                  "CourierHiringMode message did not restore DEFAULT mode");
                helper.assertTrue(!channel.hasPendingMessage(defaultCommunicationId),
                  "CourierHiringMode DEFAULT envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerQuarryHiringModeMessageUpdatesSimpleQuarry(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeMiner = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos minerPos = helper.absolutePos(relativeMiner);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeMiner, ModBlocks.blockSimpleQuarry);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Quarry Hiring Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S quarry-hiring fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S quarry-hiring fixture Town Hall did not create a block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S quarry-hiring fixture Town Hall was not registered");

        final BlockEntity quarryEntity = level.getBlockEntity(minerPos);
        helper.assertTrue(quarryEntity instanceof TileEntityColonyBuilding,
          "C2S quarry-hiring fixture did not create a Simple Quarry block entity");
        final TileEntityColonyBuilding quarryHut = (TileEntityColonyBuilding) quarryEntity;
        helper.assertTrue(StructurePacks.hasPack("Space Wars"),
          "C2S quarry-hiring fixture did not discover the Space Wars structure pack");
        quarryHut.setStructurePack(StructurePacks.getStructurePack("Space Wars"));
        quarryHut.setBlueprintPath("infrastructure/mineshafts/simplequarry1.blueprint");
        quarryHut.setSchematicName("simplequarry1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(quarryHut, level);
        helper.assertTrue(registered != null,
          "C2S quarry-hiring fixture could not register the Simple Quarry");
        final QuarryModule quarryModule = registered.getModule(BuildingModules.SIMPLE_QUARRY);
        helper.assertTrue(quarryModule != null,
          "C2S quarry-hiring fixture did not register the quarry module");
        helper.assertTrue(quarryModule.getHiringMode() == HiringMode.DEFAULT,
          "C2S quarry-hiring fixture did not start in DEFAULT mode");
        final BlockPos officePos = minerPos.east(5);
        level.setBlockAndUpdate(officePos, ModBlocks.blockHutMiner.defaultBlockState());
        final TileEntityColonyBuilding officeTile = (TileEntityColonyBuilding) level.getBlockEntity(officePos);
        officeTile.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        officeTile.setBlueprintPath("fundamentals/mine1.blueprint");
        officeTile.setSchematicName("mine1");
        final BuildingMiner office = (BuildingMiner) colony.getBuildingManager().addNewBuilding(officeTile, level);
        final ICitizenData quarrier = colony.getCitizenManager().spawnOrCreateCitizen(null, level, officePos.above());
        helper.assertTrue(quarrier != null && !quarryModule.assignCitizen(quarrier)
            && office.getModule(BuildingModules.QUARRIER_WORK).assignCitizen(quarrier), "Quarry accepted an untrained citizen or rejected a worker");
        final var job = quarrier.getJob(com.minecolonies.coremod.colony.jobs.JobQuarrier.class);
        helper.assertTrue(job != null && job.findQuarry() == null && quarryModule.assignCitizen(quarrier) && job.findQuarry() == registered,
          "Quarry assignment did not invalidate a prior lookup");
        final var saved = new net.minecraft.nbt.CompoundTag();
        quarryModule.serializeNBT(saved);
        helper.assertTrue(quarryModule.removeCitizen(quarrier) && job.findQuarry() == null, "Quarrier kept a detached station");
        final BlockPos cursor = new BlockPos(1, 2, 1);
        office.setProgressPos(cursor, BuildingStructureHandler.Stage.BUILD_SOLID);
        quarryModule.deserializeNBT(saved);
        helper.assertTrue(job.findQuarry() == registered && office.getProgress() != null && cursor.equals(office.getProgress().getA()),
          "Quarry restoration lost its assignment or mining progress");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S quarry-hiring fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, QuarryHiringModeMessage.class);
        helper.assertTrue(messageId > 0, "QuarryHiringMode message was not registered");
        final int autoCommunicationId = 0x51484155;
        dispatchServerMessage(channel, server, owner, messageId, autoCommunicationId,
          new QuarryHiringModeMessage(colony.getDimension(), colony.getID(), minerPos,
            HiringMode.AUTO, BuildingModules.SIMPLE_QUARRY.getRuntimeID()));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(quarryModule.getHiringMode() == HiringMode.AUTO,
              "QuarryHiringMode message did not enable AUTO mode");
            helper.assertTrue(!channel.hasPendingMessage(autoCommunicationId),
              "QuarryHiringMode AUTO envelope remained in the split-packet cache");
            final int defaultCommunicationId = 0x51484144;
            dispatchServerMessage(channel, server, owner, messageId, defaultCommunicationId,
              new QuarryHiringModeMessage(colony.getDimension(), colony.getID(), minerPos,
                HiringMode.DEFAULT, BuildingModules.SIMPLE_QUARRY.getRuntimeID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(quarryModule.getHiringMode() == HiringMode.DEFAULT,
                  "QuarryHiringMode message did not restore DEFAULT mode");
                helper.assertTrue(!channel.hasPendingMessage(defaultCommunicationId),
                  "QuarryHiringMode DEFAULT envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerAdjustSkillMessageUpdatesCreativeCitizen(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = new ServerPlayer(level.getServer(), level,
          new GameProfile(UUID.randomUUID(), "c2s-skill-player"))
        {
            @Override
            public boolean isSpectator()
            {
                return false;
            }

            @Override
            public boolean isCreative()
            {
                return true;
            }
        };
        level.getServer().getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND), owner);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Skill Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S skill fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S skill fixture did not create a Town Hall block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S skill fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 4, level, true);

        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S skill fixture could not create a live citizen");
        final int before = citizen.getCitizenSkillHandler().getLevel(Skill.Strength);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S skill fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, AdjustSkillCitizenMessage.class);
        helper.assertTrue(messageId > 0, "AdjustSkillCitizen message was not registered");
        final int communicationId = 0x534B494C;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new AdjustSkillCitizenMessage(colony.getDimension(), colony.getID(), citizen.getId(), 2, Skill.Strength));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(citizen.getCitizenSkillHandler().getLevel(Skill.Strength) == before + 2,
              "AdjustSkillCitizen message did not increment the Strength skill");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "AdjustSkillCitizen envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerResearchMessageStartsResearch(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        final BlockPos relativeTownHall = new BlockPos(2, 1, 2);
        final BlockPos relativeUniversity = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos universityPos = helper.absolutePos(relativeUniversity);
        for (int x = 0; x <= 12; x++)
        {
            for (int z = 0; z <= 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeUniversity, ModBlocks.blockHutUniversity);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        helper.assertTrue(!owner.isCreative(), "C2S research fixture owner remained creative");
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Research Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S research fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S research fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S research fixture Town Hall was not registered");

        final BlockEntity universityEntity = level.getBlockEntity(universityPos);
        helper.assertTrue(universityEntity instanceof TileEntityColonyBuilding,
          "C2S research fixture did not create a university block entity");
        final TileEntityColonyBuilding universityHut = (TileEntityColonyBuilding) universityEntity;
        universityHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        universityHut.setBlueprintPath("education/university1.blueprint");
        universityHut.setSchematicName("university1");
        final IBuilding registered = colony.getBuildingManager().addNewBuilding(universityHut, level);
        helper.assertTrue(registered instanceof BuildingUniversity,
          "C2S research fixture registered the wrong building: " + registered);
        final BuildingUniversity university = (BuildingUniversity) registered;
        helper.assertTrue(university.getBuildingLevel() >= 1,
          "C2S research fixture did not resolve its level-one blueprint");

        final ResourceLocation branch = new ResourceLocation(Constants.MOD_ID, "civilian");
        final ResourceLocation researchId = new ResourceLocation(Constants.MOD_ID, "civilian/ambition");
        final IGlobalResearch research = IGlobalResearchTree.getInstance().getResearch(branch, researchId);
        helper.assertTrue(research != null && research.canResearch(1, colony.getResearchManager().getResearchTree()),
          "C2S research fixture was not eligible to start");
        owner.getInventory().clearContent();
        owner.getInventory().setItem(0, new ItemStack(Items.DIAMOND));

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TryResearchMessage.class);
        helper.assertTrue(messageId > 0, "TryResearch message was not registered");
        final TryResearchMessage original = new TryResearchMessage(
          colony.getDimension(), colony.getID(), university.getID(), researchId, branch, false);
        final int communicationId = 0x43525352;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S research fixture has no running server");
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(1, () ->
        {
            final ILocalResearch localResearch = colony.getResearchManager().getResearchTree().getResearch(branch, researchId);
            helper.assertTrue(localResearch != null && localResearch.getState() == ResearchState.IN_PROGRESS,
              "C2S research message did not start the selected research");
            helper.assertTrue(owner.getInventory().countItem(Items.DIAMOND) == 0,
              "C2S research message did not consume the research cost");
            helper.assertTrue(colony.getResearchManager().getResearchTree().getResearchInProgress().size() == 1,
              "C2S research message did not register the selected research as in progress");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "C2S research envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerCreateColonyMessageCreatesColony(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 49152; offset <= 65536 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S colony fixture could not find an unclaimed colony position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 2; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 2; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S colony fixture Town Hall did not create a building block entity");
        helper.assertTrue(IColonyManager.getInstance().getIColonyByOwner(level, owner) == null,
          "C2S colony fixture owner unexpectedly already owns a colony");
        helper.assertTrue(IColonyManager.getInstance().isFarEnoughFromColonies(level, townHall),
          "C2S colony fixture position is not available for a new colony");

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, CreateColonyMessage.class);
        helper.assertTrue(messageId > 0, "CreateColony message was not registered");
        final CreateColonyMessage original = new CreateColonyMessage(
          townHall, false, "Fabric C2S Colony", Constants.DEFAULT_STYLE, "fundamentals/townhall1.blueprint");
        final int communicationId = 0x43434F4C;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S colony fixture has no running server");
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(1, () ->
        {
            final IColony colony = IColonyManager.getInstance().getIColonyByOwner(level, owner);
            helper.assertTrue(colony != null, "CreateColony message did not create an owner colony");
            helper.assertTrue("Fabric C2S Colony".equals(colony.getName()),
              "CreateColony message used the wrong colony name: " + colony.getName());
            final IBuilding registeredTownHall = colony.getBuildingManager().getBuilding(townHall);
            helper.assertTrue(registeredTownHall != null,
              "CreateColony message did not register the Town Hall building");
            final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) townHallEntity;
            helper.assertTrue(Constants.DEFAULT_STYLE.equals(hut.getPackName()),
              "CreateColony message did not select the requested structure pack");
            helper.assertTrue("fundamentals/townhall1.blueprint".equals(hut.getBlueprintPath()),
              "CreateColony message did not preserve the requested blueprint path");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "CreateColony envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerColonyDeleteOwnMessageDeletesOwnedColony(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 65536; offset <= 81920 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S colony-delete fixture could not find an unclaimed colony position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Colony Delete", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S colony-delete fixture colony was not created");
        helper.assertTrue(IColonyManager.getInstance().getIColonyByOwner(level, owner) == colony,
          "C2S colony-delete fixture did not register the owner colony");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S colony-delete fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ColonyDeleteOwnMessage.class);
        helper.assertTrue(messageId > 0, "ColonyDeleteOwn message was not registered");
        final int communicationId = 0x43444C54;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new ColonyDeleteOwnMessage());

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(IColonyManager.getInstance().getIColonyByOwner(level, owner) == null,
              "ColonyDeleteOwn message did not remove the owner colony");
            helper.assertTrue(IColonyManager.getInstance().getColonyByDimension(colony.getID(), colony.getDimension()) != colony,
              "ColonyDeleteOwn message left the deleted colony instance in the dimension manager");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "ColonyDeleteOwn envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTeleportToColonyHonorsFriendPermission(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 86016; offset <= 102400 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S teleport fixture could not find an unclaimed colony position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Teleport Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S teleport fixture colony was not created");

        final ServerPlayer traveler = makeNonCreativeServerPlayer(level);
        final BlockPos beforeTeleport = helper.absolutePos(new BlockPos(0, 3, 0));
        traveler.teleportTo(level, beforeTeleport.getX() + 0.5D, beforeTeleport.getY(),
          beforeTeleport.getZ() + 0.5D, 0.0F, 0.0F);

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S teleport fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TeleportToColonyMessage.class);
        helper.assertTrue(messageId > 0, "TeleportToColony message was not registered");
        final TeleportToColonyMessage message = new TeleportToColonyMessage(colony.getDimension(), colony.getID());
        final int deniedCommunicationId = 0x5450444E;
        dispatchServerMessage(channel, server, traveler, messageId, deniedCommunicationId, message);

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(traveler.blockPosition().distManhattan(beforeTeleport) <= 2,
              "Neutral player was teleported to a colony without friendship permission");
            helper.assertTrue(!channel.hasPendingMessage(deniedCommunicationId),
              "Denied TeleportToColony envelope remained in the split-packet cache");
            helper.assertTrue(colony.getPermissions().addPlayer(
                traveler.getGameProfile(), colony.getPermissions().getRankFriend()),
              "C2S teleport fixture could not add the traveler as a colony friend");

            final int allowedCommunicationId = 0x5450414C;
            dispatchServerMessage(channel, server, traveler, messageId, allowedCommunicationId,
              new TeleportToColonyMessage(colony.getDimension(), colony.getID()));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(traveler.blockPosition().distManhattan(townHall) <= 12,
                  "Friend TeleportToColony route did not move the player near the Town Hall");
                helper.assertTrue(!channel.hasPendingMessage(allowedCommunicationId),
                  "Allowed TeleportToColony envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerHireMercenarySpawnsColonyMercenaries(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 106496; offset <= 122880 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S mercenary fixture could not find an unclaimed colony position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        for (int x = relativeTownHall.getX() - 4; x <= relativeTownHall.getX() + 4; x++)
        {
            for (int z = relativeTownHall.getZ() - 4; z <= relativeTownHall.getZ() + 4; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Mercenary Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S mercenary fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S mercenary fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        final IBuilding registeredTownHall = colony.getBuildingManager().addNewBuilding(townHallHut, level);
        helper.assertTrue(registeredTownHall != null && colony.hasTownHall(),
          "C2S mercenary fixture did not register a Town Hall building");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S mercenary fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, HireMercenaryMessage.class);
        helper.assertTrue(messageId > 0, "HireMercenary message was not registered");
        final int communicationId = 0x484D4552;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new HireMercenaryMessage(colony.getDimension(), colony.getID()));

        helper.runAfterDelay(1, () ->
        {
            final List<EntityMercenary> mercenaries = level.getEntitiesOfClass(
              EntityMercenary.class, new AABB(townHall).inflate(64.0D));
            final long colonyMercenaries = mercenaries.stream()
              .filter(mercenary -> mercenary.getColony() == colony)
              .count();
            helper.assertTrue(colonyMercenaries >= 4,
              "HireMercenary message did not spawn the expected colony mercenaries: " + colonyMercenaries);
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "HireMercenary envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerInteractionMessagesReachCitizenHandler(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 123904; offset <= 140288 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S interaction fixture could not find an unclaimed colony position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final int townHallChunkX = townHall.getX() >> 4;
        final int townHallChunkZ = townHall.getZ() >> 4;
        level.setChunkForced(townHallChunkX, townHallChunkZ, true);
        level.getChunk(townHallChunkX, townHallChunkZ);
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 2; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 2; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        owner.teleportTo(townHall.getX() + 0.5D, townHall.getY() + 1.0D, townHall.getZ() + 0.5D);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Interaction Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S interaction fixture colony was not created");
        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S interaction fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S interaction fixture Town Hall was not registered");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        helper.runAfterDelay(2, () ->
        {
            helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, townHall.above()),
              "C2S interaction fixture Town Hall chunk is not entity-ticking");
            final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(null, level, townHall.above());
            helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
              "C2S interaction fixture could not create a live citizen");
            final Component key = Component.literal("fabric.test.interaction");
            final TestInteraction interaction = new TestInteraction(key);
            citizen.triggerInteraction(interaction);

            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S interaction fixture has no running server");
            final NetworkChannel channel = Network.getNetwork();
            final int responseMessageId = findMessageId(channel, InteractionResponse.class);
            final int closeMessageId = findMessageId(channel, InteractionClose.class);
            helper.assertTrue(responseMessageId > 0 && closeMessageId > 0,
              "Citizen interaction messages were not registered");
            final int responseCommunicationId = 0x49525452;
            dispatchServerMessage(channel, server, owner, responseMessageId, responseCommunicationId,
              new InteractionResponse(colony.getID(), citizen.getId(), colony.getDimension(), key, 0));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(interaction.responseTriggered,
                  "InteractionResponse message did not reach the citizen handler");
                helper.assertTrue(!channel.hasPendingMessage(responseCommunicationId),
                  "InteractionResponse envelope remained in the split-packet cache");
                final int closeCommunicationId = 0x49525443;
                dispatchServerMessage(channel, server, owner, closeMessageId, closeCommunicationId,
                  new InteractionClose(colony.getID(), citizen.getId(), colony.getDimension(), key));
                helper.startSequence().thenExecuteAfter(1, () ->
                {
                    helper.assertTrue(interaction.closed,
                      "InteractionClose message did not close the citizen handler");
                    helper.assertTrue(!channel.hasPendingMessage(closeCommunicationId),
                      "InteractionClose envelope remained in the split-packet cache");
                    level.setChunkForced(townHallChunkX, townHallChunkZ, false);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerClickGuiButtonTriggerCompletesAdvancement(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S GUI-trigger fixture has no running server");
        final ResourceLocation advancementId = new ResourceLocation(Constants.MOD_ID, "minecolonies/check_out_guide");
        final Advancement advancement = server.getAdvancements().getAdvancement(advancementId);
        helper.assertTrue(advancement != null, "C2S GUI-trigger advancement was not loaded: " + advancementId);
        final AdvancementProgress before = owner.getAdvancements().getOrStartProgress(advancement);
        helper.assertTrue(!before.isDone(), "C2S GUI-trigger advancement was already complete");

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, ClickGuiButtonTriggerMessage.class);
        helper.assertTrue(messageId > 0, "ClickGuiButtonTrigger message was not registered");
        final int communicationId = 0x434C4943;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new ClickGuiButtonTriggerMessage(WindowConstants.GUIDE_CONFIRM,
            Constants.MOD_ID + WindowConstants.GUIDE_RESOURCE_SUFFIX));

        helper.runAfterDelay(1, () ->
        {
            final AdvancementProgress progress = owner.getAdvancements().getOrStartProgress(advancement);
            helper.assertTrue(progress.isDone(),
              "ClickGuiButtonTrigger message did not complete the matching advancement criterion");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "ClickGuiButtonTrigger envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerOpenGuiWindowTriggerCompletesCriterion(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S GUI-open fixture has no running server");

        final String windowResource = Constants.MOD_ID + ":gametest/open_window";
        final OpenGuiWindowCriterionInstance criterionInstance =
          new OpenGuiWindowCriterionInstance(windowResource);
        final ResourceLocation advancementId = new ResourceLocation(Constants.MOD_ID, "gametest/open_gui_window");
        final Advancement advancement = new Advancement(
          advancementId,
          null,
          null,
          AdvancementRewards.EMPTY,
          Map.of("opened", new Criterion(criterionInstance)),
          new String[][]{{"opened"}},
          false);
        final AdvancementProgress before = owner.getAdvancements().getOrStartProgress(advancement);
        helper.assertTrue(!before.isDone(), "C2S GUI-open criterion was already complete");
        final CriterionTrigger.Listener<OpenGuiWindowCriterionInstance> listener =
          new CriterionTrigger.Listener<>(criterionInstance, advancement, "opened");
        AdvancementTriggers.OPEN_GUI_WINDOW.addPlayerListener(owner.getAdvancements(), listener);

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, OpenGuiWindowTriggerMessage.class);
        helper.assertTrue(messageId > 0, "OpenGuiWindowTrigger message was not registered");
        final int communicationId = 0x4F504547;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new OpenGuiWindowTriggerMessage(windowResource));

        helper.runAfterDelay(1, () ->
        {
            final AdvancementProgress progress = owner.getAdvancements().getOrStartProgress(advancement);
            helper.assertTrue(progress.isDone(),
              "OpenGuiWindowTrigger message did not complete the matching criterion");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "OpenGuiWindowTrigger envelope remained in the split-packet cache");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTransferRecipeTeachingMessageUpdatesFurnaceMenu(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final BlockPos buildingPos = helper.absolutePos(new BlockPos(2, 1, 2));
        final ContainerCraftingFurnace menu = new ContainerCraftingFurnace(
          1, owner.getInventory(), buildingPos, 0);
        owner.containerMenu = menu;
        helper.assertTrue(owner.containerMenu == menu,
          "C2S recipe-transfer fixture did not install the furnace crafting menu");

        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S recipe-transfer fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TransferRecipeCraftingTeachingMessage.class);
        helper.assertTrue(messageId > 0, "TransferRecipeCraftingTeaching message was not registered");
        final int communicationId = 0x54524654;
        dispatchServerMessage(channel, server, owner, messageId, communicationId,
          new TransferRecipeCraftingTeachingMessage(Map.of(0, new ItemStack(Items.COBBLESTONE)), false));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(owner.containerMenu == menu,
              "TransferRecipeCraftingTeaching message replaced the furnace crafting menu unexpectedly");
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.COBBLESTONE),
              "TransferRecipeCraftingTeaching message did not update the furnace input slot");
            helper.assertTrue(menu.getSlot(0).getItem().getCount() == 1,
              "TransferRecipeCraftingTeaching message did not normalize the furnace input count");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "TransferRecipeCraftingTeaching envelope remained in the split-packet cache");
            owner.closeContainer();
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerTransferRecipeTeachingMessageUpdatesCraftingMenus(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final BlockPos buildingPos = helper.absolutePos(new BlockPos(2, 1, 2));
        final MinecraftServer server = level.getServer();
        helper.assertTrue(server != null, "C2S recipe-transfer crafting fixture has no running server");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, TransferRecipeCraftingTeachingMessage.class);
        helper.assertTrue(messageId > 0, "TransferRecipeCraftingTeaching message was not registered");

        final ContainerCrafting compactMenu = new ContainerCrafting(1, owner.getInventory(), false, buildingPos, 0);
        owner.containerMenu = compactMenu;
        final Map<Integer, ItemStack> compactStacks = Map.of(
          0, new ItemStack(Items.APPLE),
          1, new ItemStack(Items.CARROT),
          3, new ItemStack(Items.WHEAT),
          4, new ItemStack(Items.POTATO));
        final int compactCommunicationId = 0x54524332;
        dispatchServerMessage(channel, server, owner, messageId, compactCommunicationId,
          new TransferRecipeCraftingTeachingMessage(compactStacks, false));

        helper.runAfterDelay(1, () ->
        {
            helper.assertTrue(compactMenu.getSlot(1).getItem().is(Items.APPLE),
              "Incomplete recipe transfer did not populate compact slot 0");
            helper.assertTrue(compactMenu.getSlot(2).getItem().is(Items.CARROT),
              "Incomplete recipe transfer did not populate compact slot 1");
            helper.assertTrue(compactMenu.getSlot(3).getItem().is(Items.WHEAT),
              "Incomplete recipe transfer did not map compact slot 2");
            helper.assertTrue(compactMenu.getSlot(4).getItem().is(Items.POTATO),
              "Incomplete recipe transfer did not map compact slot 3");
            helper.assertTrue(!channel.hasPendingMessage(compactCommunicationId),
              "Incomplete recipe-transfer envelope remained in the split-packet cache");

            final ContainerCrafting completeMenu = new ContainerCrafting(2, owner.getInventory(), true, buildingPos, 0);
            owner.containerMenu = completeMenu;
            final Map<Integer, ItemStack> completeStacks = Map.ofEntries(
              Map.entry(0, new ItemStack(Items.OAK_LOG)),
              Map.entry(1, new ItemStack(Items.BIRCH_LOG)),
              Map.entry(2, new ItemStack(Items.SPRUCE_LOG)),
              Map.entry(3, new ItemStack(Items.JUNGLE_LOG)),
              Map.entry(4, new ItemStack(Items.ACACIA_LOG)),
              Map.entry(5, new ItemStack(Items.DARK_OAK_LOG)),
              Map.entry(6, new ItemStack(Items.MANGROVE_LOG)),
              Map.entry(7, new ItemStack(Items.CHERRY_LOG)),
              Map.entry(8, new ItemStack(Items.CRIMSON_STEM)));
            final int completeCommunicationId = 0x54524333;
            dispatchServerMessage(channel, server, owner, messageId, completeCommunicationId,
              new TransferRecipeCraftingTeachingMessage(completeStacks, true));
            helper.startSequence().thenExecuteAfter(1, () ->
            {
                final net.minecraft.world.item.Item[] expected = {
                    Items.OAK_LOG, Items.BIRCH_LOG, Items.SPRUCE_LOG,
                    Items.JUNGLE_LOG, Items.ACACIA_LOG, Items.DARK_OAK_LOG,
                    Items.MANGROVE_LOG, Items.CHERRY_LOG, Items.CRIMSON_STEM};
                for (int slot = 0; slot < expected.length; slot++)
                {
                    helper.assertTrue(completeMenu.getSlot(slot + 1).getItem().is(expected[slot]),
                      "Complete recipe transfer did not populate crafting slot " + slot);
                }
                helper.assertTrue(!channel.hasPendingMessage(completeCommunicationId),
                  "Complete recipe-transfer envelope remained in the split-packet cache");
                owner.closeContainer();
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 200)
    public void clientToServerBuildRequestCreatesRepairWorkOrder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 16384; offset <= 32768 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S Builder fixture could not find an unclaimed colony position");
        final BlockPos relativeBuilder = new BlockPos(10, 1, 2);
        final BlockPos relativeCitizenSpawn = new BlockPos(10, 1, 2);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos builderPos = helper.absolutePos(relativeTownHall.offset(relativeBuilder.getX() - 2, 0, relativeBuilder.getZ() - 2));
        for (int x = relativeCitizenSpawn.getX() - 1; x <= relativeCitizenSpawn.getX() + 1; x++)
        {
            for (int z = relativeCitizenSpawn.getZ() - 1; z <= relativeCitizenSpawn.getZ() + 1; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        for (int x = relativeTownHall.getX() - 2; x <= relativeTownHall.getX() + 10; x++)
        {
            for (int z = relativeTownHall.getZ() - 2; z <= relativeTownHall.getZ() + 2; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        final BlockPos builderRelativePos = relativeTownHall.offset(relativeBuilder.getX() - 2, 0, relativeBuilder.getZ() - 2);
        helper.setBlock(builderRelativePos, ModBlocks.blockHutBuilder);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Builder Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S Builder fixture colony was not created");

        final BlockEntity townHallEntity = level.getBlockEntity(townHall);
        helper.assertTrue(townHallEntity instanceof TileEntityColonyBuilding,
          "C2S Builder fixture Town Hall did not create a building block entity");
        final TileEntityColonyBuilding townHallHut = (TileEntityColonyBuilding) townHallEntity;
        townHallHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHallHut.setBlueprintPath("fundamentals/townhall1.blueprint");
        townHallHut.setSchematicName("townhall1");
        helper.assertTrue(colony.getBuildingManager().addNewBuilding(townHallHut, level) != null,
          "C2S Builder fixture Town Hall was not registered");

        final BlockEntity builderEntity = level.getBlockEntity(builderPos);
        helper.assertTrue(builderEntity instanceof TileEntityColonyBuilding,
          "C2S Builder fixture did not create a Builder block entity");
        final TileEntityColonyBuilding builderHut = (TileEntityColonyBuilding) builderEntity;
        builderHut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        builderHut.setBlueprintPath("fundamentals/builder1.blueprint");
        builderHut.setSchematicName("builder1");
        final IBuilding registeredBuilder = colony.getBuildingManager().addNewBuilding(builderHut, level);
        helper.assertTrue(registeredBuilder instanceof BuildingBuilder,
          "C2S Builder fixture registered the wrong building implementation: " + registeredBuilder);
        helper.assertTrue(registeredBuilder.getBuildingLevel() >= 1,
          "C2S Builder fixture did not resolve a level-one Builder blueprint");
        final BuildingBuilder builder = (BuildingBuilder) registeredBuilder;
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCitizen(
          null, level, helper.absolutePos(relativeCitizenSpawn).above());
        helper.assertTrue(citizen != null && citizen.getEntity().isPresent(),
          "C2S Builder fixture could not create a live builder citizen");
        final WorkerBuildingModule workerModule = builder.getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == ModJobs.builder.get());
        helper.assertTrue(workerModule != null, "C2S Builder worker module was not registered");
        helper.assertTrue(workerModule.assignCitizen(citizen),
          "C2S Builder worker module rejected the citizen assignment");
        helper.assertTrue(citizen.getJob() instanceof JobBuilder,
          "C2S Builder assignment did not create the builder job");
        final JobBuilder job = citizen.getJob(JobBuilder.class);
        helper.assertTrue(job != null && !job.hasWorkOrder(),
          "C2S Builder job unexpectedly started with a work order");
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, townHall, 2, level, true);

        final IBuilding target = colony.getBuildingManager().getBuilding(townHall);
        helper.assertTrue(target != null && !target.hasWorkOrder(),
          "C2S Builder fixture target unexpectedly started with a work order");
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, BuildRequestMessage.class);
        helper.assertTrue(messageId > 0, "BuildRequest message was not registered");
        final BuildRequestMessage original = new BuildRequestMessage(
          colony.getDimension(), colony.getID(), townHall, BuildRequestMessage.Mode.REPAIR, builderPos);
        final int communicationId = 0x4255494C;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S Builder fixture has no running server");
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(1, () ->
        {
            final WorkOrderBuilding order = colony.getWorkManager().getWorkOrdersOfType(WorkOrderBuilding.class).stream()
              .filter(candidate -> candidate.getLocation().equals(townHall))
              .findFirst()
              .orElse(null);
            helper.assertTrue(order != null, "BuildRequest message did not create the Town Hall work order");
            helper.assertTrue(order.getWorkOrderType() == WorkOrderType.REPAIR,
              "BuildRequest message created the wrong work-order type: " + order.getWorkOrderType());
            helper.assertTrue(builderPos.equals(order.getClaimedBy()),
              "BuildRequest message did not assign the requested Builder position");
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "BuildRequest envelope remained in the split-packet cache");

            final int selectMessageId = findMessageId(channel, BuilderSelectWorkOrderMessage.class);
            helper.assertTrue(selectMessageId > 0, "BuilderSelectWorkOrder message was not registered");
            final BuilderSelectWorkOrderMessage selectOriginal = new BuilderSelectWorkOrderMessage(
              colony.getDimension(), colony.getID(), builderPos, order.getID());
            final int selectCommunicationId = 0x42554953;
            final SplitPacketMessage selectEnvelope = new SplitPacketMessage(
              selectCommunicationId, 0, true, selectMessageId, encode(selectOriginal));
            final FriendlyByteBuf selectPacket = new FriendlyByteBuf(
              Unpooled.wrappedBuffer(encode(selectEnvelope)));
            try
            {
                final MinecraftServer server = level.getServer();
                helper.assertTrue(server != null, "C2S Builder selection fixture has no running server");
                channel.getRawChannel().handleServerPacket(server, owner, selectPacket);
            }
            finally
            {
                selectPacket.release();
            }

            helper.startSequence().thenExecuteAfter(1, () ->
            {
                helper.assertTrue(job.hasWorkOrder() && job.getWorkOrder() == order,
                  "BuilderSelectWorkOrder message did not assign the selected work order to the citizen");
                helper.assertTrue(!channel.hasPendingMessage(selectCommunicationId),
                  "BuilderSelectWorkOrder envelope remained in the split-packet cache");
                helper.succeed();
            });
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void clientToServerDirectPlaceMessagePlacesTownHall(final GameTestHelper helper)
    {
        placeTownHall(helper, GameType.SURVIVAL, 32768);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = TEST_BATCH, timeoutTicks = 240)
    public void directPlacementKeepsTheItemInCreative(final GameTestHelper helper)
    {
        // The decoration test in the same batch claims the 65536 area
        // while the player's blueprint is being resolved asynchronously.
        placeTownHall(helper, GameType.CREATIVE, 163840);
    }

    private static void placeTownHall(final GameTestHelper helper, final GameType mode, final int start)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = start; offset <= start + 16384 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S direct-place fixture could not find an unclaimed Town Hall position");
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final ServerPlayer owner = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "direct-" + mode.getName()));
        level.getServer().getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND), owner);
        owner.setGameMode(mode);
        helper.assertTrue(owner.getAbilities().instabuild == (mode == GameType.CREATIVE), "Invalid direct placement game mode");
        final ItemStack townHallStack = new ItemStack(ModBlocks.blockHutTownHall.asItem());
        owner.getInventory().add(townHallStack.copy());
        owner.setPos(townHall.getX() + 2.5, townHall.getY(), townHall.getZ() + 0.5);
        owner.setNoGravity(true);
        // Keep this no-colony fixture isolated from concurrent colony-creation tests and resident for the async callback.
        final int townHallChunkX = townHall.getX() >> 4;
        final int townHallChunkZ = townHall.getZ() >> 4;
        for (int chunkX = townHallChunkX - 2; chunkX <= townHallChunkX + 2; chunkX++)
        {
            for (int chunkZ = townHallChunkZ - 2; chunkZ <= townHallChunkZ + 2; chunkZ++)
            {
                level.setChunkForced(chunkX, chunkZ, true);
                level.getChunk(chunkX, chunkZ);
            }
        }

        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, DirectPlaceMessage.class);
        helper.assertTrue(messageId > 0, "DirectPlace message was not registered");
        final BlockPos blocked = townHall.north();
        level.setBlockAndUpdate(blocked, Blocks.STONE.defaultBlockState());
        final int communicationId = 0x44504C43;
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        dispatchServerMessage(channel, level.getServer(), owner, messageId, communicationId + 1,
          new DirectPlaceMessage(state, blocked, townHallStack, Constants.DEFAULT_STYLE));
        dispatchServerMessage(channel, level.getServer(), owner, messageId, communicationId + 2,
          new DirectPlaceMessage(state, townHall.south(), new ItemStack(Items.COBBLESTONE)));
        dispatchServerMessage(channel, level.getServer(), owner, messageId, communicationId + 3,
          new DirectPlaceMessage(state, townHall.above(), townHallStack, Constants.DEFAULT_STYLE));
        level.setBlockAndUpdate(townHall.above(), Blocks.GLASS.defaultBlockState());
        final DirectPlaceMessage original = new DirectPlaceMessage(state, townHall, townHallStack);
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S direct-place fixture has no running server");
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        helper.runAfterDelay(160, () ->
        {
            helper.assertTrue(level.getBlockState(blocked).is(Blocks.STONE) && level.getBlockState(townHall.above()).is(Blocks.GLASS)
                && !level.getBlockState(townHall.south()).is(ModBlocks.blockHutTownHall),
              "Direct placement overwrote an occupied position, a newer change or used the wrong item");
            helper.assertTrue(level.getBlockState(townHall).getBlock() == ModBlocks.blockHutTownHall,
              "DirectPlace did not place the Town Hall at " + townHall + " in " + mode
                + " (owner=" + owner.position() + ", state=" + level.getBlockState(townHall)
                + ", colony=" + IColonyManager.getInstance().getColonyByPosFromWorld(level, townHall) + ")");
            final BlockEntity blockEntity = level.getBlockEntity(townHall);
            helper.assertTrue(blockEntity instanceof TileEntityColonyBuilding,
              "DirectPlace message did not create the Town Hall block entity");
            final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) blockEntity;
            helper.assertTrue(Constants.DEFAULT_STYLE.equals(hut.getPackName()),
              "DirectPlace message did not preserve the selected structure pack");
            helper.assertTrue("fundamentals/townhall1.blueprint".equals(hut.getBlueprintPath()),
              "DirectPlace message did not resolve the Town Hall blueprint path: " + hut.getBlueprintPath());
            helper.assertTrue(owner.getInventory().countItem(ModBlocks.blockHutTownHall.asItem()) == (mode == GameType.CREATIVE ? 1 : 0),
              "Wrong Town Hall item count in " + mode.getName());
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "DirectPlace envelope remained in the split-packet cache");
            for (int x = townHallChunkX - 2; x <= townHallChunkX + 2; x++)
            {
                for (int z = townHallChunkZ - 2; z <= townHallChunkZ + 2; z++) level.setChunkForced(x, z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_decoration", timeoutTicks = 240)
    public void clientToServerDecorationBuildRequestCreatesWorkOrder(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery was interrupted");
        final ServerLevel level = helper.getLevel();
        BlockPos relativeTownHall = null;
        for (int offset = 196608; offset <= 212992 && relativeTownHall == null; offset += 256)
        {
            final BlockPos candidate = new BlockPos(offset, 1, offset);
            if (IColonyManager.getInstance().isFarEnoughFromColonies(level, helper.absolutePos(candidate)))
            {
                relativeTownHall = candidate;
            }
        }
        helper.assertTrue(relativeTownHall != null,
          "C2S decoration fixture could not find an unclaimed colony position");
        final BlockPos relativeDecoration = relativeTownHall.offset(1, 0, 0);
        final BlockPos townHall = helper.absolutePos(relativeTownHall);
        final BlockPos decoration = helper.absolutePos(relativeDecoration);
        helper.setBlock(relativeTownHall, ModBlocks.blockHutTownHall);
        helper.setBlock(relativeDecoration.below(), Blocks.STONE);

        final ServerPlayer owner = makeNonCreativeServerPlayer(level, "decoration-owner");
        owner.setPos(townHall.getX() + 0.5, townHall.getY() + 2, townHall.getZ() + 0.5);
        owner.setNoGravity(true);
        final IColony colony = IColonyManager.getInstance().createColony(
          level, townHall, owner, "Fabric C2S Decoration Colony", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null, "C2S decoration fixture colony was not created");
        // Keep the far-away blueprint footprint resident while the async server callback validates it.
        final int decorationChunkX = decoration.getX() >> 4;
        final int decorationChunkZ = decoration.getZ() >> 4;
        final List<net.minecraft.world.level.ChunkPos> forced = new ArrayList<>();
        final Runnable release = () ->
        {
            for (final var pos : forced) level.setChunkForced(pos.x, pos.z, false);
            forced.clear();
        };
        helper.runAfterDelay(220, release);
        for (int chunkX = decorationChunkX - 2; chunkX <= decorationChunkX + 2; chunkX++)
        {
            for (int chunkZ = decorationChunkZ - 2; chunkZ <= decorationChunkZ + 2; chunkZ++)
            {
                if (level.setChunkForced(chunkX, chunkZ, true)) forced.add(new net.minecraft.world.level.ChunkPos(chunkX, chunkZ));
                level.getChunk(chunkX, chunkZ);
            }
        }
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, decoration, 2, level, true);
        helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromDim(level.dimension(), decoration) == colony,
          "C2S decoration fixture target was not inside the owner colony");
        helper.assertTrue(colony.getPermissions().hasPermission(owner, Action.MANAGE_HUTS),
          "C2S decoration fixture owner did not receive Manage Huts permission");

        final String blueprintPath = "fundamentals/townhall1.blueprint";
        final NetworkChannel channel = Network.getNetwork();
        final int messageId = findMessageId(channel, DecorationBuildRequestMessage.class);
        helper.assertTrue(messageId > 0, "DecorationBuildRequest message was not registered");
        final DecorationBuildRequestMessage original = new DecorationBuildRequestMessage(
          WorkOrderType.BUILD, decoration, Constants.DEFAULT_STYLE, blueprintPath,
          level.dimension(), Rotation.CLOCKWISE_90, true, BlockPos.ZERO);
        final int communicationId = 0x4445434F;
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(original));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            final MinecraftServer server = level.getServer();
            helper.assertTrue(server != null, "C2S decoration fixture has no running server");
            channel.getRawChannel().handleServerPacket(server, owner, packet);
        }
        finally
        {
            packet.release();
        }

        // The blueprint is resolved on the I/O executor. Wait for the server callback.
        helper.succeedWhen(() ->
        {
            final WorkOrderDecoration order = colony.getWorkManager().getWorkOrdersOfType(WorkOrderDecoration.class).stream()
              .filter(candidate -> candidate.getLocation().equals(decoration))
              .findFirst()
              .orElse(null);
            helper.assertTrue(order != null,
              "DecorationBuildRequest message did not create the decoration work order");
            helper.assertTrue(order.getMeasuredBounds() != null && !order.getMeasuredBounds().getA().equals(order.getMeasuredBounds().getB()),
              "The loaded work order discarded its measured footprint");
            helper.assertTrue(order.getWorkOrderType() == WorkOrderType.BUILD,
              "DecorationBuildRequest message created the wrong work-order type: " + order.getWorkOrderType());
            helper.assertTrue(Constants.DEFAULT_STYLE.equals(order.getStructurePack()),
              "DecorationBuildRequest message used the wrong structure pack: " + order.getStructurePack());
            helper.assertTrue(blueprintPath.equals(order.getStructurePath()),
              "DecorationBuildRequest message used the wrong blueprint path: " + order.getStructurePath());
            helper.assertTrue(order.getRotation() == Rotation.CLOCKWISE_90.ordinal(),
              "DecorationBuildRequest message lost the requested rotation: " + order.getRotation());
            helper.assertTrue(order.isMirrored(), "DecorationBuildRequest message lost the mirror flag");
            helper.assertTrue(order.getTargetLevel() == 1,
              "DecorationBuildRequest message created the wrong target level: " + order.getTargetLevel());
            helper.assertTrue(!channel.hasPendingMessage(communicationId),
              "DecorationBuildRequest envelope remained in the split-packet cache");
            release.run();
        });
    }

    private static Player makeNonCreativeResearchPlayer(final ServerLevel level, final BlockPos position)
    {
        return new Player(level, position, 0.0F,
          new GameProfile(UUID.randomUUID(), "research-test-player"))
        {
            @Override
            public boolean isSpectator()
            {
                return false;
            }

            @Override
            public boolean isCreative()
            {
                return false;
            }

            @Override
            public void displayClientMessage(final net.minecraft.network.chat.Component message, final boolean overlay)
            {
            }

            @Override
            public void playNotifySound(final net.minecraft.sounds.SoundEvent sound, final net.minecraft.sounds.SoundSource source,
              final float volume, final float pitch)
            {
            }
        };
    }

    private static int countItem(final AbstractEntityCitizen citizen, final net.minecraft.world.item.Item item)
    {
        int count = 0;
        for (int slot = 0; slot < citizen.getInventoryCitizen().getSlots(); slot++)
        {
            final ItemStack stack = citizen.getInventoryCitizen().getStackInSlot(slot);
            if (stack.is(item))
            {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static int countItem(final IBuilding building, final net.minecraft.world.item.Item item)
    {
        return building.getHandlers().stream()
          .mapToInt(handler -> InventoryUtils.getItemCountInItemHandler(handler, stack -> stack.is(item)))
          .sum();
    }

    private static ServerPlayer makeNonCreativeServerPlayer(final ServerLevel level)
    {
        return makeNonCreativeServerPlayer(level, "c2s-research-player");
    }

    private static ServerPlayer makeNonCreativeServerPlayer(final ServerLevel level, final String playerName)
    {
        final ServerPlayer player = new ServerPlayer(level.getServer(), level,
          new GameProfile(UUID.randomUUID(), playerName))
        {
            @Override
            public boolean isSpectator()
            {
                return false;
            }

            @Override
            public boolean isCreative()
            {
                return false;
            }
        };
        level.getServer().getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND), player);
        return player;
    }

    private static boolean isMessageRegistered(final NetworkChannel channel, final Class<? extends IMessage> messageClass)
    {
        return findMessageId(channel, messageClass) > 0;
    }

    private static int findMessageId(final NetworkChannel channel, final Class<? extends IMessage> messageClass)
    {
        for (final Map.Entry<Integer, NetworkChannel.NetworkingMessageEntry<?>> entry : channel.getMessagesTypes().entrySet())
        {
            if (messageClass.isInstance(entry.getValue().getCreator().get()))
            {
                return entry.getKey();
            }
        }
        return -1;
    }

    private static byte[] encode(final IMessage message)
    {
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            message.toBytes(buffer);
            final byte[] bytes = new byte[buffer.readableBytes()];
            buffer.getBytes(buffer.readerIndex(), bytes);
            return bytes;
        }
        finally
        {
            buffer.release();
        }
    }

    private static <T extends IMessage> T decode(final byte[] payload, final Supplier<T> messageFactory)
    {
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(payload));
        try
        {
            final T message = messageFactory.get();
            message.fromBytes(buffer);
            return message;
        }
        finally
        {
            buffer.release();
        }
    }

    private static <T extends IMessage> void assertClientBoundRoundTrip(final GameTestHelper helper,
                                                                         final T original,
                                                                         final Supplier<T> messageFactory,
                                                                         final String messageName)
    {
        final byte[] payload = encode(original);
        final T decoded = decode(payload, messageFactory);
        helper.assertTrue(Arrays.equals(payload, encode(decoded)),
          messageName + " changed during its client-bound codec round-trip");
        helper.assertTrue(decoded.getExecutionSide() == LogicalSide.CLIENT,
          messageName + " no longer targets the client logical side");
    }

    private static void assertClientBoundDispatchQueued(final GameTestHelper helper,
                                                         final NetworkChannel channel,
                                                         final IMessage message,
                                                         final int communicationId)
    {
        helper.assertTrue(message.getExecutionSide() != LogicalSide.SERVER,
          message.getClass().getSimpleName() + " is not valid for client-side dispatch");
        final int messageId = findMessageId(channel, message.getClass());
        helper.assertTrue(messageId > 0,
          message.getClass().getSimpleName() + " has no registered inner network id");

        final List<Runnable> clientWork = new ArrayList<>();
        final FriendlyByteBuf envelope = new FriendlyByteBuf(Unpooled.wrappedBuffer(
          encode(new SplitPacketMessage(communicationId, 0, true, messageId, encode(message)))));
        try
        {
            channel.getRawChannel().handleClient(envelope, clientWork::add);
        }
        finally
        {
            envelope.release();
        }

        helper.assertTrue(clientWork.size() == 1,
          message.getClass().getSimpleName() + " did not enqueue exactly one client handler");
        helper.assertTrue(!channel.hasPendingMessage(communicationId),
          message.getClass().getSimpleName() + " remained in the split-packet cache after dispatch");
        // The callback is deliberately not invoked: these fixtures cover headless transport, not client behavior.
        clientWork.clear();
    }

    private static <T extends IMessage> void assertClientBoundBufferedRoundTrip(final GameTestHelper helper,
                                                                                 final T original,
                                                                                 final Supplier<T> messageFactory,
                                                                                 final String bufferFieldName,
                                                                                 final String messageName)
    {
        T decoded = null;
        try
        {
            final byte[] payload = encode(original);
            helper.assertTrue(Arrays.equals(payload, encode(original)),
              messageName + " changed when its server payload was encoded more than once");
            decoded = decode(payload, messageFactory);
            helper.assertTrue(Arrays.equals(payload, encode(decoded)),
              messageName + " changed during its client-bound payload round-trip");
            helper.assertTrue(Arrays.equals(payload, encode(decoded)),
              messageName + " changed when its decoded payload was encoded more than once");
            helper.assertTrue(decoded.getExecutionSide() == LogicalSide.CLIENT,
              messageName + " no longer targets the client logical side");
        }
        finally
        {
            if (bufferFieldName != null)
            {
                releaseMessageBuffer(original, bufferFieldName);
                if (decoded != null) releaseMessageBuffer(decoded, bufferFieldName);
            }
        }
    }

    private static void releaseMessageBuffer(final IMessage message, final String bufferFieldName)
    {
        try
        {
            final java.lang.reflect.Field bufferField = message.getClass().getDeclaredField(bufferFieldName);
            bufferField.setAccessible(true);
            final FriendlyByteBuf buffer = (FriendlyByteBuf) bufferField.get(message);
            if (buffer != null)
            {
                buffer.release();
            }
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new IllegalStateException("Could not release test buffer for " + message.getClass().getSimpleName(), exception);
        }
    }

    private static void dispatchServerMessage(final NetworkChannel channel, final MinecraftServer server,
      final ServerPlayer player, final int messageId, final int communicationId, final IMessage message)
    {
        final SplitPacketMessage envelope = new SplitPacketMessage(
          communicationId, 0, true, messageId, encode(message));
        final FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(encode(envelope)));
        try
        {
            channel.getRawChannel().handleServerPacket(server, player, packet);
        }
        finally
        {
            packet.release();
        }
    }

    private static final class TestInteraction extends StandardInteraction
    {
        private boolean responseTriggered;
        private boolean closed;

        private TestInteraction(final Component inquiry)
        {
            super(inquiry, ChatPriority.CHITCHAT);
        }

        @Override
        public void onServerResponseTriggered(final int responseId, final Player player, final ICitizenData data)
        {
            responseTriggered = true;
        }

        @Override
        public void onClosed()
        {
            closed = true;
        }
    }

    private static final class PriorityProbeEvent extends Event
    {
    }

    private static final class TestMinerAI extends EntityAIStructureMiner
    {
        private TestMinerAI(final JobMiner job)
        {
            super(job);
        }

        private boolean refusedBreak(final BlockPos target, final BlockPos stand, final AtomicBoolean attempted)
        {
            return mineBlock(target, stand, true, true, () -> attempted.set(true));
        }

        private void collect(final ItemStack drop)
        {
            collectDrop(drop);
        }

        private void mine(final BlockPos target, final BlockPos stand)
        {
            blockToMine = target;
            workFrom = stand;
            doMining();
        }
    }

    private static String getBuilderPlannerDebugSummary(final Object workAI)
    {
        Class<?> type = workAI.getClass();
        while (type != null)
        {
            try
            {
                final java.lang.reflect.Method method = type.getDeclaredMethod("getWorkPlannerDebugSummary");
                method.setAccessible(true);
                return String.valueOf(method.invoke(workAI));
            }
            catch (final NoSuchMethodException ignored)
            {
                type = type.getSuperclass();
            }
            catch (final ReflectiveOperationException exception)
            {
                return "diagnostic unavailable: " + exception;
            }
        }
        return "diagnostic unavailable for " + workAI.getClass().getName();
    }

    private static final class TestBuilderAI extends EntityAIStructureBuilder
    {
        private TestBuilderAI(final JobBuilder job)
        {
            super(job);
        }

        private void attach(final BuildingStructureHandler<JobBuilder, BuildingBuilder> handler)
        {
            super.setStructurePlacer(handler);
        }

        private void step()
        {
            structureStep();
        }

        private void tickState()
        {
            super.tick();
        }

        private void setWorkFrom(final BlockPos position)
        {
            workFrom = position;
        }

        private String getPlannerDebugSummary()
        {
            return getWorkPlannerDebugSummary();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerTestBuilderWorkOrderMapping()
    {
        try
        {
            final java.lang.reflect.Field mappingField = com.minecolonies.coremod.colony.workorders.AbstractWorkOrder.class
              .getDeclaredField("nameToClassBiMap");
            mappingField.setAccessible(true);
            final java.util.Map mappings = (java.util.Map) mappingField.get(null);
            mappings.putIfAbsent("fabric_test_builder", new com.minecolonies.api.util.Tuple<>(
              TestBuilderWorkOrder.class, com.minecolonies.coremod.colony.workorders.view.WorkOrderBuildingView.class));
        }
        catch (final ReflectiveOperationException exception)
        {
            throw new IllegalStateException("Could not register the isolated GameTest work-order mapping", exception);
        }
    }

    public static final class TestBuilderWorkOrder extends WorkOrderBuilding
    {
        private static Blueprint blueprintForReload;
        private java.util.concurrent.CompletableFuture<Blueprint> pending;
        private int reads;
        private boolean invalid;
        private int removals;
        private Blueprint blueprint;

        @Override
        public boolean isValid(final IColony colony)
        {
            return !invalid && super.isValid(colony);
        }

        @Override
        public void onRemoved(final IColony colony)
        {
            ++removals;
            super.onRemoved(colony);
        }

        public TestBuilderWorkOrder()
        {
            blueprint = blueprintForReload;
        }

        private TestBuilderWorkOrder(final Blueprint blueprint)
        {
            this.blueprint = blueprint;
            blueprintForReload = blueprint;
        }

        @Override
        public java.util.concurrent.Future<Blueprint> getBlueprintFuture()
        {
            ++reads;
            return pending != null ? pending : java.util.concurrent.CompletableFuture.completedFuture(blueprint);
        }
    }

    private static class InheritedPriorityProbe
    {
        private final StringBuilder invocationOrder;

        private InheritedPriorityProbe(final StringBuilder invocationOrder)
        {
            this.invocationOrder = invocationOrder;
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public void inheritedHigh(final PriorityProbeEvent event)
        {
            append("inherited-high");
        }

        protected final void append(final String value)
        {
            if (invocationOrder.length() > 0) invocationOrder.append('|');
            invocationOrder.append(value);
        }
    }

    private static final class PriorityProbe extends InheritedPriorityProbe
    {
        private PriorityProbe(final StringBuilder invocationOrder)
        {
            super(invocationOrder);
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void highest(final PriorityProbeEvent event)
        {
            append("highest");
        }

        @SubscribeEvent
        public void normal(final PriorityProbeEvent event)
        {
            append("normal");
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public void low(final PriorityProbeEvent event)
        {
            append("low");
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void lowest(final PriorityProbeEvent event)
        {
            append("lowest");
        }
    }

    private static final class CancellableGameplayEventsProbe
    {
        private boolean pickup;
        private boolean toss;
        private boolean trample;
        private boolean spawn;

        @SubscribeEvent(receiveCanceled = true)
        public void onPickup(final EntityItemPickupEvent event)
        {
            pickup = true;
            event.setCanceled(true);
        }

        @SubscribeEvent(receiveCanceled = true)
        public void onToss(final ItemTossEvent event)
        {
            toss = true;
            event.setCanceled(true);
        }

        @SubscribeEvent(receiveCanceled = true)
        public void onTrample(final BlockEvent.FarmlandTrampleEvent event)
        {
            trample = true;
            event.setCanceled(true);
        }

        @SubscribeEvent(receiveCanceled = true)
        public void onSpawn(final MobSpawnEvent.PositionCheck event)
        {
            spawn = true;
            event.setResult(Event.Result.DENY);
        }
    }

    private static final class OpeningDataMenu extends AbstractContainerMenu
    {
        private final int openingData;

        private OpeningDataMenu(final int windowId, final int openingData)
        {
            super(MenuType.CRAFTING, windowId);
            this.openingData = openingData;
        }

        @Override
        public boolean stillValid(final Player player)
        {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(final Player player, final int slot)
        {
            return ItemStack.EMPTY;
        }
    }
}
