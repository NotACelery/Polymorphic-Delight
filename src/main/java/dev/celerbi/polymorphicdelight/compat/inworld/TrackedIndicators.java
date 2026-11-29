package dev.celerbi.polymorphicdelight.compat.inworld;

import com.illusivesoulworks.polymorph.api.inworld.PolymorphInWorld;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class TrackedIndicators {
  private static final Set<BlockEntity> TRACKED = Collections.newSetFromMap(new WeakHashMap<>());
  private TrackedIndicators() {}

  public static void track(BlockEntity entity) { TRACKED.add(entity); }

  public static void refresh(MinecraftServer server) {
    for (BlockEntity entity : new ArrayList<>(TRACKED)) {
      if (!(entity.getLevel() instanceof ServerLevel level) || level.getServer() != server) continue;
      if (!level.isLoaded(entity.getBlockPos()) || level.getBlockEntity(entity.getBlockPos()) != entity) {
        TRACKED.remove(entity);
        continue;
      }
      PolymorphInWorld.refresh(level, entity.getBlockPos());
    }
  }

  public static void clear() { TRACKED.clear(); }
}
