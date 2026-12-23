package com.dfsek.terra.bukkit.util;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.lang.invoke.*;
import java.net.*;
import java.util.logging.Level;

public class ClassPathUtils {
  
  private static final MethodHandle ADD_URL_METHOD;
  
  static {
    try {
      // Safely obtain the addURL method
      MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(URLClassLoader.class, MethodHandles.lookup());
      ADD_URL_METHOD = lookup.findVirtual(URLClassLoader.class, "addURL", MethodType.methodType(void.class, URL.class));
    } catch (Exception e) {
      throw new ExceptionInInitializerError("Failed to initialize URL adder method handle: " + e);
    }
  }
  
  /**
   * Safely adds a JAR to the classpath
   *
   * @param classLoader ClassLoader to add the JAR to
   * @param file        JAR file to add
   * @return true if the JAR was added successfully
   */
  private static boolean addToClassPath(ClassLoader classLoader, File file) {
    if (!(classLoader instanceof URLClassLoader)) {
      return false;
    }
    
    try {
      ADD_URL_METHOD.invoke((URLClassLoader) classLoader, file.toURI().toURL());
      return true;
    } catch (Throwable e) {
      e.printStackTrace();
      return false;
    }
  }
  
  /**
   * Adds a JAR to the plugin's classpath
   *
   * @param plugin Plugin instance
   * @param file   JAR file to add
   * @return true if the JAR was added successfully
   */
  public static boolean addJarToClasspath(JavaPlugin plugin, File file) {
    try {
      if (!file.exists()) {
        plugin.getLogger().warning("File not found: " + file.getAbsolutePath());
        return false;
      }
      
      // Try the plugin's classloader first
      if (addToClassPath(plugin.getClass().getClassLoader(), file)) {
        plugin.getLogger().info("JAR added to classpath: " + file.getName());
        return true;
      }
      
      // If that fails, try the system classloader
      if (addToClassPath(ClassLoader.getSystemClassLoader(), file)) {
        plugin.getLogger().info("JAR added to system classpath: " + file.getName());
        return true;
      }
      
      plugin.getLogger().warning("Failed to add JAR to classpath: " + file.getName());
      return false;
      
    } catch (Exception e) {
      plugin.getLogger().log(Level.SEVERE, "Error adding JAR to classpath: " + file.getName(), e);
      return false;
    }
  }
  
  /**
   * Adds all JARs in a directory to the classpath
   *
   * @param plugin    Plugin instance
   * @param directory Directory containing the JARs
   * @return Number of JARs added successfully
   */
  public static int addJarsFromDirectory(JavaPlugin plugin, File directory) {
    if (!directory.isDirectory()) {
      plugin.getLogger().warning("Directory not found: " + directory.getAbsolutePath());
      return 0;
    }
    
    File[] files = directory.listFiles((dir, name) ->
      name.toLowerCase().endsWith(".jar"));
    
    if (files == null || files.length == 0) {
      plugin.getLogger().warning("No JAR files found in: " + directory.getAbsolutePath());
      return 0;
    }
    
    int count = 0;
    for (File file : files) {
      if (addJarToClasspath(plugin, file)) {
        count++;
      }
    }
    
    plugin.getLogger().info("Added " + count + " JAR(s) to the classpath");
    return count;
  }
}
