package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.bukkit.*;
import com.dfsek.terra.bukkit.util.VersionUtil;
import org.slf4j.*;


public interface Initializer {
  String NMS = VersionUtil.getMinecraftVersionInfo().toString().replace(".", "_");
  String TERRA_PACKAGE = Initializer.class.getPackageName();
  
  static boolean init(PlatformImpl platform) {
    Logger logger = LoggerFactory.getLogger(Initializer.class);
    
    Initializer initializer = constructInitializer();
    initializer.initialize(platform);
    
    return true;
  }
  
  static BukkitAddon nmsAddon(PlatformImpl platform) {
    Initializer initializer = constructInitializer();
    return initializer.getNMSAddon(platform);
  }
  
  private static Initializer constructInitializer() {
    return new NMSInitializer();
//
//    try {
//      Class<?> initializerClass = Class.forName("com.dfsek.terra.bukkit.nms.NMSInitializer");
//      try {
//        return (Initializer) initializerClass.getConstructor().newInstance();
//      } catch (ReflectiveOperationException e) {
//        throw new RuntimeException("Error initializing NMS bindings. Report this to Terra.", e);
//      }
//    } catch (ClassNotFoundException e) {
//      return null;
//    }
  }
  
  void initialize(PlatformImpl plugin);
  
  BukkitAddon getNMSAddon(PlatformImpl plugin);
}
