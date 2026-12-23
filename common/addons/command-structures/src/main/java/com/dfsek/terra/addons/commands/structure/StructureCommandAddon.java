package com.dfsek.terra.addons.commands.structure;

import com.dfsek.terra.addons.manifest.api.AddonInitializer;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.inject.annotations.Inject;

public class StructureCommandAddon implements AddonInitializer {
    @Inject
    private Platform platform;
    
    @Inject
    private BaseAddon addon;
    
    @Override
    public void initialize() {
//        platform.getEventManager()
//            .getHandler(FunctionalEventHandler.class)
//            .register(addon, PlatformPostInitializationEvent.class)
//            .global()
//            .failThrough()
//            .then(event -> StructureCommandKt.structureCommand(platform));

    }
}
