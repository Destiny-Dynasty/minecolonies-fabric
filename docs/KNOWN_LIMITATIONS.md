# Known limitations

## 2026-12-27 · Fabric 1.0.23-port

See [save and migration considerations](performance/1.0.23/REVISION.md) before upgrading existing colonies. This includes scoreboard keys, citizen identities adopted from legacy saves and family links with incomplete grave data. [Local performance measurements](PERFORMANCE_1.0.23.md) cover controlled scenes. Hosted workloads, third-party inventories and other mod combinations still need their own checks. The historical entries below describe earlier builds.

## 2026-10-22 courier pickups (1.0.20)

Routine pickups now require collectible surplus and share a fixed 400-tick
production window, persisted with the building. Priority 10+ remains immediate.
Actual trip reduction awaits hosted observation; see `COURIER_PICKUP_BATCHING.md`.
The distribution is compiled without running the historical test suite.

## 2026-10-20 navigation follow-up (1.0.19)

The new citizen diagnostic filter increases the server schema from 93 to 94.
Repeated zero-progress targeted paths now back off and fractional support and
headroom handling are corrected. The 149/12 suite below is the 1.0.18 baseline,
not a run of this follow-up. The actual hosted movement/retry-rate improvement
remains to be observed after deploying 1.0.19 and restarting. See
`PATHFINDING_NO_PROGRESS.md` for scope and diagnostic settings.

## 2026-10-20 configuration and adapter audit

The full original configuration is now persisted, validated and synchronized:
93 MineColonies server options (86 original plus seven port AI controls), five
client, two common and fifteen Structurize server options. File edits require
restart. See `CONFIGURATION_PARITY.md` and its source-comparison artifact.

The final suite passed 149/149 required GameTests and 12/12 JUnit tests. A real
distribution client on Fabric Loader 0.19.5 verified server authority, local-only
preferences, disconnect restoration and unchanged local TOML hashes. This
updates the earlier automated baseline; it does not turn historical visual
observations or optional integrations into verified live-client behavior.

The inventory bridge covers vanilla `Container` objects and the port's explicit
providers. Arbitrary third-party storage exposing only Fabric Transfer API is
outside this bridge's current compatibility surface. The retained event bus is
an adapter for this port's callers, rather than a general Forge mod API.

## Solid substitution regression corrected (2026-10-03)

Creative `Construido`/`Pretty` now uses the official 1.20.1 world-generation
surface rules and flat-world layers to replace solid placeholders. Virtual
blueprint blocks describe surrounding depth; they are never returned as the
replacement itself. `Colocar esquema`/`Complete` intentionally retains raw
markers, matching upstream. Existing suitable terrain remains preserved.

Previously placed markers are not automatically repaired. A read-only profile
region snapshot contained 3,199 markers across the region, without attribution
to individual placement modes. The profile save was not modified.

Official baseline: Structurize commit
`8bf1f636105ecd0dac69846fa71e78c4b11cbafd`. Historical audit evidence:
`logs/solid-substitution-profile-audit-20261003.json` and
`logs/solid-substitution-readonly-audit-20261003.json`.

## Confirmed technical limitations

- Builds before the 2026-10-03 claim-persistence fix did not serialize Fabric
  chunk claims or queued updates. Already-lost arbitrary/manual claims cannot
  be recovered from colony NBT or legacy colony backups. The new version
  rebuilds inferable Town Hall/building areas once, and persists future claims
  and unclaims normally. This is historical data loss, not a restriction on
  creating or saving new claims.

- MineColonies entity types currently have no registered Minecraft DataFixer
  schemas in the official Forge 1.20.1 source or the modern Fabric reference.
  Client/server startup therefore reports `No data fixer registered for
  minecolonies:<entity>` for the custom entities. The Fabric port preserves
  that upstream behavior rather than inventing migration schemas; existing
  saves that require entity-version migration are not covered yet.
- Fabric datagen is reproducible for the full registered provider set: 37
  providers generate 3,576 resources, including 967 JSON files, 2,609
  citizen/raider icons and the native MineColonies plus conventional `c:`
  tags. The previous upstream generated snapshot remains only as an audit
  baseline and is not a runtime resource root.
- Entity icons are generated in the dedicated-server datagen environment with
  headless Java2D/ImageIO rather than Minecraft's client-only `NativeImage`.
  The implementation preserves the upstream 8x8 head crop, 16x16 output and
  darkened border; byte-for-byte PNG identity with the Forge NativeImage
  implementation is not promised.
- MineColonies' JEI recipe/transfer integration and JourneyMap Fabric API
  integration, plus Domum Ornamentum's Architect's Cutter JEI integration,
  are now included and compile against optional, compile-only APIs. The APIs
  are not bundled and neither JEI nor JourneyMap is required to launch the
  mods. Build/package validation does not prove their live-client rendering,
  recipe transfer, ghost-slot, map-overlay or waypoint behavior; those remain
  for the deferred client pass.
- An earlier instruction deferred live-client and in-game confirmations during
  the initial automated port. The 2026-10-20 request explicitly authorizes a
  general comparison and verification. The remaining manual visual pass should
  revisit historical observations of overlapping citizen-dialogue sounds and a missing citizen
  interaction window, the earlier Town Hall/colony-selection anomaly (Colony 1
  was deleted during testing, so its original state is unavailable),
  construction-hologram drift while moving, visible BlockUI translations and
  the Structurize switch-pack icon. These are not verified fixes.
- The command/entity smoke test summons a citizen without a colony only to
  exercise registration, entity construction and serialization. The upstream
  `CitizenColonyHandler` intentionally removes that isolated citizen on the
  next load, so this does not validate colony-backed citizen persistence.
- The Fabric GameTest now covers server-side Colonial Town Hall creation,
  ownership permissions, blueprint lookup, the real C2S `BuildRequestMessage`
  repair and `BuilderSelectWorkOrderMessage` selection routes, the real C2S
  `DirectPlaceMessage` Town Hall placement route with item consumption and
  blueprint resolution, and the real C2S `DecorationBuildRequestMessage`
  route with asynchronous blueprint resolution and decoration work-order
  registration, the real C2S `PlantationFieldBuildRequestMessage` route with
  asynchronous plantation work-order creation/removal, and the real C2S
  rally-banner toggle/removal routes with serialized Guard Tower locations;
  the real C2S `HutRenameMessage` building-name mutation route,
  and the real C2S colony name/structure/texture style mutation routes,
  plus the real C2S deconstructed-building style route,
  and the real C2S FarmField registration, seed and radius routes,
  builder
  work-order registration, live `JobBuilder` assignment and work-order claim
  selection, colony NBT
  round-trip, residence registration with a citizen-home relationship, and
  miner work-order registration with live `JobMiner` claim selection, plus
  farmer field registration with live `JobFarmer` assignment and Guard Tower
  registration with live `JobKnight` assignment and guard-roster persistence,
  plus a focused real `EntityAIKnight`/`KnightCombatAI` autonomous
  nearby-target-search/hostile-hit cycle and registered-chest sword retrieval
  path, and
  `RaidManager` eligibility/barbarian-event registration and the real horde
  spawn plus event-lifecycle transition, including the short-range registered
  raider `AttackMoveAI` target-selection/damage path against a live citizen,
  the `RaiderWalkAI` direct-target fallback when waypoints are empty and a
  real guard-versus-barbarian target-selection/damage path.
  It also covers server-side warehouse/courier registration, live
  `JobDeliveryman` assignment, warehouse access and the three logistics
  resolver registrations.
  A focused Crusher fixture also loads a real custom cobblestone-to-gravel
  recipe, assigns `JobCrusher` and verifies `EntityAIWorkCrusher` input
  consumption, gravel output and daily-limit accounting.
  A focused Stonemason fixture also loads the custom cobblestone-and-sand-to-
  sandstone recipe, assigns `JobStonemason`/`EntityAIWorkStonemason`, resolves
  a building-origin request through the private worker resolver and verifies
  exact input consumption plus sandstone output. Asynchronous Stonemason
  scheduling, GUI interaction and broader delivery/work-cycle behavior remain
  uncovered.
  A focused Stone Smeltery fixture registers a placed vanilla Furnace through
  the `BlockState` overload, assigns the live smeltery worker/AI, runs a
  cobblestone-to-stone furnace request with deterministic fuel and verifies
  vanilla output retrieval/delivery. GUI rendering, longer asynchronous
  scheduling and broader delivery/work-cycle behavior remain uncovered.
  A companion Smeltery fixture registers a vanilla Furnace, assigns
  `JobSmelter`/`EntityAIWorkSmelter`, follows the normal public parent/child
  request chain through `PublicWorkerCraftingProductionResolver` and verifies
  raw-iron input, deterministic fuel consumption and iron-ingot retrieval.
  GUI rendering, longer scheduling and broader delivery behavior remain
  uncovered.
  A companion Cook fixture registers a vanilla Furnace, assigns
  `JobCook`/`EntityAIWorkCook`, seeds a beef request with deterministic
  dried-kelp-block fuel and verifies raw-food/fuel consumption plus cooked-beef
  retrieval. GUI rendering, broader recipe selection and longer scheduling
  remain uncovered.
  A companion Baker fixture registers a vanilla Furnace, assigns
  `JobBaker`/`EntityAIWorkBaker`, loads the generated bread furnace recipe,
  seeds bread dough with deterministic dried-kelp-block fuel and verifies
  raw-input/fuel consumption plus bread retrieval. GUI rendering, broader
  recipe selection and longer scheduling remain uncovered.
  A companion Cook Assistant fixture raises the Cook to level three, assigns
  `JobCookAssistant`/`EntityAIWorkCookAssistant`, verifies runtime vanilla
  furnace-recipe routing through the public worker resolver, consumes beef and
  deterministic fuel, observes `isCooking` and verifies cooked-beef delivery.
  GUI rendering, broader recipe selection and longer scheduling remain
  uncovered.
  A complete registry fixture instantiates all 25 current MineColonies custom
  entity types and exercises their NBT reload behavior. The two upstream
  non-persistent projectile types are expected to discard during reload; this
  does not replace the rendering or restart-migration checks.
  It does not yet cover cross-warehouse or multi-destination route scheduling
  or broad logistics beyond the focused two-material Builder work-order cycle
  (two racks → two Stack/Delivery requests → Courier → Builder), larger
  canonical construction or full logistics-backed builds,
  full CitizenAI scheduling/work-cycle
  construction, ore/mining AI and resource delivery, passive farmer crop growth and field
  placement, and warehouse/courier delivery beyond the focused 24-block
  normal-CitizenAI two-cell harvest → Farmer-hut deposit → Courier pickup →
  Warehouse-rack deposit cycle,
  a broader
  Lumberjack autonomous tree-search/navigation cycle,
  tree navigation and resource delivery, or a
  client opening the Town Hall GUI, citizen rendering/full work-cycle
  navigation, long-range hostile-entity target search/navigation, combat and
  rendering after restart, or DataFixer migration for old entity data. A
  dedicated restart probe does
  confirm that saved `EntityCitizen` and `VisitorCitizen` instances reappear
  with colony/citizen NBT. A separate normal dedicated-server probe also
  launches the same saved world twice and confirms clean three-dimension
  saves; it does not replace the pending authenticated gameplay pass.
- The server-side research manager and University building now have an
  automated selection/progression fixture: a non-creative player pays the
  datapack cost, a real level-two University receives live `JobResearch`
  citizens, and two eligible root researches both advance once per University
  tick through completion. A focused companion runs `EntityAIWorkResearcher`
  from 24 blocks away (distance squared greater than 400) to a registered
  bookshelf, verifies navigation into five blocks, consumes stored mana and
  advances research through normal `CitizenAI` ticks; it also checks
  Knowledge-scaled offline mana recovery and the Mana-skill storage cap.
  Long-range navigation, parallel research progression and offline-mana
  calculation are automated; University GUI interaction and the broader set
  of client research packets remain uncovered.
- The Lumberjack worker cycle is now covered with a valid three-log tree,
  normal citizen ticks and a level-compatible stone axe. The fixture uses the
  `Minecolonies Original` pack because the Colonial 1.20.1 pack lacks the
  level-one Lumberjack blueprint. A focused companion also verifies the real
  vanilla oak-sapling replant route on valid dirt and exact inventory
  consumption; the same fixture confirms vanilla leaves select shears through
  the Fabric block-tag adaptation. A companion two-stump fixture verifies the
  planting guard consumes one available sapling once without a free second
  planting. Full autonomous tree search/pathfinding, broader tree navigation,
  resource delivery and GUI interaction remain unverified.
- Fabric 1.20.1 has no direct callback equivalent for several retained Forge
  event points. Narrow adapters now cover farmland trampling and item
  toss/pickup, while the bucket-use callback posts the retained `FillBucketEvent`
  before vanilla fills the bucket; the focused server fixture verifies the
  cancellation semantics of the three mixin-backed paths. Natural and
  chunk-generation hostile spawn position checks are now covered at
  `NaturalSpawner`, living-entity explosion damage follows the configured
  colony policy through `ALLOW_DAMAGE`, and a narrow `Explosion` mixin now
  preserves `ExplosionEvent.Start` cancellation with the real vanilla
  position. The same mixin publishes `ExplosionEvent.Detonate` immediately
  before vanilla's damage loop with the live block and entity lists, so the
  colony policy filters protected blocks and non-living entities at the
  correct point. No broad no-op adapter is used for the covered explosion
  paths.
- The retained bow adapter now dispatches the result-bearing `ArrowNockEvent`
  and `ArrowLooseEvent`. The no-listener nock path follows Forge's neutral
  `null` contract, listeners can supply an alternate action or cancel with a
  failure result, and the Pharao Scepter flow is GameTest-covered.
- Projectile impacts now dispatch a cancellable `ProjectileImpactEvent` with
  the original hit result; the focused bridge is covered. Fishing loot now
  dispatches `ItemFishedEvent` for MineColonies' custom `NewBobberEntity`; the
  vanilla `FishingHook` remains outside this mod's custom hook surface.
- Mob conversion now has a real bridge through Fabric's pre-spawn
  `MOB_CONVERSION` callback. The automated fixture constructs a populated
  tavern, creates one `VisitorCitizen`, assigns it to that tavern and confirms
  that the unrelated vanilla candidate is discarded. Broader conversion types
  still depend on the retained event coverage listed above.
- The retained block-place event is emitted as a pre-vanilla placement
  preflight because Fabric has no matching post-placement event. The bridge
  validates `BlockPlaceContext` and prevents placement when the retained event
  denies it, but it is not a byte-for-byte replacement for Forge's post-place
  timing.
- The retained client `PlaySoundEvent` and debug-overlay text event now have
  narrow client-only mixin publishers. A startup-only client check confirms
  both targets load without a mixin failure, but actual sound suppression or
  replacement and visible F3 text have not been exercised in-game.
- MineColonies' world/chunk capability data is supplied directly by the
  Fabric `CapabilityHooks` provider adapter rather than by replaying Forge's
  `AttachCapabilitiesEvent` at object construction. Current MineColonies
  consumers use those providers; third-party listeners expecting that generic
  Forge event are outside the verified compatibility surface.

## Validation still pending

- Authenticated in-game interaction with BlockUI screens (including the
  MultiPiston configuration window and an actual rendered entity/block hook
  overlay), larger canonical Builder work-order pathfinding/placement, fully
  cross-warehouse/multi-destination Courier scheduling and broad stock logistics, full citizen work
  cycles/scheduling,
  miner shaft construction and mining placement/resource logistics beyond the
  covered stone and vanilla-ore AI cycles,
  passive farmer crop growth/field placement and warehouse/courier delivery beyond the
  covered 24-block normal-CitizenAI two-cell harvest, Farmer-hut deposit,
  Courier pickup and Warehouse-rack delivery (two-cell crop removal, empty-field hoeing
  and hoed-field seed planting paths are covered), broader Lumberjack tree
  search/navigation and the full University research GUI/gameplay cycle,
  full guard navigation and long-running ambient target search beyond the
  covered short-range barbarian response, and broader request-driven guard
  equipment (the current checkpoint covers one automatically reassigned
  late-arriving sword request from a registered storage chest and its normal
  pickup path) still need a real
  in-game interaction pass. Controlled guard and raid combat now have automated
  GameTest coverage. The focused server-side
  CitizenAI/Builder worker tick cycle, colony-backed advanced navigation
  including a solid-barrier detour, and the Builder construction-site navigation
  proxy plus a live assigned Builder `BUILDING_STEP` placement/consumption
  cycle and automatic order claim are covered by GameTest. A separate live
  work-order fixture also navigates to and completes a synthetic 17-block
  blueprint with stone and cobblestone requested from separate Warehouse racks
  through separate normal Stack/Delivery requests. The assigned Courier
  autonomously navigates from each rack to the Builder through its `CitizenAI`,
  then the Builder consumes both materials. Larger canonical builds,
  cross-warehouse routes and longer
  post-selection work cycles remain pending. Server-side
  Town Hall, direct and client-to-server colony creation, builder work-order registration and live
  `JobBuilder` claim selection, colony-backed citizen registration, research
  manager selection/progression, residence registration/home assignment,
  warehouse/courier resolver wiring, the focused deterministic Builder
  material-request/pickup and one-block placement path through the real worker
  AI state machine, including the live assigned-order `BUILDING_STEP` route
  (full CitizenAI navigation/scheduling is still pending),
  Miner work-order/claim selection,
  Farmer field assignment and colony-NBT restoration plus focused 24-block
  two-cell harvest/navigation,
  Lumberjack registration/assignment, focused three-log worker/replant cycle and
  the two-stump planting guard, Guard
  Tower/knight assignment plus the focused
  knight autonomous target-selection/hostile-hit path, RaidManager event
  registration/spawn lifecycle and the University
  two-project worker-tick progression plus focused researcher study/offline-mana
  paths have automated GameTest fixtures; multi-request logistics,
  full Builder work-order navigation and the dedicated restart
  probe confirms representative citizen-entity reappearance but is not a full
  gameplay-cycle test.
- Client-to-server gameplay packets have not been driven through every GUI or
  block interaction. Real `TownHallRenameMessage`, `CreateColonyMessage`,
  `BuildRequestMessage`, `BuilderSelectWorkOrderMessage`,
  `DirectPlaceMessage`, `DecorationBuildRequestMessage`, `HutRenameMessage`,
  `PlantationFieldBuildRequestMessage`, `ToggleBannerRallyGuardsMessage` and
  `RemoveFromRallyingListMessage`,
  the three colony style messages, `BuildingSetStyleMessage`, the three
  FarmField messages, `RestartCitizenMessage`,
  `ResourceScrollSaveWarehouseSnapshotMessage`,
  `SwitchBuildingWithToolMessage` and `TryResearchMessage` actions now cross the Fabric
  split envelope, reach the server executor and mutate the owner
  colony/work-order/research state or place the Town Hall and resolve its
  blueprint;
  the common codecs for client-bound colony, particle/audio, pathfinding,
  build-window, scan, global-quest, research-tree, custom-recipe-manager and
  compatibility messages are now server-load safe. Four opaque synchronization
  payloads preserve their bytes through repeated serialization, but visual and
  client behavior still needs an in-game interaction pass.
  The transport also has a login/server-to-client smoke pass, including
  `ServerUUIDMessage`; the seven registered MineColonies menu types also have
  automated extended-opening-buffer forwarding coverage. GUI rendering and
  interaction are still pending.
- The headless 125-test suite now sends `SyncPathMessage` and
  `SyncPathReachedMessage` through real S2C split envelopes, checking packet-cache
  cleanup and queued callback execution without loading client rendering classes.
  The debug-node display and reached-node coloring still need a live-client pass.
- The MineColonies spear now has a lifecycle-safe Fabric built-in renderer
  registration, and client bootstrap reaches resource reload and OpenAL without
  the previous `EntityModelSet` initialization crash. No automated screenshot
  or in-game inventory/GUI assertion currently verifies the rendered appearance.
- The new interaction/combat callback bridge has been loaded by dedicated
  server and client bootstrap. The focused fixture now drives the server-side
  Town Hall protection callback for an owner and an unauthorized player;
  client GUI actions and the full gameplay loop remain pending.
- A valid authenticated profile was not available in the development client;
  the network smoke test consequently used a temporary offline server setting.
  The checked-in/test workspace configuration was restored to
  `online-mode=true` and `enforce-secure-profile=true`.

## Non-blocking warnings observed

- Earlier builds logged eight invalid Nether skin paths for the upstream
  `BaseBlaze`, `BaseMagma`, `BasePigman` and `BaseSkel`
  art templates. The release JAR now omits their uppercase F/M source PNGs.
  Datagen can still read the originals and the distribution includes the
  lowercase profession skins and generated icons.
- Vanilla goat-horn sound events still warn as missing in the development
  asset set.
- A small number of non-power-of-two textures reduce their mip level, and one
  vanilla emissive shader reports an unused sampler. Neither caused the client
  bootstrap to fail.
- The September combined 125-test GameTest run logged the warning that
  `fundamentals/townhall1.blueprint` has an incorrect `Primary Offset` when a
  fixture registers a Town Hall. The tested server routes still complete and
  the suite passes; the latest evidence is in
  `project/minecolonies/run-gametest-client-bridge-20260927/logs/latest.log`.
  The blueprint data should be audited before treating this warning as resolved.
- That September clean combined 125-case suite hardened the transient Raider combat
  fixture state before starting the real `RaiderMeleeAI`/`AttackMoveAI` path
  and records 125/125 required tests passed, including the three focused
  MultiPiston tests. Long-range and fully in-game raid
  behavior, including client interaction, remain manual validation items.

## Intentional compatibility residues

The source still contains a narrow Forge-shaped compatibility layer because
the 1.20.1 gameplay code uses those types. The `forge` worldgen tag namespace
is also intentional and backed by Fabric-loaded tag files. These are tracked
bridges, not evidence that the runtime still depends on Forge.
