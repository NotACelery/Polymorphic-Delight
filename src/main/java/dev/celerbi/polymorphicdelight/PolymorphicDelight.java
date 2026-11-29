package dev.celerbi.polymorphicdelight;

import dev.celerbi.polymorphicdelight.compat.inworld.TrackedIndicators;

import dev.celerbi.polymorphicdelight.compat.InteractionHandlers;
import dev.celerbi.polymorphicdelight.compat.PolymorphCompat;
import dev.celerbi.polymorphicdelight.compat.inworld.InWorldRecipeProviders;
import dev.celerbi.polymorphicdelight.selection.RecipeMatches;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import dev.celerbi.polymorphicdelight.server.ConflictReportCommand;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

public final class PolymorphicDelight implements ModInitializer {
  public static final String MOD_ID = "polymorphic_delight";

  @Override
  public void onInitialize() {
    PolymorphCompat.register();
    ServerLifecycleEvents.SERVER_STARTED.register(server -> InWorldRecipeProviders.registerAddonStoves());
    ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
      if (success) {
        RecipeMatches.clear();
        TrackedIndicators.refresh(server);
      }
    });
    UseBlockCallback.EVENT.register(InteractionHandlers::onUseBlock);
    CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
        ConflictReportCommand.register(dispatcher));
  }
}
