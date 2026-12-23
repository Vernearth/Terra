package com.dfsek.terra.addons.commands.addons;

import com.dfsek.terra.addons.manifest.api.AddonInitializer;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.inject.annotations.Inject;


public class AddonsCommandAddon implements AddonInitializer {
    @Inject
    private Platform platform;
    
    @Inject
    private BaseAddon addon;
    
    
    @Override
    public void initialize() {
//        platform.getEventManager()
//            .getHandler(FunctionalEventHandler.class)
//            .register(addon, PlatformPostInitializationEvent.class)
//            .then(event -> AddonCommandKt.addonsCommand(platform));
    }
}
