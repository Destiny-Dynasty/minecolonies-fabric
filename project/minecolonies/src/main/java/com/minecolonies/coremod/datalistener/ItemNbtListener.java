package com.minecolonies.coremod.datalistener;

import net.minecraft.world.item.Item;
import com.google.gson.*;
import com.minecolonies.api.items.CheckedNbtKey;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import com.minecolonies.fabric.registry.FabricRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * Loads and listens to get custom nbt matching rules.
 */
public class ItemNbtListener extends SimpleJsonResourceReloadListener
{
    /**
     * Gson instance
     */
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * Create a new listener.
     */
    public ItemNbtListener()
    {
        super(GSON, "compatibility");
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> jsonElementMap, final @NotNull ResourceManager resourceManager, final @NotNull ProfilerFiller profiler)
    {
        final HashMap<Item, Set<CheckedNbtKey>> rules = new HashMap<>();
        for (final Map.Entry<ResourceLocation, JsonElement> entry : jsonElementMap.entrySet())
        {
            tryParse(entry, rules);
        }
        ItemStackUtils.replaceMatchingRules(rules);
        Log.getLogger().debug("Read {} item NBT matching rules", rules.size());
    }

    /**
     * Tries to parse the entry
     *
     * @param entry
     */
    private void tryParse(final Map.Entry<ResourceLocation, JsonElement> entry, final Map<Item, Set<CheckedNbtKey>> rules)
    {
        for (final JsonElement element : entry.getValue().getAsJsonArray())
        {
            try
            {
                final JsonObject jsonObj = element.getAsJsonObject();
                final ResourceLocation itemLoc = new ResourceLocation(jsonObj.get("item").getAsString());
                if (jsonObj.has("checkednbtkeys"))
                {
                    final HashSet<CheckedNbtKey> set = new HashSet<>();
                    final JsonArray jsonArray = jsonObj.getAsJsonArray("checkednbtkeys");
                    for (final JsonElement subElement : jsonArray)
                    {
                        set.add(deserializeKeyFromJson(subElement.getAsJsonObject()));
                    }

                    rules.put(FabricRegistries.ITEMS.getValue(itemLoc), set);
                }
                else
                {
                    rules.put(FabricRegistries.ITEMS.getValue(itemLoc), Collections.emptySet());
                }
            }
            catch (Exception e)
            {
                Log.getLogger().warn("Could not nbt comparator for:" + entry.getKey(), e);
            }
        }
    }

    private static CheckedNbtKey deserializeKeyFromJson(final JsonObject jsonObject)
    {
        final String key = jsonObject.get("key").getAsString();
        if (!jsonObject.has("children"))
        {
            return new CheckedNbtKey(key, Collections.emptySet());
        }

        final Set<CheckedNbtKey> children = new HashSet<>();
        for (final JsonElement child : jsonObject.getAsJsonArray("children"))
        {
            children.add(deserializeKeyFromJson(child.getAsJsonObject()));
        }
        return new CheckedNbtKey(key, children);
    }
}
