package com.dfsek.terra.addons.commands.packs;

import com.dfsek.terra.addons.manifest.api.AddonInitializer;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.inject.annotations.Inject;
import org.slf4j.*;


public class PacksCommandAddon implements AddonInitializer {
    public static final Logger logger = LoggerFactory.getLogger(PacksCommandAddon.class);
    
    @Inject
    private Platform platform;
    
    @Inject
    private BaseAddon addon;
    
    
    @Override
    public void initialize() {
//        platform.getEventManager()
//            .getHandler(FunctionalEventHandler.class)
//            .register(addon, PlatformPostInitializationEvent.class)
//            .then(event -> PacksCommandKt.packsCommand(platform));
    }
}
