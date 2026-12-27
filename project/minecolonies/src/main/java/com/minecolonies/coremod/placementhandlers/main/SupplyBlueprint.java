package com.minecolonies.coremod.placementhandlers.main;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.compatibility.newstruct.BlueprintMapping;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.constant.Constants;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;

/** Shared paths for supply previews and survival placement. */
public record SupplyBlueprint(StructurePackMeta pack, String path)
{
    private static final String CAMP = "decorations/supplies/supplycamp.blueprint";
    private static final String SHIP = "decorations/supplies/supplyship.blueprint";
    private static final String NETHER_SHIP = "decorations/supplies/nethership.blueprint";

    @Nullable
    public static Item requiredItem(final String path)
    {
        return switch (path.replace('\\', '/'))
        {
            case CAMP -> ModItems.supplyCamp;
            case SHIP, NETHER_SHIP -> ModItems.supplyChest;
            default -> null;
        };
    }

    @Nullable
    public static SupplyBlueprint forPack(@Nullable final StructurePackMeta pack, final String type)
    {
        if (pack == null) return null;
        final String path = switch (type)
        {
            case "supplyship" -> SHIP;
            case "supplycamp" -> CAMP;
            case "nethership" -> NETHER_SHIP;
            default -> null;
        };
        if (path == null) return null;
        if (Files.isRegularFile(pack.getPath().resolve(path))) return new SupplyBlueprint(pack, path);
        // The bundled Nether style calls its lava ship supplyship, not nethership.
        if (NETHER_SHIP.equals(path) && pack.getName().equals(BlueprintMapping.getStyleMapping("warped"))
          && Files.isRegularFile(pack.getPath().resolve(SHIP))) return new SupplyBlueprint(pack, SHIP);
        return null;
    }

    @Nullable
    public static SupplyBlueprint resolve(@Nullable final StructurePackMeta chosen, final String type)
    {
        final SupplyBlueprint preferred = forPack(chosen, type);
        if (preferred != null) return preferred;
        final String fallback = "nethership".equals(type) ? BlueprintMapping.getStyleMapping("warped") : Constants.DEFAULT_STYLE;
        return forPack(StructurePacks.getStructurePack(fallback), type);
    }
}
