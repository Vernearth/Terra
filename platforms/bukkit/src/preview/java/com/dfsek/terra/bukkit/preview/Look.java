package com.dfsek.terra.bukkit.preview;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.bukkit.nms.NMSBiomeInjector;
import com.dfsek.terra.bukkit.nms.config.BiomeAttributes;
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.Biome;
import org.joml.Vector3fc;


/** The colors that a biome has in the game. */
final class Look {
    final int sky, fog, water, waterFog, grass, foliage, dryFoliage;
    final double fogEnd;
    final String vanilla;

    Look(ConfigPack pack, com.dfsek.terra.api.world.biome.Biome biome) throws Exception {
        vanilla = ((BukkitPlatformBiome) biome.getPlatformBiome()).getHandle().getKey().toString();
        Biome base = Game.access.lookupOrThrow(Registries.BIOME).getValueOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(vanilla)));
        Biome made = NMSBiomeInjector.createBiome(base, biome.getContext().get(VanillaBiomeProperties.class), biome.getContext().get(BiomeAttributes.class), pack.getID(), biome.getID());
        // Where neither the biome nor its vanilla one says anything, the dimension does: these are the ones of the overworld.
        sky = color(made, EnvironmentAttributes.SKY_COLOR, 0x78A7FF);
        fog = color(made, EnvironmentAttributes.FOG_COLOR, 0xC0D8FF);
        waterFog = color(made, EnvironmentAttributes.WATER_FOG_COLOR, 0x050533);
        water = made.getWaterColor() & 0xFFFFFF;
        grass = made.getGrassColor(0, 0) & 0xFFFFFF;
        foliage = made.getFoliageColor() & 0xFFFFFF;
        dryFoliage = made.getDryFoliageColor() & 0xFFFFFF;
        fogEnd = value(made, EnvironmentAttributes.FOG_END_DISTANCE).doubleValue();
    }

    private static <T> T value(Biome biome, EnvironmentAttribute<T> attribute) {
        return biome.getAttributes().applyModifier(attribute, attribute.defaultValue());
    }

    private static int color(Biome biome, EnvironmentAttribute<Vector3fc> attribute, int overworld) {
        if(!biome.getAttributes().contains(attribute)) return overworld;
        var color = value(biome, attribute);
        return Math.round(color.x() * 255) << 16 | Math.round(color.y() * 255) << 8 | Math.round(color.z() * 255);
    }

    int[] colors() {
        return new int[]{ sky, fog, water, grass, foliage };
    }

    /** From 0, the same, to about 760. */
    static double distance(int a, int b) {
        double red = ((a >> 16 & 255) + (b >> 16 & 255)) / 2.0;
        int r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), c = (a & 255) - (b & 255);
        return Math.sqrt((2 + red / 256) * r * r + 4 * g * g + (2 + (255 - red) / 256) * c * c);
    }

    double distance(Look other) {
        double total = 0;
        int[] mine = colors(), theirs = other.colors();
        for(int i = 0; i < mine.length; i++) total += distance(mine[i], theirs[i]);
        return total / mine.length;
    }
}
