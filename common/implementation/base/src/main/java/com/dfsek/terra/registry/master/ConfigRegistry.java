/*
 * This file is part of Terra.
 *
 * Terra is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Terra is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Terra.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.dfsek.terra.registry.master;

import com.dfsek.terra.config.diagnostic.PackReports;
import com.dfsek.tectonic.api.exception.ConfigException;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.util.reflection.TypeKey;
import com.dfsek.terra.config.pack.ConfigPackImpl;
import com.dfsek.terra.registry.OpenRegistryImpl;
import org.slf4j.*;

import java.io.*;
import java.util.Objects;
import java.util.zip.ZipFile;


/**
 * Class to hold config packs
 */
public class ConfigRegistry extends OpenRegistryImpl<ConfigPack> {
  private static final Logger logger = LoggerFactory.getLogger(ConfigRegistry.class);
  
  public ConfigRegistry() {
    super(TypeKey.of(ConfigPack.class));
  }
  
  public void load(File folder, Platform platform) throws ConfigException {
    ConfigPack pack = new ConfigPackImpl(folder, platform);
    pack.getContext().put(com.dfsek.terra.config.pack.PackVersion.of(folder));
    registerChecked(pack.getRegistryKey(), pack);
    PackReports.loaded(folder, pack.getID());
  }
  
  public boolean loadAll(Platform platform) {
    boolean valid = true;
    File packsFolder = new File(platform.getDataFolder(), "packs");
    packsFolder.mkdirs();
    PackReports.start(platform.getDataFolder());
    for (File dir : Objects.requireNonNull(packsFolder.listFiles(File::isDirectory))) {
      try {
        PackReports.begin(dir);
        load(dir, platform);
      } catch (RuntimeException | LinkageError e) { // one broken pack can't keep the others from loading
        PackReports.failed(dir, e);
        valid = false;
      }
    }
    for (File zip : Objects.requireNonNull(
      packsFolder.listFiles(file -> file.getName().endsWith(".zip") || file.getName().endsWith(".terra")))) {
      try {
        logger.info("Loading ZIP archive: {}", zip.getName());
        PackReports.begin(zip);
        load(new ZipFile(zip), platform);
      } catch (IOException | RuntimeException | LinkageError e) {
        PackReports.failed(zip, e);
        valid = false;
      }
    }
    PackReports.flush();
    return valid;
  }
  
  public void load(ZipFile file, Platform platform) throws ConfigException {
    ConfigPackImpl pack = new ConfigPackImpl(file, platform);
    pack.getContext().put(com.dfsek.terra.config.pack.PackVersion.of(new File(file.getName())));
    registerChecked(pack.getRegistryKey(), pack);
    PackReports.loaded(new File(file.getName()), pack.getID());
  }
}
