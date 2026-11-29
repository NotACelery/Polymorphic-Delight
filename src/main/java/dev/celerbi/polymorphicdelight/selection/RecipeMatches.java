package dev.celerbi.polymorphicdelight.selection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;

public final class RecipeMatches {
  private static final Map<Object, Map<RecipeType<?>, List<RecipeHolder<?>>>> BY_MANAGER =
      new WeakHashMap<>();

  private static long generation;

  public static long generation() { return generation; }

  private RecipeMatches() {}

  public static void clear() {
    synchronized (BY_MANAGER) {
      BY_MANAGER.clear();
      generation++;
    }
  }

  @SuppressWarnings("unchecked")
  public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> candidates(
      ServerLevel level, RecipeType<T> type) {
    Object manager = level.recipeAccess();
    Map<RecipeType<?>, List<RecipeHolder<?>>> index;
    synchronized (BY_MANAGER) {
      index = BY_MANAGER.get(manager);
      if (index == null) {
        index = new HashMap<>();
        for (RecipeHolder<?> entry : level.recipeAccess().getRecipes()) {
          index.computeIfAbsent(entry.value().getType(), ignored -> new ArrayList<>()).add(entry);
        }
        index.replaceAll((ignored, entries) -> {
          return List.copyOf(entries);
        });
        BY_MANAGER.put(manager, index);
      }
    }
    return (List<RecipeHolder<T>>) (List<?>) index.getOrDefault(type, List.of());
  }

  public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> find(
      ServerLevel level, RecipeType<T> type, I input) {
    List<RecipeHolder<T>> matches = new ArrayList<>();
    for (RecipeHolder<T> candidate : candidates(level, type)) {
      if (candidate.value().matches(input, level)) matches.add(candidate);
    }
    return matches;
  }
}
