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

    /** Retain the validated plan only until placement. No second disk read on the server thread. */
    record Match(String path, Blueprint blueprint) { }

    static Match resolve(final StructurePackMeta pack, final AbstractBlockHut<?> hut)
    {
        final Path root = pack.getPath();
        final String name = hut.getBlueprintName();
        final String path = BlueprintMapping.getPathMapping("", name);
        final Path preferred = path == null ? null : root.resolve(pack.getNormalizedSubPath(path + "1.blueprint"));
        Match match = preferred == null ? null : match(pack, preferred, hut);
        if (match != null) return match;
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
            if (!alias.equals(preferred) && (match = match(pack, alias, hut)) != null) return match;
        }
        try (Stream<Path> entries = Files.walk(root))
        {
            final var candidates = entries.filter(candidate -> candidate.getFileName() != null
                && candidate.getFileName().toString().endsWith("1.blueprint") && !candidate.equals(preferred)
                && Files.isRegularFile(candidate)).sorted().toList();
            for (final Path candidate : candidates)
            {
                if (candidate.getFileName().toString().equals(file) && (match = match(pack, candidate, hut)) != null)
                {
                    return match;
                }
            }
            for (final Path candidate : candidates)
            {
                if (!candidate.getFileName().toString().equals(file) && (match = match(pack, candidate, hut)) != null)
                {
                    return match;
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

    private static Match match(final StructurePackMeta pack, final Path path, final AbstractBlockHut<?> hut)
    {
        try
        {
            if (!Files.isRegularFile(path)) return null;
            final Blueprint blueprint = StructurePacks.getBlueprint(pack.getName(), path, true);
            return blueprint != null && blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).is(hut)
              ? new Match(relative(pack.getPath(), path), blueprint) : null;
        }
        catch (final RuntimeException e)
        {
            Log.getLogger().debug("Skipping invalid hut blueprint {}", path, e);
            return null;
        }
    }
}
