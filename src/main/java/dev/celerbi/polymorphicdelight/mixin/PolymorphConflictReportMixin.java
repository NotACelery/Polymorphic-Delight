package dev.celerbi.polymorphicdelight.mixin;

import com.illusivesoulworks.polymorph.server.PolymorphCommands;
import dev.celerbi.polymorphicdelight.server.ConflictReportCommand;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeManager;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = PolymorphCommands.class, remap = false)
public abstract class PolymorphConflictReportMixin {
  // Hook before Polymorph skips the export when its own scan finds no conflicts.
  @Inject(method = {"lambda$findConflicts$0", "lambda$findConflicts$4"},
      at = @At(value = "JUMP", opcode = Opcodes.IFLE),
      locals = LocalCapture.CAPTURE_FAILSOFT, cancellable = true, require = 0)
  private static void polymorphicDelight$writeCombinedReport(
      CommandSourceStack source, CallbackInfo callback, ServerLevel level,
      RecipeManager recipeManager, List<String> lines, int count) {
    if (ConflictReportCommand.writeCombinedReport(source, lines, count)) {
      callback.cancel();
    }
  }
}
