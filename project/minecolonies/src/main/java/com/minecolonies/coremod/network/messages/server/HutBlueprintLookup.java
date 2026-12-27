package com.minecolonies.coremod.network.messages.server;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.compatibility.newstruct.BlueprintMapping;
import com.minecolonies.api.util.Log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Finds a level-one hut anchor on the structure IO pool. Never accesses a level or an entity. */
final class HutBlueprintLookup
{
    private HutBlueprintLookup()
    {
    }

    static String resolve(final StructurePackMeta pack, final AbstractBlockHut<?> hut)
    {
        final Path root = pack.getPath();
        final String name = hut.getBlueprintName();
        final String path = BlueprintMapping.getPathMapping("", name);
        final Path preferred = path == null ? null : root.resolve(pack.getNormalizedSubPath(path + "1.blueprint"));
        if (preferred != null && Files.isRegularFile(preferred) && matches(pack, preferred, hut))
        {
            return relative(root, preferred);
        }

        // Modern packs often use display names where the legacy mapping uses registry names.
        // Prefer the canonical building over an alternate or a decoration containing the same hut.
        final String file = switch (name)
        {
            case "citizen", "residence" -> "house";
            case "deliveryman" -> "courier";
            case "farmer" -> "farm";
            case "florist" -> "flowershop";
            case "beekeeper" -> "apiary";
            case "chickenherder" -> "chickenfarmer";
            case "cowboy" -> "cowhand";
            case "fisherman" -> "fisher";
            case "swineherder" -> "swineherd";
            case "alchemist" -> "alchemisttower";
            case "baker" -> "bakery";
            case "lumberjack" -> "forester";
            case "miner" -> "mine";
            case "cook" -> "restaurant";
            case "enchanter" -> "enchanterstower";
            case "netherworker" -> "nethermine";
            default -> name;
        } + "1.blueprint";
        if (preferred != null)
        {
            final Path alias = preferred.resolveSibling(file);
            if (!alias.equals(preferred) && Files.isRegularFile(alias) && matches(pack, alias, hut))
            {
                return relative(root, alias);
            }
        }
        try (Stream<Path> entries = Files.walk(root))
        {
            final var candidates = entries.filter(candidate -> candidate.getFileName() != null
                && candidate.getFileName().toString().endsWith("1.blueprint") && !candidate.equals(preferred)
                && Files.isRegularFile(candidate)).sorted().toList();
            for (final Path candidate : candidates)
            {
                if (candidate.getFileName().toString().equals(file) && matches(pack, candidate, hut))
                {
                    return relative(root, candidate);
                }
            }
            for (final Path candidate : candidates)
            {
                if (!candidate.getFileName().toString().equals(file) && matches(pack, candidate, hut))
                {
                    return relative(root, candidate);
                }
            }
        }
        catch (final IOException e)
        {
            Log.getLogger().warn("Failed to list blueprints in {}", pack.getName(), e);
        }
        return null;
    }

    private static String relative(final Path root, final Path path)
    {
        return root.relativize(path).toString().replace('\\', '/');
    }

    private static boolean matches(final StructurePackMeta pack, final Path path, final AbstractBlockHut<?> hut)
    {
        try
        {
            final Blueprint blueprint = StructurePacks.getBlueprint(pack.getName(), path, true);
            return blueprint != null && blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).is(hut);
        }
        catch (final RuntimeException e)
        {
            Log.getLogger().debug("Skipping invalid hut blueprint {}", path, e);
            return false;
        }
    }
}
