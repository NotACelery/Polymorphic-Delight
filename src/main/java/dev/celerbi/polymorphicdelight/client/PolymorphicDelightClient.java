package dev.celerbi.polymorphicdelight.client;

import com.illusivesoulworks.polymorph.api.client.PolymorphWidgets;
import dev.celerbi.polymorphicdelight.compat.inworld.InWorldRecipeProviders;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.api.ClientModInitializer;
import vectorwing.farmersdelight.client.gui.CookingPotScreen;

public final class PolymorphicDelightClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    ClientLifecycleEvents.CLIENT_STARTED.register(client -> InWorldRecipeProviders.registerAddonStoves());
    PolymorphWidgets.getInstance()
        .registerWidget(
            screen ->
                screen instanceof CookingPotScreen pot ? new CookingPotRecipesWidget(pot) : null);
  }
}
