package probe;

import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingTownHall;
import com.minecolonies.coremod.client.gui.map.ZoomDragMap;
import com.minecolonies.coremod.client.gui.map.WindowColonyMap;
import com.minecolonies.coremod.client.gui.map.MinecraftMap;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import com.minecolonies.apiimp.initializer.ModModelTypeInitializer;
import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import net.minecraft.world.level.block.Rotation;
import com.ldtteam.structurize.api.util.constant.Constants;
import com.ldtteam.structurize.network.messages.SyncPreviewCacheToServer;
import com.ldtteam.structurize.network.messages.SyncSettingsToServer;
import com.ldtteam.structurize.config.BlueprintRenderSettings;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.ldtteam.blockui.Loader;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneParams;
import com.ldtteam.blockui.views.BOWindow;
import com.ldtteam.blockui.views.ScrollingList;
import com.ldtteam.blockui.views.ScrollingListContainer;
import com.ldtteam.structurize.storage.ClientStructurePackLoader;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.network.messages.server.colony.TownHallRenameMessage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Test-only client observer, loaded by a separate probe mod in a disposable local game directory. */
public final class ColonyClientProbe implements ClientModInitializer
{
    private static final Path INPUT = Path.of("client-order");
    private static final Path OUTPUT = Path.of("client-result");
    private static final com.sun.management.ThreadMXBean THREADS =
      (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    private static final long[] PREVIEW_TIME = new long[96];
    private static final long[] PREVIEW_ALLOC = new long[96];
    private static long previewStart, previewBytes;
    private static int previewCount = -1;
    private String last;
    private static boolean checkPixels;
    private static int[] previous;
    private static String pixelReport;

    /** Read one local framebuffer before/after the draw, outside every timed window. */
    private static int[] pixels()
    {
        final var window = Minecraft.getInstance().getWindow();
        final int w = Math.min(640, window.getWidth()) & ~3;
        final int h = Math.min(400, window.getHeight());
        final int[] image = new int[w * h];
        org.lwjgl.opengl.GL11.glReadPixels((window.getWidth() - w) / 2, (window.getHeight() - h) / 2, w, h,
          org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, image);
        return image;
    }

    public static void beginPreview()
    {
        if (checkPixels) previous = pixels();
        if (previewCount < 0 || previewCount >= PREVIEW_TIME.length) return;
        previewBytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
        previewStart = System.nanoTime();
    }

    public static void endPreview()
    {
        if (checkPixels && previous != null)
        {
            final int[] after = pixels();
            final int error = org.lwjgl.opengl.GL11.glGetError();
            int changed = 0;
            for (int i = 0; i < Math.min(after.length, previous.length); i++)
                if (((after[i] ^ previous[i]) & 0x00ffffff) != 0) changed++;
            pixelReport = changed + " " + after.length + " " + error;
            previous = null;
            checkPixels = false;
        }
        if (previewCount < 0 || previewCount >= PREVIEW_TIME.length) return;
        PREVIEW_TIME[previewCount] = System.nanoTime() - previewStart;
        PREVIEW_ALLOC[previewCount++] = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - previewBytes;
    }

    private static String previewReport()
    {
        if (previewCount != PREVIEW_TIME.length) return "pending " + previewCount;
        final long[] times = java.util.Arrays.copyOfRange(PREVIEW_TIME, 16, PREVIEW_TIME.length);
        final long[] bytes = java.util.Arrays.copyOfRange(PREVIEW_ALLOC, 16, PREVIEW_ALLOC.length);
        java.util.Arrays.sort(times);
        java.util.Arrays.sort(bytes);
        return previewCount + " " + PREVIEW_TIME[0] + " " + PREVIEW_ALLOC[0] + " " + times[40]
                 + " " + times[75] + " " + bytes[40] + " " + bytes[75];
    }

    private static void share(final Minecraft client, final String order) throws Exception
    {
        if (client.player == null || client.getCurrentServer() == null || !client.getCurrentServer().ip.startsWith("127.0.0.1:"))
            throw new IllegalStateException("Shared previews require the local observer laboratory");
        final String[] args = order.split(" ");
        final var network = com.ldtteam.structurize.Network.getNetwork();
        String value = "ok";
        switch (args[0])
        {
            case "planwatch", "planshow" ->
            {
                final boolean show = args[0].equals("planshow");
                client.player.setYRot(180);
                client.player.setXRot(8);
                final var settings = BlueprintRenderSettings.instance.renderSettings;
                settings.put(Constants.DISPLAY_SHARED, !show);
                settings.put(Constants.SHARE_PREVIEWS, show);
                network.sendToServer(new SyncSettingsToServer());
                previewCount = 0;
                value = client.player.getUUID().toString();
                if (show)
                {
                    final var blueprint = StructurePacks.getBlueprint("ColonyBenchShared", "fundamentals/builder1.blueprint");
                    final var preview = new BlueprintPreviewData();
                    preview.setPos(new BlockPos(6400, 65, 6396));
                    RenderingCache.queue("probe-plan", preview);
                    preview.setBlueprint(blueprint);
                    if (blueprint.getName() == null) network.sendToServer(new SyncPreviewCacheToServer(preview));
                }
            }
            case "planmove" ->
            {
                final var preview = RenderingCache.getBlueprintPreviewData("probe-plan");
                for (int i = 0; i < 15; i++) preview.move(new BlockPos(i % 2 == 0 ? 1 : -1, 0, 0));
                if (preview.getBlueprint().getName() == null) network.sendToServer(new SyncPreviewCacheToServer(preview));
            }
            case "planturn" ->
            {
                final var preview = RenderingCache.getBlueprintPreviewData("probe-plan");
                preview.rotate(Rotation.CLOCKWISE_90);
                if (preview.getBlueprint().getName() == null) network.sendToServer(new SyncPreviewCacheToServer(preview));
            }
            case "planclose" ->
            {
                RenderingCache.removeBlueprint("probe-plan");
                network.sendToServer(new SyncPreviewCacheToServer(new BlueprintPreviewData()));
                BlueprintRenderSettings.instance.renderSettings.put(Constants.SHARE_PREVIEWS, false);
                network.sendToServer(new SyncSettingsToServer());
            }
            case "planstatus" ->
            {
                final var preview = RenderingCache.getBlueprintPreviewData(args[1]);
                final var model = preview == null ? null : preview.getBlueprint();
                value = preview == null ? "none" : model == null ? "waiting"
                    : preview.getPos().getX() + " " + preview.getRotation().ordinal() + " " + System.identityHashCode(model);
            }
            case "planmeter" -> value = previewReport();
            case "planpixels" ->
            {
                if (previewCount != PREVIEW_TIME.length) throw new IllegalStateException("Still collecting timings");
                pixelReport = "pending";
                checkPixels = true;
            }
            case "planvisible" -> value = pixelReport;
            default -> throw new IllegalArgumentException(order);
        }
        log("ACK " + order + " " + value);
    }
    private int ticks;

    @Override
    public void onInitializeClient()
    {
        if (Boolean.getBoolean("probe.clientControl")) ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static void log(final String text) throws Exception
    {
        Files.writeString(OUTPUT, text + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Detached test citizen, no packets or colony changes. Verify fallback content before timing it. */
    private static void atlas(final Minecraft client, final IColonyView colony, final String order) throws Exception
    {
        final var hall = (BuildingTownHall.View) colony.getTownHall();
        if (order.equals("mapshow") || order.equals("mapoff"))
        {
            final int count = hall.getMapDataList().size();
            if (order.equals("mapshow"))
            {
                if (count == 4) client.setScreen(new WindowColonyMap(hall).getScreen());
                log("ACK mapshow " + count);
            }
            else if (count == 0)
            {
                final var window = ((com.ldtteam.blockui.BOScreen) client.screen).getWindow();
                final var map = window.findPaneByType(ZoomDragMap.class);
                final int remaining = tiles(map);
                final boolean warning = window.findPaneByID("warning").isVisible();
                client.setScreen(null);
                log("ACK mapoff 0 " + remaining + " " + warning + " " + org.lwjgl.opengl.GL11.glGetError());
            }
            else log("ACK mapoff " + count);
            return;
        }
        final var window = ((com.ldtteam.blockui.BOScreen) client.screen).getWindow();
        final var map = window.findPaneByType(ZoomDragMap.class);
        final var field = MinecraftMap.class.getDeclaredField("texture");
        field.setAccessible(true);
        final long thread = Thread.currentThread().getId();
        final var times = new long[48];
        final var amounts = new long[times.length];
        int replaced = 0;
        int broken = 0;
        final var data = hall.getMapDataList();
        final var origin = data.stream().min(java.util.Comparator.comparingInt(x -> x.centerX + x.centerZ)).orElseThrow();
        final String first = "map" + origin.centerX + "-" + origin.centerZ;
        final String right = "map" + (origin.centerX + 128) + "-" + origin.centerZ;
        Object last = field.get(map.findPaneByID(first));
        for (int i = 0; i < times.length; ++i)
        {
            final long before = THREADS.getThreadAllocatedBytes(thread);
            final long start = System.nanoTime();
            map.scrollInput(i < times.length / 2 ? -1 : 1, map.getWidth() * 0.5, map.getHeight() * 0.5);
            window.onUpdate();
            times[i] = System.nanoTime() - start;
            amounts[i] = THREADS.getThreadAllocatedBytes(thread) - before;
            final Pane left = map.findPaneByID(first);
            if (tiles(map) != 4 || left.getX() + left.getWidth() != map.findPaneByID(right).getX()) ++broken;
            final Object now = field.get(left);
            if (now != last) ++replaced;
            last = now;
        }
        java.util.Arrays.sort(times);
        java.util.Arrays.sort(amounts);
        log("ACK mapzoom " + times.length + " " + replaced + " " + broken + " " + times[24] + " " + times[45]
          + " " + amounts[24] + " " + amounts[45] + " " + org.lwjgl.opengl.GL11.glGetError());
    }

    private static int tiles(final ZoomDragMap map)
    {
        int count = 0;
        for (final Pane child : map.getChildren()) if (child instanceof MinecraftMap) ++count;
        return count;
    }

    private static void measureAppearance(final Minecraft client) throws Exception
    {
        final var mx = THREADS;
        if (!mx.isThreadAllocatedMemoryEnabled()) mx.setThreadAllocatedMemoryEnabled(true);
        final long thread = Thread.currentThread().getId();
        final EntityCitizen actor = new EntityCitizen(ModEntities.CITIZEN, client.level);
        final var dispatcher = client.getEntityRenderDispatcher();
        final var context = new EntityRendererProvider.Context(dispatcher, client.getItemRenderer(), client.getBlockRenderer(),
          dispatcher.getItemInHandRenderer(), client.getResourceManager(), client.getEntityModels(), client.font);
        final long startFirst = mx.getThreadAllocatedBytes(thread);
        ModModelTypeInitializer.init(context);
        final long first = mx.getThreadAllocatedBytes(thread) - startFirst;
        final var settler = ModModelTypes.SETTLER;
        final long startAgain = mx.getThreadAllocatedBytes(thread);
        ModModelTypeInitializer.init(context);
        final long again = mx.getThreadAllocatedBytes(thread) - startAgain;
        final var reference = actor.getTexture();
        final StringBuilder result = new StringBuilder("ACK looks ").append(first).append(' ').append(again)
          .append(' ').append(settler == ModModelTypes.SETTLER).append(' ').append(reference);
        final String[] styles = { "default", "laboratory_absent" };
        for (final String style : styles)
        {
            actor.getEntityData().set(AbstractEntityCitizen.DATA_STYLE, style);
            actor.setTextureDirty();
            if (!actor.getTexture().equals(reference)) throw new IllegalStateException("Fallback differs from default");
            final long[] bytes = new long[21];
            final long[] ns = new long[21];
            final int count = 128;
            for (int r = -6; r < bytes.length; r++)
            {
                final long allocated = mx.getThreadAllocatedBytes(thread);
                final long begin = System.nanoTime();
                for (int i = 0; i < count; ++i)
                {
                    if (!actor.getTexture().equals(reference)) throw new IllegalStateException("Skin changed during frame");
                }
                final long elapsed = System.nanoTime() - begin;
                final long delta = mx.getThreadAllocatedBytes(thread) - allocated;
                if (r >= 0)
                {
                    bytes[r] = delta;
                    ns[r] = elapsed;
                }
            }
            java.util.Arrays.sort(ns);
            java.util.Arrays.sort(bytes);
            result.append(' ').append(bytes[10] / (double) count).append(' ').append(ns[10] / (double) count);
        }
        actor.getEntityData().set(AbstractEntityCitizen.DATA_STYLE, "default");
        actor.setTextureId(1);
        result.append(' ').append(!actor.getTexture().equals(reference));
        actor.setTextureId(0);
        actor.setFemale(true);
        result.append(' ').append(!actor.getTexture().equals(reference));
        actor.setFemale(false);
        actor.getEntityData().set(AbstractEntityCitizen.DATA_TEXTURE_SUFFIX, "");
        result.append(' ').append(!actor.getTexture().equals(reference));
        log(result.toString());
    }

    /** Invoke the distributed, remapped hook in and out of level, outside timed frame samples. */
    private static void measureWorldHook(final Minecraft client) throws Exception
    {
        final var mx = THREADS;
        if (!mx.isThreadAllocatedMemoryEnabled()) mx.setThreadAllocatedMemoryEnabled(true);
        final long thread = Thread.currentThread().getId();
        final boolean expected = client.level == null;
        final int size = 128;
        final long[] bytes = new long[21];
        final long[] nanos = new long[bytes.length];
        int errors = 0;
        for (int round = -6; round < nanos.length; ++round)
        {
            final long before = mx.getThreadAllocatedBytes(thread);
            final long start = System.nanoTime();
            for (int i = 0; i < size; ++i)
            {
                if (com.minecolonies.fabric.compat.FabricClientHooks.isClientWorldEmpty() != expected) ++errors;
            }
            final long elapsed = System.nanoTime() - start;
            final long allocated = mx.getThreadAllocatedBytes(thread) - before;
            if (round >= 0)
            {
                nanos[round] = elapsed;
                bytes[round] = allocated;
            }
        }
        java.util.Arrays.sort(nanos);
        java.util.Arrays.sort(bytes);
        log("ACK worldhook " + expected + " " + errors + " " + ((6 + nanos.length) * size) + " " + bytes[bytes.length / 2] / (double) size
          + " " + nanos[nanos.length / 2] / (double) size);
    }

    private static int bindings(final PaneParams node)
    {
        int total = node.getParentView() != null ? 1 : 0;
        for (final PaneParams child : node.getChildren()) total += bindings(child);
        return total;
    }

    private static void measureScroll() throws Exception
    {
        final var file = new ResourceLocation("minecolonies", "gui/windowhutallinventory.xml");
        final BOWindow window = new BOWindow(file);
        final ScrollingList list = window.findPaneOfTypeByID("allinventorylist", ScrollingList.class);
        final var rows = list.getContainer();
        class Items implements ScrollingList.DataProvider
        {
            int count = 10_000;
            int errors;
            int calls;

            public int getElementCount() { return count; }
            public boolean shouldUpdate() { return false; }
            public void updateElement(final int i, final Pane row)
            {
                ++calls;
                if (list.getListElementIndexByPane(row.findPaneByID("locate")) != i || i < 0 || i >= count) ++errors;
            }
        }
        final Items items = new Items();
        list.setDataProvider(items);
        final Pane first = rows.getChildren().get(0);
        final int initial = rows.getChildren().size();
        int peak = initial;
        for (final int i : new int[] {5000, 9999, 12, 6000, 17, 20, 16, 9999})
        {
            list.setScrollY(18.0 * i);
            list.refreshElementPanes();
            peak = Math.max(peak, rows.getChildren().size());
            final int expected = Math.min(i, items.count - 1);
            if (rows.getChildren().stream().noneMatch(p -> list.getListElementIndexByPane(p) == expected && p.getY() == 18 * expected)) ++items.errors;
        }
        if (list.getListElementIndexByPane(first) != -1) ++items.errors;
        items.count = 2;
        list.refreshElementPanes();
        if (list.getScrollY() != 0 || rows.getChildren().size() != 2 || rows.getChildren().get(1).getY() != 18) ++items.errors;
        items.count = 0;
        list.refreshElementPanes();
        if (list.getContentHeight() != 0 || rows.getChildren().size() != 1) ++items.errors;
        items.count = 1000;
        list.refreshElementPanes();
        list.setScrollY(18 * 519);
        list.refreshElementPanes(false);
        if (rows.getChildren().stream().noneMatch(p -> list.getListElementIndexByPane(p) == 519)) ++items.errors;
        final Items variable = new Items()
        {
            public void modifyRowSize(final int i, final ScrollingListContainer.RowSizeModifier size)
            {
                if ((i & 1) != 0) size.setHeight(36);
            }
        };
        variable.count = 500;
        list.setDataProvider(variable);
        list.setScrollY(27 * 400);
        list.refreshElementPanes();
        if (list.getContentHeight() != 27 * 500 || rows.getChildren().stream().noneMatch(p ->
            list.getListElementIndexByPane(p) == 401 && p.getY() == 27 * 400 + 18 && p.getHeight() == 36)) ++variable.errors;

        final var mx = THREADS;
        if (!mx.isThreadAllocatedMemoryEnabled()) mx.setThreadAllocatedMemoryEnabled(true);
        final long thread = Thread.currentThread().getId();
        final long[] bytes = new long[15];
        final long[] nanos = new long[bytes.length];
        list.setScrollY(0);
        items.count = 10000;
        list.setDataProvider(items);
        for (int round = -8; round < bytes.length; ++round)
        {
            final long before = mx.getThreadAllocatedBytes(thread);
            final long start = System.nanoTime();
            for (int i = 0; i < 16; ++i) list.refreshElementPanes();
            final long elapsed = System.nanoTime() - start;
            final long allocated = mx.getThreadAllocatedBytes(thread) - before;
            if (round >= 0)
            {
                nanos[round] = elapsed;
                bytes[round] = allocated;
            }
        }
        java.util.Arrays.sort(nanos);
        java.util.Arrays.sort(bytes);
        final var field = Loader.class.getDeclaredField("xmlCache");
        field.setAccessible(true);
        final var params = (PaneParams) ((java.util.Map<?, ?>) field.get(Loader.INSTANCE)).get(file);
        log("ACK scroll " + items.errors + " " + variable.errors + " " + initial + " " + peak + " " + bindings(params)
            + " " + bytes[bytes.length / 2] + " " + nanos[nanos.length / 2]);
    }

    /** Exercise actual baked models and the Fabric renderer with the client's current block entities. */
    private static void shelves(final Minecraft client, final boolean changed) throws Exception
    {
        final var level = client.level;
        final var renderer = RendererAccess.INSTANCE.getRenderer();
        if (level == null || renderer == null) throw new IllegalStateException("No live Fabric world renderer");
        final BlockPos base = new BlockPos(6412, 65, 6412);
        int passed = 0;
        for (final BlockPos pos : new BlockPos[] {base.west(3), base, base.east()})
        {
            if (!(level.getBlockEntity(pos) instanceof TileEntityRack rack)) continue;
            final var state = rack.getBlockState();
            final var type = state.getValue(AbstractBlockMinecoloniesRack.VARIANT);
            if (type != RackType.FULL && type != RackType.FULLDOUBLE) continue;
            final var block = type == RackType.FULL ? Blocks.DIAMOND_BLOCK : changed ? Blocks.EMERALD_BLOCK : Blocks.GOLD_BLOCK;
            final var model = client.getBlockRenderer().getBlockModel(state);
            final var sprite = client.getBlockRenderer().getBlockModel(block.defaultBlockState()).getParticleIcon();
            final var mesh = renderer.meshBuilder();
            final var context = (RenderContext) java.lang.reflect.Proxy.newProxyInstance(RenderContext.class.getClassLoader(),
                new Class<?>[] {RenderContext.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getEmitter")) return mesh.getEmitter();
                    throw new IllegalStateException("Unexpected renderer call " + method.getName());
                });
            final boolean texture = rack.getTextureData().getTexturedComponents().containsValue(block);
            if (texture && model.getClass().getSimpleName().equals("RackBakedModel"))
            {
                final RandomSource random = RandomSource.create(123);
                final int[] faces = new int[2];
                ((FabricBakedModel) model).emitBlockQuads(level, state, pos, () -> { random.setSeed(123); return random; }, context);
                mesh.build().forEach(quad -> {
                    ++faces[0];
                    float u = 0, v = 0;
                    for (int i = 0; i < 4; ++i) { u += quad.u(i); v += quad.v(i); }
                    if (u > sprite.getU0() * 4 && u < sprite.getU1() * 4 && v > sprite.getV0() * 4 && v < sprite.getV1() * 4) ++faces[1];
                });
                if (faces[1] > 0 && faces[1] < faces[0]) ++passed;
                log("SHELF " + type + " " + block + " " + faces[0] + " " + faces[1]);
                // A preview may have a rack state without the corresponding block entity.
                // Use a context with no Indigo internals and compare against the vanilla faces.
                final BlockPos missing = pos.above(5);
                if (level.getBlockEntity(missing) != null) throw new IllegalStateException("Test position is occupied");
                for (final RackType variant : new RackType[] {type, type.getInvBasedVariant(true)})
                {
                    final var fixture = state.setValue(AbstractBlockMinecoloniesRack.VARIANT, variant);
                    final var baked = client.getBlockRenderer().getBlockModel(fixture);
                    int expected = 0;
                    for (final var face : net.minecraft.core.Direction.values())
                    {
                        random.setSeed(123);
                        expected += baked.getQuads(fixture, face, random).size();
                    }
                    random.setSeed(123);
                    expected += baked.getQuads(fixture, null, random).size();
                    ((FabricBakedModel) baked).emitBlockQuads(level, fixture, missing, () -> { random.setSeed(123); return random; }, context);
                    final int[] actual = {0};
                    mesh.build().forEach(quad -> ++actual[0]);
                    log("PREVIEW_RACK " + variant + " " + expected + " " + actual[0]);
                    if (expected == 0 || actual[0] != expected) throw new IllegalStateException("Preview rack face count mismatch");
                }
            }
            else log("SHELF " + type + " " + model.getClass() + " " + texture);
        }
        log("ACK " + (changed ? "change" : "shelves") + " " + passed);
    }

    private void tick(final Minecraft client)
    {
        if (++ticks % 5 != 0) return;
        try
        {
            if (ticks == 5 && !Files.readString(Path.of("codex-perf-temporary")).equals(Path.of("").toAbsolutePath().toString()))
            {
                throw new IllegalStateException("Missing laboratory marker");
            }
            final boolean paired = Boolean.getBoolean("probe.scenario");
            final IColonyView view = paired ? IColonyManager.getInstance().getColonyView(1, Level.OVERWORLD) : null;
            final var cfg = paired ? MineColonies.getConfig().getServer() : null;
            final String world = client.level == null ? "menu" : client.level.dimension().location().getPath();
            final String state = world + " " + (client.player == null ? 0 : 1) + " "
              + (paired ? cfg.maxCitizenPerColony.get() + " " + cfg.workerAiSpeedMultiplier.get() : "- -") + " "
              + (view == null ? "- 0 0 0" : view.getName().replace(' ', '_') + " " + view.getCitizens().size()
                + " " + view.getBuildings().size() + " " + view.getWorkOrders().size())
              + " " + (client.screen == null ? "-" : client.screen.getClass().getSimpleName());
            if (!state.equals(last))
            {
                last = state;
                log("STATE " + state);
            }
            if (!Files.isRegularFile(INPUT)) return;
            final String order = Files.readString(INPUT).trim();
            Files.delete(INPUT);
            if (paired && order.startsWith("map") && view != null)
            {
                atlas(client, view, order);
                return;
            }
            if (order.equals("looks") && client.level != null)
            {
                measureAppearance(client);
                return;
            }
            if (order.startsWith("inventory ") && client.level != null && client.player != null)
            {
                final String[] parts = order.split(" ");
                final var local = IColonyManager.getInstance().getColonyView(1, Level.OVERWORLD);
                final var citizen = local == null ? null : local.getCitizen(Integer.parseInt(parts[1]));
                if (citizen == null || citizen.getInventory() == null)
                {
                    log("ACK " + order + " pending");
                    return;
                }
                final var inventory = citizen.getInventory();
                final var stack = inventory.getStackInSlot(Integer.parseInt(parts[2]));
                final int count = stack.isEmpty() ? 0 : stack.is(net.minecraft.world.item.Items.AMETHYST_SHARD) ? stack.getCount() : -1;
                log("ACK " + order + " " + count + " " + System.identityHashCode(citizen) + " "
                  + System.identityHashCode(inventory) + " " + inventory.getSlots());
                return;
            }
            if (order.equals("labels") && client.level != null && client.player != null)
            {
                int tracked = 0;
                int permanent = 0;
                int interactions = 0;
                for (final var entity : client.level.entitiesForRendering())
                {
                    if (entity instanceof com.minecolonies.api.entity.citizen.AbstractEntityCitizen citizen)
                    {
                        ++tracked;
                        if (citizen.isCustomNameVisible()) ++permanent;
                        final var citizenView = citizen.getCitizenDataView();
                        if (citizenView != null && citizenView.hasVisibleInteractions()) ++interactions;
                    }
                }
                log("ACK labels " + tracked + " " + permanent + " " + interactions);
                return;
            }
            if (order.equals("population") && client.level != null && client.player != null)
            {
                int tracked = 0;
                int active = 0;
                int localGoals = 0;
                for (final var entity : client.level.entitiesForRendering())
                {
                    if (entity instanceof com.minecolonies.api.entity.citizen.AbstractEntityCitizen citizen)
                    {
                        ++tracked;
                        localGoals += citizen.getTasks().getAvailableGoals().size();
                        if (citizen instanceof com.minecolonies.coremod.entity.citizen.EntityCitizen resident && resident.isActive()) ++active;
                    }
                }
                final var local = IColonyManager.getInstance().getColonyView(1, Level.OVERWORLD);
                log("ACK population " + client.player.getX() + " " + client.player.getY() + " " + client.player.getZ()
                  + " " + client.player.getYRot() + " " + client.player.getXRot() + " " + tracked
                  + " " + (local == null ? -1 : local.getCitizens().size()) + " " + (client.screen == null ? "-" : "screen")
                  + " " + active + " " + localGoals);
                return;
            }
            if (paired && order.startsWith("plan"))
            {
                share(client, order);
                return;
            }
            if (order.equals("shelves") || order.equals("change"))
            {
                shelves(client, order.equals("change"));
                return;
            }
            if (order.equals("scroll"))
            {
                measureScroll();
                return;
            }
            if (order.equals("worldhook"))
            {
                measureWorldHook(client);
                return;
            }
            if (order.equals("exit"))
            {
                client.stop();
            }
            else if (order.startsWith("connect ") && client.level == null && client.getConnection() == null)
            {
                final String address = "127.0.0.1:" + Integer.parseInt(order.substring(8));
                ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                  new ServerData("Local colony", address, true), false);
            }
            else if (order.equals("leave") && client.level != null)
            {
                client.level.disconnect();
                client.clearLevel();
                client.setScreen(new TitleScreen());
            }
            else if (order.startsWith("rename ") && view != null && client.level != null
              && client.getCurrentServer() != null && client.getCurrentServer().ip.startsWith("127.0.0.1:"))
            {
                Network.getNetwork().sendToServer(new TownHallRenameMessage(view, order.substring(7)));
            }
            else if (order.equals("pack"))
            {
                final var pack = StructurePacks.getStructurePack("ColonyBenchShared");
                final var stage = ClientStructurePackLoader.loadingState;
                if (pack == null)
                {
                    log("ACK pack " + stage + " missing");
                    return;
                }
                final String marker = Files.readString(pack.getPath().resolve("fixture.txt"));
                final String path = pack.getSubPath(pack.getPath().resolve("fundamentals/builder1.blueprint"));
                final var plan = !pack.isImmutable() ? null : StructurePacks.getBlueprint(pack.getName(), path);
                final boolean valid = plan != null && plan.getBlockState(plan.getPrimaryBlockOffset())
                  .is(com.minecolonies.api.blocks.ModBlocks.blockHutBuilder);
                log("ACK pack " + stage + " " + pack.getVersion() + " " + pack.isImmutable() + " " + marker + " " + valid);
                return;
            }
            else if (order.equals("claims") && client.level != null && client.player != null)
            {
                final var center = client.level.getChunkSource().getChunkNow(400, 400);
                final var west = client.level.getChunkSource().getChunkNow(399, 400);
                final int owner = center == null ? -1 : com.minecolonies.fabric.capability.CapabilityHooks.getOwningColony(center);
                final int neighbour = west == null ? -1 : com.minecolonies.fabric.capability.CapabilityHooks.getOwningColony(west);
                final var border = com.minecolonies.coremod.client.render.worldevent.ColonyBorderRenderer.class.getDeclaredField("border");
                border.setAccessible(true);
                final var previews = com.minecolonies.coremod.client.render.worldevent.ColonyBlueprintRenderer.class.getDeclaredField("previews");
                previews.setAccessible(true);
                int active = 0;
                for (final Object preview : ((java.util.Map<?, ?>) previews.get(null)).values())
                {
                    final var data = preview.getClass().getDeclaredField("data");
                    data.setAccessible(true);
                    if (data.get(preview) != null) active++;
                }
                log("ACK claims " + owner + " " + neighbour + " " + (border.get(null) != null) + " " + active
                  + " " + com.minecolonies.api.quests.IQuestManager.GLOBAL_SERVER_QUESTS.size());
                return;
            }
            else if (order.equals("look") && client.player != null)
            {
                client.player.setYRot(180);
                client.player.setXRot(15);
            }
            else if (!order.equals("report"))
            {
                throw new IllegalArgumentException(order + " from " + state);
            }
            log("ACK " + order + " " + state);
        }
        catch (final Exception problem)
        {
            problem.printStackTrace();
            try { log("FAIL " + problem); }
            catch (final Exception logging) { problem.addSuppressed(logging); }
            client.stop();
        }
    }
}
