package com.dfsek.terra.bukkit.structure.replacement;

import com.dfsek.tectonic.api.depth.DepthTracker;
import com.dfsek.tectonic.api.exception.LoadException;
import com.dfsek.tectonic.api.loader.ConfigLoader;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.terra.api.block.*;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import org.jetbrains.annotations.NotNull;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.reflect.AnnotatedType;
import java.util.*;
import java.util.regex.*;

/**
 * ReplacementSystemLoader v2.0
 * <p>
 * - Supports multiple input forms (DSL string, list, map)
 * - Normalizes strings such as "from -> to1:weight,to2" and flags (chance=..., update)
 * - Parses short-form conditions ("is:stone", "tag:#foo", "not:stone", "stone|dirt")
 * - Caches BlockState/BlockType via loader.loadType(...)
 * <p>
 * Note: assumes the classes ReplacementSystem, ReplacementRule, BlockReplacement,
 * ProbabilityCollection, BlockState, BlockType, Condition, ConfigLoader and DepthTracker
 * exist and have the fields/methods used by this code.
 */
public class ReplacementSystemLoader implements TypeLoader<ReplacementSystem> {
  
  // quick regex helpers for parsing flags in DSL strings
  private static final Pattern FLAG_PATTERN = Pattern.compile("(\\w+)=([^\\s]+)");
  private static final Pattern ARROW_SPLIT = Pattern.compile("->");
  private static final Pattern MATERIAL_SPLIT = Pattern.compile("\\s*,\\s*");
  
  @Override
  public ReplacementSystem load(@NotNull AnnotatedType annotatedType, @NotNull Object o, @NotNull ConfigLoader loader, DepthTracker depthTracker) throws LoadException {
    ReplacementSystem system = new ReplacementSystem();
    
    try {
      switch (o) {
        case String raw -> {
          // try the DSL parser first
          ParsedRule parsed = tryParseStringRule(raw);
          if (parsed != null) {
            ReplacementRule rule = buildRuleFromParsed(parsed, loader, depthTracker);
            system.addRule(rule);
          } else {
            // fallback: interpret as single block => replacements string (legacy)
            // try parsing as single-material list "a,b,c"
            List<BlockReplacement> reps = loadReplacements(raw, loader, depthTracker);
            if (!reps.isEmpty()) {
              ReplacementRule rule = new ReplacementRule();
              rule.setCondition(PositionAwareCondition.always());
              rule.replacements = reps;
              system.addRule(rule);
            }
          }
          return system;
        }
        case List<?> list -> {
          // each element can be string (DSL) or map structure
          for (Object item : list) {
            if (item instanceof String s) {
              ParsedRule parsed = tryParseStringRule(s);
              if (parsed != null) {
                system.addRule(buildRuleFromParsed(parsed, loader, depthTracker));
              } else {
                // try legacy replacement-only string as a single replacement group
                ReplacementRule rule = new ReplacementRule();
                rule.setCondition(PositionAwareCondition.always());
                rule.replacements = loadReplacements(s, loader, depthTracker);
                system.addRule(rule);
              }
            } else if (item instanceof Map<?, ?> map) {
              ReplacementRule rule = buildRuleFromMap(map, loader, depthTracker);
              system.addRule(rule);
            } else {
              // skip unknown element types gracefully
              // (could also throw if you prefer strictness)
            }
          }
          return system;
        }
        case Map<?, ?> map -> {
          // Map might be a single rule or map of multiple rules
          // If it contains keys like "rules" -> list, handle that
          if (map.containsKey("rules") && map.get("rules") instanceof List<?>) {
            for (Object ruleObj : (List<?>) map.get("rules")) {
              if (ruleObj instanceof String s) {
                ParsedRule parsed = tryParseStringRule(s);
                if (parsed != null) system.addRule(buildRuleFromParsed(parsed, loader, depthTracker));
                else {
                  ReplacementRule rule = new ReplacementRule();
                  rule.setCondition(PositionAwareCondition.always());
                  rule.replacements = loadReplacements(s, loader, depthTracker);
                  system.addRule(rule);
                }
              } else if (ruleObj instanceof Map<?, ?> ruleMap) {
                system.addRule(buildRuleFromMap(ruleMap, loader, depthTracker));
              }
            }
          } else {
            // single rule map
            system.addRule(buildRuleFromMap(map, loader, depthTracker));
          }
          return system;
        }
        default -> {
        }
      }
      
      throw new IllegalArgumentException("Invalid type for ReplacementSystem: " + o.getClass().getName());
    } catch (RuntimeException ex) {
      // wrap any runtime errors into LoadException so caller gets context
      throw new IllegalArgumentException("Failed to load ReplacementSystem: " + ex.getMessage(), ex);
    }
  }
  
  // ----------------------
  // Parsing helpers
  // ----------------------
  
  /**
   * Try parse a single-line DSL string like:
   * "stone -> dirt:3,gravel chance=0.2 update"
   * Returns ParsedRule if it succeeded or null if the string is not DSL-like.
   */
  private ParsedRule tryParseStringRule(String raw) {
    if (raw == null) return null;
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) return null;
    
    // Must contain arrow "->" to be considered as the DSL "from -> to"
    Matcher arrow = ARROW_SPLIT.matcher(trimmed);
    if (!arrow.find()) return null;
    
    // split exactly once on first "->"
    String[] split = ARROW_SPLIT.split(trimmed, 2);
    if (split.length != 2) return null;
    
    String left = split[0].trim();
    String rightAndFlags = split[1].trim();
    
    // Extract inline flags (e.g., "chance=0.2", "update", "update=false")
    Double chance = null;
    Boolean update = null;
    Map<String, String> inlineFlags = new Object2ObjectOpenHashMap<>();
    
    // flags can be appended anywhere on the right separated by whitespace
    // we'll separate by whitespace, but keep comma-separated materials intact
    // Strategy: find ' key=value ' patterns and also standalone tokens 'update' or 'update=false'
    Matcher flagMatcher = FLAG_PATTERN.matcher(rightAndFlags);
    while (flagMatcher.find()) {
      inlineFlags.put(flagMatcher.group(1).toLowerCase(Locale.ROOT), flagMatcher.group(2));
    }
    
    // boolean flags as words: "update" or "no-update"
    String[] tokens = rightAndFlags.split("\\s+");
    for (String t : tokens) {
      String tl = t.toLowerCase(Locale.ROOT);
      switch (tl) {
        case "update", "applyupdate" -> inlineFlags.put("update", "true");
        case "no-update", "update=false" -> inlineFlags.put("update", "false");
      }
    }
    
    if (inlineFlags.containsKey("chance")) {
      try {
        chance = Double.parseDouble(inlineFlags.get("chance"));
      } catch (NumberFormatException ignored) {
      }
    }
    if (inlineFlags.containsKey("update")) {
      update = Boolean.parseBoolean(inlineFlags.get("update"));
    }
    
    // The materials portion is the right side stripped of recognized flags
    // Remove flags from rightAndFlags to obtain the materials string
    String materialsPart = rightAndFlags;
    
    // remove all "key=value" occurrences
    materialsPart = materialsPart.replaceAll("\\b\\w+=[^\\s]+", "").trim();
    // remove standalone 'update' / 'no-update' tokens
    materialsPart = materialsPart.replaceAll("\\b(update|no-update|applyupdate)\\b", "").trim();
    
    if (materialsPart.isEmpty()) {
      // invalid: must specify replacement materials
      return null;
    }
    
    // Build parsed materials list
    List<ParsedMaterial> parsedMaterials = parseMaterialsInline(materialsPart);
    if (parsedMaterials.isEmpty()) return null;
    
    return new ParsedRule(left, parsedMaterials, chance, update);
  }
  
  /**
   * Parse inline materials like:
   * "dirt:3,gravel,stone:2"
   */
  private List<ParsedMaterial> parseMaterialsInline(String materialsPart) {
    List<ParsedMaterial> result = new ObjectArrayList<>();
    if (materialsPart == null || materialsPart.isBlank()) return result;
    
    // If materialsPart contains braces or a simple map-like structure, we won't try to interpret it here.
    // We focus on simple CSV with optional weights: "a:3,b:1".
    String[] parts = MATERIAL_SPLIT.split(materialsPart);
    for (String p : parts) {
      String item = p.trim();
      if (item.isEmpty()) continue;
      String[] pair = item.split(":", 2);
      String name = pair[0].trim();
      int weight = 1;
      if (pair.length == 2) {
        try {
          weight = Integer.parseInt(pair[1].trim());
        } catch (NumberFormatException ex) {
          // ignore bad weight => default to 1
        }
      }
      result.add(new ParsedMaterial(name, weight));
    }
    return result;
  }
  
  // ----------------------
  // Build objects from parsed data
  // ----------------------
  
  private ReplacementRule buildRuleFromParsed(ParsedRule parsed, ConfigLoader loader, DepthTracker depthTracker) {
    ReplacementRule rule = new ReplacementRule();
    
    // 1. Condition:
    rule.setCondition(parseConditionObj(parsed.from, loader, depthTracker));
    
    // 2. Chance (if provided):
    if (parsed.chance != null) rule.chance = parsed.chance;
    
    // 3. Replacements: create ONLY ONE BlockReplacement that holds all the options
    BlockReplacement combinedReplacement = new BlockReplacement();
    ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
    
    for (ParsedMaterial pm : parsed.materials) {
      BlockState bs = loadBlockState(pm.name, loader, depthTracker);
      // Add ALL target materials to the same ProbabilityCollection
      pc.add(bs, pm.weight);
    }
    
    // Configure the single BlockReplacement:
    combinedReplacement.replacements = pc;
    combinedReplacement.condition = PositionAwareCondition.always(); // By default, the condition inside the BR is always true in the DSL
    // parsed.update applies to this group
    combinedReplacement.applyUpdate = parsed.update != null ? parsed.update : Boolean.FALSE;
    
    // Add the combined BlockReplacement to the rule:
    rule.replacements = Collections.singletonList(combinedReplacement);
    
    return rule;
  }
  
  private ReplacementRule buildRuleFromMap(Map<?, ?> map, ConfigLoader loader, DepthTracker depthTracker) {
    ReplacementRule rule = new ReplacementRule();
    
    // Condition
    if (map.containsKey("if")) {
      rule.setCondition(loadCondition(map.get("if"), loader, depthTracker));
    } else if (map.containsKey("condition")) {
      rule.setCondition(loadCondition(map.get("condition"), loader, depthTracker));
    } else if (map.containsKey("from")) {
      rule.setCondition(loadCondition(map.get("from"), loader, depthTracker));
    } else {
      rule.setCondition(PositionAwareCondition.always());
    }
    
    // chance
    if (map.containsKey("chance")) {
      Object c = map.get("chance");
      if (c instanceof Number) rule.chance = ((Number) c).doubleValue();
      else {
        try {
          rule.chance = Double.parseDouble(String.valueOf(c));
        } catch (Exception ignored) {
        }
      }
    }
    
    // replacements: support "replace", "replacements", "blocks", "materials"
    Object replacementsObj = null;
    if (map.containsKey("replace")) replacementsObj = map.get("replace");
    else if (map.containsKey("replacements")) replacementsObj = map.get("replacements");
    else if (map.containsKey("blocks")) replacementsObj = map.get("blocks");
    else if (map.containsKey("materials")) replacementsObj = map.get("materials");
    
    if (replacementsObj != null) {
      rule.replacements = loadReplacements(replacementsObj, loader, depthTracker);
    } else {
      // If map itself has block->weight entries (map of string->number), treat as a single replacement group
      boolean looksLikeMaterialMap = true;
      for (Map.Entry<?, ?> e : map.entrySet()) {
        String k = String.valueOf(e.getKey());
        if (k.equalsIgnoreCase("if") || k.equalsIgnoreCase("condition") || k.equalsIgnoreCase("replace")
          || k.equalsIgnoreCase("replacements") || k.equalsIgnoreCase("chance") || k.equalsIgnoreCase("update")
          || k.equalsIgnoreCase("blocks") || k.equalsIgnoreCase("materials")) {
          continue;
        }
        // else we consider the entry as potential material
      }
      // fallback: create empty replacements
      if (rule.replacements == null) rule.replacements = Collections.emptyList();
    }
    
    return rule;
  }
  
  /**
   * Load replacements given multiple possible input formats:
   * - String: "a,b,c" or "a:2,b:1" OR "a|b if:cond" (NEW: uses | to separate BlockReplacement groups)
   * - List: ["a","b:2", {"if":...,"blocks": ...}]
   * - Map: {"a":2, "b":1} (material map) OR {"if":...,"blocks": ...} (single replacement group map)
   */
  private List<BlockReplacement> loadReplacements(Object replacementsObj, @NotNull ConfigLoader loader, DepthTracker depthTracker) throws LoadException {
    List<BlockReplacement> replacements = new ObjectArrayList<>();
    
    if (replacementsObj instanceof String s) {
      String trimmed = s.trim();
      if (trimmed.isEmpty()) return Collections.emptyList();
      
      // NEW: Check for group separator '|'
      if (trimmed.contains("|")) {
        // Split string into multiple BlockReplacement groups
        String[] ruleGroups = trimmed.split("\\s*\\|\\s*");
        for (String group : ruleGroups) {
          if (!group.trim().isEmpty()) {
            // Use the new parser for each group
            replacements.add(parseReplacementGroup(group, loader, depthTracker));
          }
        }
      } else {
        // Original logic for single material list/map
        // Example: "a,b:2" (always() condition applied implicitly)
        List<ParsedMaterial> mats = parseMaterialsInline(s);
        if (mats.isEmpty()) return Collections.emptyList();
        
        BlockReplacement br = new BlockReplacement();
        ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
        for (ParsedMaterial pm : mats) {
          pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
        }
        br.replacements = pc;
        br.condition = PositionAwareCondition.always();
        br.applyUpdate = Boolean.FALSE; // Default for simple string
        replacements.add(br);
      }
      return replacements;
    }
    
    // --- Logic for List<?> and Map<?,?> (no significant changes, kept for completeness) ---
    
    if (replacementsObj instanceof Map<?, ?> repMapCandidate) {
      // Check if repMapCandidate is a material map (string->number) or a rule-like map
      boolean isMaterialMap = true;
      for (Object key : repMapCandidate.keySet()) {
        if (!(key instanceof String k)) {
          isMaterialMap = false;
          break;
        }
        if (k.equalsIgnoreCase("if") || k.equalsIgnoreCase("condition") || k.equalsIgnoreCase("chance") || k.equalsIgnoreCase("update") || k.equalsIgnoreCase("blocks") || k.equalsIgnoreCase("materials")) {
          isMaterialMap = false;
          break;
        }
      }
      if (isMaterialMap) {
        // Material map {"dirt": 2, "stone": 1}
        BlockReplacement br = new BlockReplacement();
        ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
        for (Map.Entry<?, ?> entry : repMapCandidate.entrySet()) {
          String key = String.valueOf(entry.getKey());
          Object v = entry.getValue();
          int weight = 1;
          if (v instanceof Number) weight = ((Number) v).intValue();
          else {
            try {
              weight = Integer.parseInt(String.valueOf(v));
            } catch (Exception ignored) {
              throw new LoadException("Invalid weight for material '" + key + "': " + v, depthTracker);
            }
          }
          pc.add(loadBlockState(key, loader, depthTracker), weight);
        }
        br.replacements = pc;
        br.condition = PositionAwareCondition.always();
        br.applyUpdate = Boolean.FALSE;
        replacements.add(br);
        return replacements;
      }
      // else fall through to treat map as single replacement spec (handled by list logic below if wrapped)
    }
    
    if (replacementsObj instanceof List<?> list) {
      for (Object item : list) {
        if (item instanceof String sItem) {
          String trimmed = sItem.trim();
          if (trimmed.contains("|")) {
            String[] ruleGroups = trimmed.split("\\s*\\|\\s*");
            for (String group : ruleGroups) {
              if (!group.trim().isEmpty()) {
                replacements.add(parseReplacementGroup(group, loader, depthTracker));
              }
            }
          } else {
            // Simple string: "a,b:2"
            List<ParsedMaterial> mats = parseMaterialsInline(sItem);
            BlockReplacement br = new BlockReplacement();
            ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
            for (ParsedMaterial pm : mats) {
              pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
            }
            br.replacements = pc;
            br.condition = PositionAwareCondition.always();
            br.applyUpdate = Boolean.FALSE;
            replacements.add(br);
          }
        } else if (item instanceof Map<?, ?> itemMap) {
          // Map item: {"if":..., "blocks":...}
          BlockReplacement br = new BlockReplacement();
          
          // condition
          if (itemMap.containsKey("if") || itemMap.containsKey("condition")) {
            Object cond = itemMap.containsKey("if") ? itemMap.get("if") : itemMap.get("condition");
            br.condition = loadCondition(cond, loader, depthTracker);
          } else br.condition = PositionAwareCondition.always();
          
          // chance
          if (itemMap.containsKey("chance")) {
            Object ch = itemMap.get("chance");
            if (ch instanceof Number) br.chance = ((Number) ch).doubleValue();
            else {
              try {
                br.chance = Double.parseDouble(String.valueOf(ch));
              } catch (Exception ignored) {
              }
            }
          }
          
          // update/applyUpdate
          if (itemMap.containsKey("update")) {
            br.applyUpdate = Boolean.TRUE.equals(itemMap.get("update"));
          } else if (itemMap.containsKey("applyUpdate")) {
            br.applyUpdate = Boolean.TRUE.equals(itemMap.get("applyUpdate"));
          } else {
            br.applyUpdate = Boolean.FALSE;
          }
          
          // parse blocks/materials
          Object matsObj = null;
          if (itemMap.containsKey("blocks")) matsObj = itemMap.get("blocks");
          else if (itemMap.containsKey("materials")) matsObj = itemMap.get("materials");
          else {
            // If the map has direct block->weight pairs, but we are inside a list of maps,
            // we expect the map to be a rule map. If it's a materials map, it's simpler
            // to wrap it in a "blocks" key in the config to avoid ambiguity.
          }
          
          ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
          switch (matsObj) {
            case String sm -> {
              List<ParsedMaterial> pms = parseMaterialsInline(sm);
              for (ParsedMaterial pm : pms) pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
            }
            case List<?> ml -> {
              for (Object mm : ml) {
                if (mm instanceof String str) {
                  List<ParsedMaterial> pms = parseMaterialsInline(str);
                  for (ParsedMaterial pm : pms) pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
                } else if (mm instanceof Map<?, ?> mmMap) {
                  for (Map.Entry<?, ?> e : mmMap.entrySet()) {
                    String key = String.valueOf(e.getKey());
                    Object v = e.getValue();
                    int weight = 1;
                    if (v instanceof Number) weight = ((Number) v).intValue();
                    else {
                      try {
                        weight = Integer.parseInt(String.valueOf(v));
                      } catch (Exception ignored) {
                      }
                    }
                    pc.add(loadBlockState(key, loader, depthTracker), weight);
                  }
                }
              }
            }
            case Map<?, ?> mm -> {
              for (Map.Entry<?, ?> e : mm.entrySet()) {
                String key = String.valueOf(e.getKey());
                Object v = e.getValue();
                int weight = 1;
                if (v instanceof Number) weight = ((Number) v).intValue();
                else {
                  try {
                    weight = Integer.parseInt(String.valueOf(v));
                  } catch (Exception ignored) {
                  }
                }
                pc.add(loadBlockState(key, loader, depthTracker), weight);
              }
            }
            case null, default ->
              throw new LoadException("Block replacement rule map is missing 'blocks' or 'materials' key: " + itemMap, depthTracker);
          }
          br.replacements = pc;
          replacements.add(br);
        }
      }
      return replacements;
    }
    
    // Treat map as single material->weight map (fallback for non-list input)
    if (replacementsObj instanceof Map<?, ?> m) {
      // Since we checked for rule keys above (isMaterialMap), we assume it is a rule map here.
      // If it's a material map, the first check inside String s/Map m logic should handle it.
      // For simplicity and alignment with the initial check: treat it as a single rule map (BlockReplacement)
      
      BlockReplacement br = new BlockReplacement();
      
      // condition (if we reach here, it's a single BR map)
      if (m.containsKey("if") || m.containsKey("condition")) {
        Object cond = m.containsKey("if") ? m.get("if") : m.get("condition");
        br.condition = loadCondition(cond, loader, depthTracker);
      } else br.condition = PositionAwareCondition.always();
      
      // chance
      if (m.containsKey("chance")) {
        Object ch = m.get("chance");
        if (ch instanceof Number) br.chance = ((Number) ch).doubleValue();
        else {
          try {
            br.chance = Double.parseDouble(String.valueOf(ch));
          } catch (Exception ignored) {
          }
        }
      }
      
      // update/applyUpdate
      if (m.containsKey("update")) {
        br.applyUpdate = Boolean.TRUE.equals(m.get("update"));
      } else if (m.containsKey("applyUpdate")) {
        br.applyUpdate = Boolean.TRUE.equals(m.get("applyUpdate"));
      } else {
        br.applyUpdate = Boolean.FALSE;
      }
      
      // parse blocks/materials
      Object matsObj = m.containsKey("blocks") ? m.get("blocks") : m.get("materials");
      
      if (matsObj == null) {
        // Check if map contains direct material keys (e.g., {"stone": 1, "dirt": 2})
        Map<String, Object> maybeMaterials = new Object2ObjectLinkedOpenHashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) {
          if (e.getKey() instanceof String key) {
            if (key.equalsIgnoreCase("if") || key.equalsIgnoreCase("chance") || key.equalsIgnoreCase("update") || key.equalsIgnoreCase("applyUpdate"))
              continue;
            maybeMaterials.put(key, e.getValue());
          }
        }
        if (!maybeMaterials.isEmpty()) matsObj = maybeMaterials;
      }
      
      ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
      if (matsObj instanceof String sm) {
        List<ParsedMaterial> pms = parseMaterialsInline(sm);
        for (ParsedMaterial pm : pms) pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
      } else if (matsObj instanceof Map<?, ?> mm) {
        for (Map.Entry<?, ?> e : mm.entrySet()) {
          String key = String.valueOf(e.getKey());
          Object v = e.getValue();
          int weight = 1;
          if (v instanceof Number) weight = ((Number) v).intValue();
          else {
            try {
              weight = Integer.parseInt(String.valueOf(v));
            } catch (Exception ignored) {
            }
          }
          pc.add(loadBlockState(key, loader, depthTracker), weight);
        }
      } else {
        throw new LoadException("Block replacement map is missing 'blocks', 'materials', or direct block keys.", depthTracker);
      }
      
      br.replacements = pc;
      replacements.add(br);
      return replacements;
    }
    
    // unknown format -> empty list
    return replacements;
  }
  
  /**
   * Load replacements given multiple possible input formats:
   * - String: "a,b,c" or "a:2,b:1"
   * - List: ["a","b:2", {"if":...,"blocks": ...}]
   * - Map: {"a":2, "b":1}
   */
  private List<BlockReplacement> loadReplacements2(Object replacementsObj, @NotNull ConfigLoader loader, DepthTracker depthTracker) {
    List<BlockReplacement> replacements = new ObjectArrayList<>();
    
    if (replacementsObj instanceof String s) {
      // "a,b:2"
      List<ParsedMaterial> mats = parseMaterialsInline(s);
      BlockReplacement br = new BlockReplacement();
      ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
      for (ParsedMaterial pm : mats) {
        pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
      }
      br.replacements = pc;
      br.condition = PositionAwareCondition.always();
      replacements.add(br);
      return replacements;
    }
    
    if (replacementsObj instanceof Map<?, ?> repMapCandidate) {
      // Check if repMapCandidate is a material map (string->number) or a rule-like map
      boolean isMaterialMap = true;
      for (Object key : repMapCandidate.keySet()) {
        if (!(key instanceof String k)) {
          isMaterialMap = false;
          break;
        }
        if (k.equalsIgnoreCase("if") || k.equalsIgnoreCase("condition") || k.equalsIgnoreCase("chance") || k.equalsIgnoreCase("update") || k.equalsIgnoreCase("blocks") || k.equalsIgnoreCase("materials")) {
          isMaterialMap = false;
          break;
        }
      }
      if (isMaterialMap) {
        BlockReplacement br = new BlockReplacement();
        ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
        for (Map.Entry<?, ?> entry : repMapCandidate.entrySet()) {
          String key = String.valueOf(entry.getKey());
          Object v = entry.getValue();
          int weight = 1;
          if (v instanceof Number) weight = ((Number) v).intValue();
          else {
            try {
              weight = Integer.parseInt(String.valueOf(v));
            } catch (Exception ignored) {
            }
          }
          pc.add(loadBlockState(key, loader, depthTracker), weight);
        }
        br.replacements = pc;
        br.condition = PositionAwareCondition.always();
        replacements.add(br);
        return replacements;
      }
      // else fall through to treat map as single replacement spec
    }
    
    if (replacementsObj instanceof List<?> list) {
      for (Object item : list) {
        if (item instanceof String sItem) {
          // "a,b:2"
          List<ParsedMaterial> mats = parseMaterialsInline(sItem);
          BlockReplacement br = new BlockReplacement();
          ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
          for (ParsedMaterial pm : mats) {
            pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
          }
          br.replacements = pc;
          br.condition = PositionAwareCondition.always();
          replacements.add(br);
        } else if (item instanceof Map<?, ?> itemMap) {
          BlockReplacement br = new BlockReplacement();
          // condition
          if (itemMap.containsKey("if") || itemMap.containsKey("condition")) {
            Object cond = itemMap.containsKey("if") ? itemMap.get("if") : itemMap.get("condition");
            br.condition = loadCondition(cond, loader, depthTracker);
          } else br.condition = PositionAwareCondition.always();
          
          // chance
          if (itemMap.containsKey("chance")) {
            Object ch = itemMap.get("chance");
            if (ch instanceof Number) br.chance = ((Number) ch).doubleValue();
            else {
              try {
                br.chance = Double.parseDouble(String.valueOf(ch));
              } catch (Exception ignored) {
              }
            }
          }
          
          // update/applyUpdate
          if (itemMap.containsKey("update")) {
            br.applyUpdate = Boolean.TRUE.equals(itemMap.get("update"));
          } else if (itemMap.containsKey("applyUpdate")) {
            br.applyUpdate = Boolean.TRUE.equals(itemMap.get("applyUpdate"));
          } else {
            br.applyUpdate = Boolean.FALSE;
          }
          
          // parse blocks/materials
          Object matsObj = null;
          if (itemMap.containsKey("blocks")) matsObj = itemMap.get("blocks");
          else if (itemMap.containsKey("materials")) matsObj = itemMap.get("materials");
          else {
            // If the map has direct block->weight pairs
            Map<String, Object> maybeMaterials = new Object2ObjectLinkedOpenHashMap<>();
            for (Map.Entry<?, ?> e : itemMap.entrySet()) {
              if (e.getKey() instanceof String key) {
                if (key.equalsIgnoreCase("if") || key.equalsIgnoreCase("chance") || key.equalsIgnoreCase("update") || key.equalsIgnoreCase("applyUpdate"))
                  continue;
                maybeMaterials.put(key, e.getValue());
              }
            }
            if (!maybeMaterials.isEmpty()) matsObj = maybeMaterials;
          }
          
          ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
          if (matsObj instanceof String sm) {
            List<ParsedMaterial> pms = parseMaterialsInline(sm);
            for (ParsedMaterial pm : pms) pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
          } else if (matsObj instanceof List<?> ml) {
            for (Object mm : ml) {
              if (mm instanceof String str) {
                List<ParsedMaterial> pms = parseMaterialsInline(str);
                for (ParsedMaterial pm : pms) pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
              } else if (mm instanceof Map<?, ?> mmMap) {
                for (Map.Entry<?, ?> e : mmMap.entrySet()) {
                  String key = String.valueOf(e.getKey());
                  Object v = e.getValue();
                  int weight = 1;
                  if (v instanceof Number) weight = ((Number) v).intValue();
                  else {
                    try {
                      weight = Integer.parseInt(String.valueOf(v));
                    } catch (Exception ignored) {
                    }
                  }
                  pc.add(loadBlockState(key, loader, depthTracker), weight);
                }
              }
            }
          } else if (matsObj instanceof Map<?, ?> mm) {
            for (Map.Entry<?, ?> e : mm.entrySet()) {
              String key = String.valueOf(e.getKey());
              Object v = e.getValue();
              int weight = 1;
              if (v instanceof Number) weight = ((Number) v).intValue();
              else {
                try {
                  weight = Integer.parseInt(String.valueOf(v));
                } catch (Exception ignored) {
                }
              }
              pc.add(loadBlockState(key, loader, depthTracker), weight);
            }
          }
          br.replacements = pc;
          replacements.add(br);
        }
      }
      return replacements;
    }
    
    if (replacementsObj instanceof Map<?, ?> m) {
      // treat as material->weight map
      BlockReplacement br = new BlockReplacement();
      ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
      for (Map.Entry<?, ?> e : m.entrySet()) {
        String key = String.valueOf(e.getKey());
        Object v = e.getValue();
        int weight = 1;
        if (v instanceof Number) weight = ((Number) v).intValue();
        else {
          try {
            weight = Integer.parseInt(String.valueOf(v));
          } catch (Exception ignored) {
          }
        }
        pc.add(loadBlockState(key, loader, depthTracker), weight);
      }
      br.replacements = pc;
      br.condition = PositionAwareCondition.always();
      replacements.add(br);
      return replacements;
    }
    
    // unknown format -> empty list
    return replacements;
  }
  
  // ----------------------
  // Condition parsing (extends existing method in original)
  // ----------------------
  
  private PositionAwareCondition loadCondition(Object conditionObj, @NotNull ConfigLoader loader, DepthTracker depthTracker) {
    switch (conditionObj) {
      case null -> {
        return PositionAwareCondition.always();
      }
      case String cond -> {
        // simple slash-friendly parsing: allow "is:stone", "tag:#tag", "not:stone", "stone|dirt", "stone&solid"
        cond = cond.trim();
        if (cond.isEmpty()) return PositionAwareCondition.always();
        
        // OR separated by '|' or ',' or ' or '
        if (cond.contains("|") || cond.contains(",")) {
          String[] parts = cond.split("[|,]");
          PositionAwareCondition[] arr = Arrays.stream(parts).map(String::trim).map(s -> loadCondition(s, loader, depthTracker)).toArray(PositionAwareCondition[]::new);
          return PositionAwareCondition.or(arr);
        }
        
        // AND separated by '&' or ' & ' or ' and '
        if (cond.contains("&") || cond.contains("&&")) {
          String[] parts = cond.split("&|&&");
          PositionAwareCondition[] arr = Arrays.stream(parts).map(String::trim).map(s -> loadCondition(s, loader, depthTracker)).toArray(PositionAwareCondition[]::new);
          return PositionAwareCondition.and(arr);
        }
        
        // not:
        if (cond.startsWith("not:")) {
          PositionAwareCondition inner = loadCondition(cond.substring(4), loader, depthTracker);
          return PositionAwareCondition.not(inner);
        }
        
        // direct keywords
        switch (cond.toLowerCase(Locale.ROOT)) {
          case "always":
            return PositionAwareCondition.always();
          case "air":
            return PositionAwareCondition.isAir();
          case "solid":
            return PositionAwareCondition.isSolid();
          case "liquid":
            return PositionAwareCondition.isLiquid();
        }
        
        if (cond.startsWith("is:")) {
          return PositionAwareCondition.is(loader.loadType(BlockType.class, cond.substring(3), depthTracker));
        }
        
        if (cond.startsWith("tag:")) {
          // tag: #foo or tag:foo
          String tag = cond.substring(4).trim();
          if (tag.startsWith("#")) tag = tag.substring(1);
          return PositionAwareCondition.isTagged(loader.loadType(Tag.class, tag, depthTracker));
        }
        
        if (cond.startsWith("every:")) {
          return PositionAwareCondition.every(Integer.parseInt(cond.substring(6)));
        }
        
        if (cond.startsWith("everyX:")) {
          return PositionAwareCondition.everyX(Integer.parseInt(cond.substring(7)));
        }
        
        if (cond.startsWith("everyY:")) {
          return PositionAwareCondition.everyY(Integer.parseInt(cond.substring(7)));
        }
        
        if (cond.startsWith("everyZ:")) {
          return PositionAwareCondition.everyZ(Integer.parseInt(cond.substring(7)));
        }
        
        // origin height
        if (cond.startsWith("origin-height:")) {
          var value = cond.substring(14).trim();
          if (value.contains("-")) {
            var split = value.split("-", 2);
            var min = Integer.parseInt(split[0]);
            var max = Integer.parseInt(split[1]);
            return PositionAwareCondition.originHeightRange(min, max);
          } else {
            var number = Integer.parseInt(value);
            return PositionAwareCondition.originHeightRange(number, number + 1);
          }
        }
        
        // height
        if (cond.startsWith("height:")) {
          var value = cond.substring(7).trim();
          if (value.contains("-")) {
            var split = value.split("-", 2);
            var min = Integer.parseInt(split[0]);
            var max = Integer.parseInt(split[1]);
            return PositionAwareCondition.heightRange(min, max);
          } else {
            var number = Integer.parseInt(value);
            return PositionAwareCondition.heightRange(number, number + 1);
          }
        }
        
        // fallback: interpret as block type name directly
        return PositionAwareCondition.is(loader.loadType(BlockType.class, cond, depthTracker));
        
        // fallback: interpret as block type name directly
      }
      
      
      // map/dsl style as in previous implementation
      case Map<?, ?> condMap -> {
        Object typeObj = condMap.get("type");
        if (typeObj == null) {
          // try keys like "is", "tag", "and", "or"
          if (condMap.containsKey("is"))
            return PositionAwareCondition.is(loader.loadType(BlockType.class, condMap.get("is"), depthTracker));
          if (condMap.containsKey("tag"))
            return PositionAwareCondition.isTagged(loader.loadType(Tag.class, condMap.get("tag").toString(), depthTracker));
          if (condMap.containsKey("and")) {
            Object andObj = condMap.get("and");
            if (andObj instanceof List<?> lst) {
              List<PositionAwareCondition> list = new ObjectArrayList<>();
              for (Object item : lst) list.add(loadCondition(item, loader, depthTracker));
              return PositionAwareCondition.and(list.toArray(new PositionAwareCondition[0]));
            }
          }
          if (condMap.containsKey("or")) {
            Object orObj = condMap.get("or");
            if (orObj instanceof List<?> lst) {
              List<PositionAwareCondition> list = new ObjectArrayList<>();
              for (Object item : lst) list.add(loadCondition(item, loader, depthTracker));
              return PositionAwareCondition.or(list.toArray(new PositionAwareCondition[0]));
            }
          }
          // fallback
          return PositionAwareCondition.always();
        }
        
        String type = String.valueOf(typeObj);
        switch (type) {
          case "is":
            return PositionAwareCondition.is(loader.loadType(BlockType.class, condMap.get("block"), depthTracker));
          case "is_tagged":
            return PositionAwareCondition.isTagged(loader.loadType(Tag.class, condMap.get("tag").toString(), depthTracker));
          case "and": {
            List<PositionAwareCondition> conditions = new ObjectArrayList<>();
            Object arr = condMap.get("conditions");
            if (arr instanceof List<?>) {
              for (Object c : (List<?>) arr) conditions.add(loadCondition(c, loader, depthTracker));
            }
            return PositionAwareCondition.and(conditions.toArray(new PositionAwareCondition[0]));
          }
          case "or": {
            List<PositionAwareCondition> conditions = new ObjectArrayList<>();
            Object arr = condMap.get("conditions");
            if (arr instanceof List<?>) {
              for (Object c : (List<?>) arr) conditions.add(loadCondition(c, loader, depthTracker));
            }
            return PositionAwareCondition.or(conditions.toArray(new PositionAwareCondition[0]));
          }
          case "not": {
            Object inner = condMap.get("condition");
            return PositionAwareCondition.not(loadCondition(inner, loader, depthTracker));
          }
          default:
            return PositionAwareCondition.always();
        }
      }
      default -> {
      
      }
    }
    
    // unknown type
    return PositionAwareCondition.always();
  }
  
  // ----------------------
  // Parsing BlockReplacement Group from String
  // ----------------------
  
  /**
   * Parses a string representing a single BlockReplacement group, which may contain
   * replacements, an optional condition (if:...), chance, and update flags.
   * Example: "dirt:3,gravel:1 if:is:air chance=0.5 update"
   */
  private BlockReplacement parseReplacementGroup(String raw, @NotNull ConfigLoader loader, DepthTracker depthTracker) throws LoadException {
    BlockReplacement br = new BlockReplacement();
    String materialsPart = raw.trim();
    
    // 1. Extract and process flags (chance/update) and condition (if/condition)
    Double chance = null;
    Boolean update = null;
    PositionAwareCondition condition = PositionAwareCondition.always();
    Map<String, String> inlineFlags = new Object2ObjectOpenHashMap<>();
    
    // Find all tokens in the string (separated by whitespace)
    String[] tokens = materialsPart.split("\\s+");
    StringBuilder materialsBuilder = new StringBuilder();
    
    // Iterate over tokens to separate materials from conditions/flags
    for (String t : tokens) {
      String tl = t.toLowerCase(Locale.ROOT);
      
      if (tl.startsWith("chance=")) {
        try {
          chance = Double.parseDouble(t.substring(7));
          inlineFlags.put("chance", t.substring(7));
        } catch (NumberFormatException ignored) {
        }
      } else if (tl.startsWith("if:") || tl.startsWith("condition:")) {
        // Found inline condition in the group
        String condString = t.substring(t.indexOf(':') + 1);
        condition = loadCondition(condString, loader, depthTracker);
        inlineFlags.put("condition", condString);
      } else if (tl.equals("update") || tl.equals("applyupdate")) {
        update = true;
        inlineFlags.put("update", "true");
      } else if (tl.equals("no-update") || tl.equals("update=false")) {
        update = false;
        inlineFlags.put("update", "false");
      } else if (t.contains("=")) {
        // General key=value flag (handled by regex in original DSL, but safer to check here)
        try {
          String[] parts = t.split("=", 2);
          inlineFlags.put(parts[0].toLowerCase(Locale.ROOT), parts[1]);
        } catch (Exception ignored) {
        }
      } else {
        // Assume it's part of the materials string (comma-separated material:weight)
        if (!materialsBuilder.isEmpty()) {
          materialsBuilder.append(",");
        }
        materialsBuilder.append(t);
      }
    }
    
    // The final materials part (e.g., "dirt:3,gravel:1")
    materialsPart = materialsBuilder.toString();
    
    // 2. Load Replacements
    List<ParsedMaterial> mats = parseMaterialsInline(materialsPart);
    if (mats.isEmpty()) {
      throw new LoadException("Replacement group must define materials (e.g., 'dirt' or 'stone:2,dirt') in: " + raw, depthTracker);
    }
    
    ProbabilityCollection<BlockState> pc = new ProbabilityCollection<>();
    for (ParsedMaterial pm : mats) {
      pc.add(loadBlockState(pm.name, loader, depthTracker), pm.weight);
    }
    br.replacements = pc;
    
    // 3. Apply Flags/Condition
    br.condition = condition;
    if (chance != null) br.chance = chance;
    br.applyUpdate = update != null ? update : Boolean.FALSE;
    
    return br;
  }
  
  // wrapper to try parsing a string-ish condition first, else delegate to loadCondition
  private PositionAwareCondition parseConditionObj(Object o, ConfigLoader loader, DepthTracker depthTracker) {
    if (o == null) return PositionAwareCondition.always();
    if (o instanceof String s) return loadCondition(s, loader, depthTracker);
    return loadCondition(o, loader, depthTracker);
  }
  
  // ----------------------
  // Loader cache wrappers
  // ----------------------
  
  private BlockState loadBlockState(String key, ConfigLoader loader, DepthTracker depthTracker) {
    return loader.loadType(BlockState.class, key.trim(), depthTracker);
  }
  
  private BlockType loadBlockType(String key, ConfigLoader loader, DepthTracker depthTracker) {
    return loader.loadType(BlockType.class, key.trim(), depthTracker);
  }
  
  // ----------------------
  // Simple thin wrappers for Condition.from strings (for building rules)
  // ----------------------
  
  private PositionAwareCondition parseConditionObj(String condString, ConfigLoader loader, DepthTracker depthTracker) {
    return loadCondition(condString, loader, depthTracker);
  }
  
  // ----------------------
  // Small helper records for parsing
  // ----------------------
  
  /**
   * @param from condition part (string expression)
   */
  private record ParsedRule(String from, List<ParsedMaterial> materials, Double chance, Boolean update) {
  }
  
  private record ParsedMaterial(String name, int weight) {
  }
}
