/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.chunkgenerator.palette;

import it.unimi.dsi.fastutil.ints.Int2ObjectRBTreeMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import com.dfsek.terra.api.world.chunk.generation.util.Palette;


public class PaletteHolder {
    private final Palette[] palettes;
    private final int offset;

    protected PaletteHolder(Palette[] palettes, int offset) {
        this.palettes = palettes;
        this.offset = offset;
    }

    public static PaletteHolder of(List<Map<Palette, Integer>> palettes) {
        PaletteHolderBuilder builder = new PaletteHolderBuilder();
        for(Map<Palette, Integer> layer : palettes) {
            for(Entry<Palette, Integer> entry : layer.entrySet()) {
                builder.add(entry.getValue(), entry.getKey());
            }
        }
        return builder.build();
    }

    public Palette getPalette(int y) {
        int index = y + offset;
        return index >= 0
               ? index < palettes.length
                 ? palettes[index]
                 : palettes[palettes.length - 1]
               : palettes[0];
    }


    private static class PaletteHolderBuilder {
        private final Int2ObjectRBTreeMap<Palette> paletteMap = new Int2ObjectRBTreeMap<>();

        public PaletteHolderBuilder add(int y, Palette palette) {
            paletteMap.put(y, palette);
            return this;
        }

        public PaletteHolder build() {

            int min = Math.min(paletteMap.keySet().stream().min(Integer::compareTo).orElse(0), 0);
            int max = Math.max(paletteMap.keySet().stream().max(Integer::compareTo).orElse(255), 255);

            Palette[] palettes = new Palette[paletteMap.lastIntKey() + 1 - min];
            for(int y = min; y <= Math.max(paletteMap.lastIntKey(), max); y++) {
                Palette d = null;
                for(Entry<Integer, Palette> e : paletteMap.entrySet()) {
                    if(e.getKey() >= y) {
                        d = e.getValue();
                        break;
                    }
                }
                if(d == null) throw new IllegalArgumentException("No palette for Y=" + y);
                palettes[y - min] = d;
            }
            return new PaletteHolder(palettes, -min);
        }
    }
}
