package dev.celerbi.polymorphicdelight.compat.inworld;

import com.illusivesoulworks.polymorph.api.inworld.PolymorphInWorld;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import vectorwing.farmersdelight.common.block.AbstractStoveBlock;
import vectorwing.farmersdelight.common.registry.ModBlocks;

public final class InWorldRecipeProviders {
  private InWorldRecipeProviders() {}

  public static void register() {
    PolymorphInWorld.register(ModBlocks.CUTTING_BOARD.get(), new CuttingBoardInWorldProvider());
    PolymorphInWorld.register(ModBlocks.SKILLET.get(), new HeatInWorldProvider(false));
    PolymorphInWorld.register(ModBlocks.STOVE.get(), new HeatInWorldProvider(true));
    registerAddonStoves();
  }

  public static void registerAddonStoves() {
    for (Block block : BuiltInRegistries.BLOCK) {
      if (block != ModBlocks.STOVE.get() && block instanceof AbstractStoveBlock) {
        PolymorphInWorld.register(block, new HeatInWorldProvider(true, true));
      }
    }
  }
}
