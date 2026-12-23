package com.dfsek.terra.bukkit.preview;

import com.dfsek.tectonic.api.TypeRegistry;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.terra.AbstractPlatform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.event.events.config.pack.ConfigPackPreLoadEvent;
import com.dfsek.terra.api.event.functional.FunctionalEventHandler;
import com.dfsek.terra.api.handle.ItemHandle;
import com.dfsek.terra.api.handle.WorldHandle;
import com.dfsek.terra.api.profiler.Profiler;
import com.dfsek.terra.api.profiler.Timings;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.world.biome.PlatformBiome;
import com.dfsek.terra.api.world.chunk.generation.util.Palette;
import com.dfsek.terra.bukkit.handles.BukkitItemHandle;
import com.dfsek.terra.bukkit.handles.BukkitWorldHandle;
import com.dfsek.terra.bukkit.nms.NMSAddon;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/** Terra as on the server, with the addons of the jar, but with what needs Nexo replaced by {@link Nexo}. */
final class PreviewPlatform extends AbstractPlatform {
    private static Path data;
    private static Nexo nexo;
    
    private final WorldHandle handle = new BukkitWorldHandle() {
        @Override
        public synchronized @NotNull BlockState createBlockState(@NotNull String text) {
            BlockState state = super.createBlockState(text);
            if(text.startsWith("nexo:")) nexo.use(state, text);
            return state;
        }
    };
    private final ItemHandle items = new BukkitItemHandle();
    
    private PreviewPlatform() {
        load();
    }
    
    static PreviewPlatform create(Path folder, Nexo blocks) {
        data = folder;
        nexo = blocks;
        PreviewPlatform platform = new PreviewPlatform();
        blocks.know(platform.handle);
        return platform;
    }
    
    @Override
    public boolean reload() {
        getRawConfigRegistry().clear();
        return getRawConfigRegistry().loadAll(this);
    }
    
    @Override
    public @NotNull String platformName() {
        return "Preview";
    }
    
    @Override
    public @NotNull WorldHandle getWorldHandle() {
        return handle;
    }
    
    @Override
    public @NotNull ItemHandle getItemHandle() {
        return items;
    }
    
    @Override
    public @NotNull File getDataFolder() {
        return data.toFile();
    }
    
    @Override
    protected Iterable<BaseAddon> platformAddon() {
        return List.of(new NMSAddon(this), new NexoAddon());
    }
    
    @Override
    public void log(String message) {
    }
    
    /** Terra says which feature it is placing: that tells how much each one of them placed. */
    @Override
    public @NotNull Profiler getProfiler() {
        return FEATURES;
    }
    
    static final Features FEATURES = new Features();
    
    static final class Features implements Profiler {
        private final ThreadLocal<java.util.ArrayDeque<String>> stack = ThreadLocal.withInitial(java.util.ArrayDeque::new);
        volatile boolean on = false;
        
        String current() {
            return on ? stack.get().peek() : null;
        }
        
        @Override
        public void push(String frame) {
            if(on) stack.get().push(frame);
        }
        
        @Override
        public void pop(String frame) {
            if(on) stack.get().poll();
        }
        
        @Override
        public void start() {
        }
        
        @Override
        public void stop() {
        }
        
        @Override
        public void reset() {
        }
        
        @Override
        public Map<String, Timings> getTimings() {
            return Map.of();
        }
    }
    
    @Override
    public void register(TypeRegistry registry) {
        super.register(registry);
        registry.registerLoader(BlockState.class, (type, o, loader, depth) -> handle.createBlockState((String) o))
            .registerLoader(PlatformBiome.class, (type, o, loader, depth) -> {
                String id = (String) o;
                if(!id.startsWith("minecraft:")) throw new LoadException("Invalid biome identifier " + id, depth);
                return new BukkitPlatformBiome(org.bukkit.block.Biome.valueOf(id.toUpperCase(Locale.ROOT).substring(10)));
            })
            .registerLoader(EntityType.class, (type, o, loader, depth) -> EntityType.valueOf((String) o));
    }
    
    /** Stands for the Terra addon that places Nexo blocks and furniture. Blocks are placed, furniture is only counted. */
    private final class NexoAddon implements BaseAddon {
        @Override
        public void initialize() {
            getEventManager().getHandler(FunctionalEventHandler.class)
                .register(this, ConfigPackPreLoadEvent.class)
                .then(event -> {
                    var pack = event.getPack();
                    pack.registerShortcut(Palette.class, "NEXO", (loader, id, depth) -> {
                        BlockState state = nexo.block(id, handle);
                        return fake(Palette.class, id, (proxy, method, args) -> state);
                    });
                    pack.registerShortcut(Structure.class, "NEXO", (loader, id, depth) -> {
                        BlockState state = nexo.block(id, handle);
                        return fake(Structure.class, id, (proxy, method, args) -> {
                            if(args[0] instanceof Integer) ((com.dfsek.terra.api.world.WritableWorld) args[3]).setBlockState((int) args[0], (int) args[1], (int) args[2], state, false);
                            return true;
                        });
                    });
                    pack.registerShortcut(Structure.class, "FURNITURE", (loader, id, depth) -> fake(Structure.class, id, (proxy, method, args) -> {
                        for(Object arg : args) if(arg instanceof PreviewWorld world) world.furniture(id);
                        return true;
                    }));
                })
                .failThrough()
                .global();
        }
        
        @Override
        public ca.solostudios.strata.version.Version getVersion() {
            return ca.solostudios.strata.Versions.getVersion(0, 1, 0);
        }
        
        @Override
        public String getID() {
            return "vernearth-utils";
        }
    }
    
    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, String id, InvocationHandler action) {
        return (T) Proxy.newProxyInstance(PreviewPlatform.class.getClassLoader(), new Class[]{ type }, (proxy, method, args) -> switch(method.getName()) {
            case "hashCode" -> id.hashCode();
            case "equals" -> proxy == args[0];
            case "toString", "getID" -> id;
            case "get", "generate" -> action.invoke(proxy, method, args);
            default -> method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
        });
    }
}
