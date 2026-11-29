package dev.celerbi.polymorphicdelight.selection;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;

/** Uses Polymorph+ datapack priorities when available; preserves vanilla behavior otherwise. */
public final class LegacyRecipePriority {
  private static final Method PRIORITY = resolve();
  private static final Method HAS_PRIORITIES = resolvePresence();

  private static Method resolvePresence() {
    if (PRIORITY == null) return null;
    try { return PRIORITY.getDeclaringClass().getMethod("hasPackNamespaces"); }
    catch (ReflectiveOperationException | LinkageError unavailable) { return null; }
  }

  private LegacyRecipePriority() {}

  private static Method resolve() {
    try {
      return Class.forName("com.illusivesoulworks.polymorph.common.priority.RecipePriority")
          .getMethod("packRank", String.class);
    } catch (ReflectiveOperationException | LinkageError ignored) {
      return null;
    }
  }

  public static boolean hasPackPriorities() {
    if (HAS_PRIORITIES == null) return false;
    try {
      return Boolean.TRUE.equals(HAS_PRIORITIES.invoke(null));
    } catch (ReflectiveOperationException | LinkageError ignored) {
      return false;
    }
  }

  public static <T> T preferred(List<T> recipes, Function<T, ResourceLocation> identifier) {
    if (PRIORITY == null) return null;
    int bestRank = Integer.MAX_VALUE;
    T best = null;
    for (T recipe : recipes) {
      ResourceLocation id = identifier.apply(recipe);
      if (id == null) continue;
      try {
        int rank = (Integer) PRIORITY.invoke(null, id.getNamespace());
        if (rank < bestRank) {
          best = recipe;
          bestRank = rank;
        }
      } catch (ReflectiveOperationException | ClassCastException ignored) {
        return null;
      }
    }
    return best;
  }
}
