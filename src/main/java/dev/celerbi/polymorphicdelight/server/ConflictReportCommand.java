package dev.celerbi.polymorphicdelight.server;

import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;

public final class ConflictReportCommand {
  private static final Logger LOGGER = LoggerFactory.getLogger(ConflictReportCommand.class);
  private static final AtomicBoolean SCANNING = new AtomicBoolean();
  private static final String REPORT_NAME = "polymorphic-delight-conflicts.log";

  private ConflictReportCommand() {}

  public static void onRegisterCommands(RegisterCommandsEvent event) {
    register(event.getDispatcher());
  }

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(Commands.literal("polydelight")
        .requires(source -> source.hasPermission(2))
        .then(Commands.literal("conflicts").executes(context -> start(context.getSource()))));
  }

  private static int start(CommandSourceStack source) {
    if (!SCANNING.compareAndSet(false, true)) {
      source.sendFailure(Component.literal("Polymorphic Delight: a conflict scan is already running."));
      return 0;
    }

    final List<Section> sections;
    try {
      sections = snapshot(source);
    } catch (Exception exception) {
      SCANNING.set(false);
      LOGGER.error("Failed to collect recipe data for the conflict report", exception);
      source.sendFailure(Component.literal("Polymorphic Delight: unable to read recipes. Check the log."));
      return 0;
    }

    source.sendSuccess(() -> Component.literal("Polymorphic Delight: scanning recipe conflicts..."), false);
    Thread worker = new Thread(() -> {
      try {
        Report result = analyze(sections);
        Path reportPath = FMLPaths.GAMEDIR.get().resolve("logs").resolve(REPORT_NAME);
        Files.createDirectories(reportPath.getParent());
        Files.writeString(reportPath, result.text(), StandardCharsets.UTF_8);
        source.getServer().execute(() -> source.sendSuccess(
            () -> Component.literal("Polymorphic Delight: " + result.count()
                + " potentially conflicting recipe pairs. Report: logs/" + REPORT_NAME), false));
      } catch (Exception exception) {
        LOGGER.error("Failed to generate the recipe conflict report", exception);
        source.getServer().execute(() -> source.sendFailure(
            Component.literal("Polymorphic Delight: report failed. Check the game log.")));
      } finally {
        SCANNING.set(false);
      }
    }, "Polymorphic Delight conflict scan");
    worker.setContextClassLoader(Thread.currentThread().getContextClassLoader());
    worker.setDaemon(true);
    worker.start();
    return 1;
  }

  private static List<Section> snapshot(CommandSourceStack source) {
    var manager = source.getLevel().getRecipeManager();
    return List.of(
        new Section("Cooking Pot", collect(manager, ModRecipeTypes.COOKING.get())),
        new Section("Cutting Board", collect(manager, ModRecipeTypes.CUTTING.get())),
        new Section("Campfire Cooking", collect(manager, RecipeType.CAMPFIRE_COOKING)));
  }

  public static boolean writeCombinedReport(
      CommandSourceStack source, List<String> polymorphLines, int polymorphCount) {
    var server = source.getServer();
    final Report delight;
    try {
      delight = analyze(server.submit(() -> snapshot(source)).join());
    } catch (RuntimeException exception) {
      LOGGER.error("Failed to scan Polymorphic Delight recipes for the combined report", exception);
      server.execute(() -> source.sendFailure(
          Component.literal("Polymorphic Delight: unable to add recipe conflicts. Check the game log.")));
      return false;
    }
    String separator = System.lineSeparator();
    String original = String.join(separator, polymorphLines);
    String combined = original.isEmpty() ? delight.text()
        : original + separator + separator + delight.text();
    Path reportPath =
        FMLPaths.GAMEDIR.get().resolve("logs").resolve("conflicts.log");
    try {
      Files.createDirectories(reportPath.getParent());
      Files.writeString(reportPath, combined, StandardCharsets.UTF_8);
    } catch (IOException exception) {
      LOGGER.error("Failed to write the combined recipe conflict report", exception);
      server.execute(() -> source.sendFailure(
          Component.literal("Polymorphic Delight: report failed. Check the game log.")));
      return true;
    }
    server.execute(() -> source.sendSuccess(
        () -> Component.literal("Found " + (polymorphCount + delight.count())
            + " potential conflicts (" + polymorphCount + " Polymorph + " + delight.count()
            + " Polymorphic Delight). Report: logs/conflicts.log"), true));
    return true;
  }

  private static <I extends RecipeInput, T extends Recipe<I>> List<RecipeEntry> collect(
      RecipeManager manager, RecipeType<T> type) {
    List<RecipeEntry> result = new ArrayList<>();
    for (RecipeHolder<?> holder : manager.getAllRecipesFor(type)) {
      result.add(snapshot(holder.id().toString(), holder.value()));
    }
    result.sort(Comparator.comparing(RecipeEntry::id));
    return List.copyOf(result);
  }

  private static RecipeEntry snapshot(String id, Recipe<?> recipe) {
    List<IngredientChoice> ingredients = new ArrayList<>();
    for (Ingredient ingredient : recipe.getIngredients()) {
      if (ingredient.isEmpty()) continue;
      ingredients.add(choice(ingredient));
    }
    IngredientChoice tool = recipe instanceof CuttingBoardRecipe cuttingBoard
        ? choice(cuttingBoard.getTool()) : null;
    return new RecipeEntry(id, List.copyOf(ingredients), tool);
  }

  private static IngredientChoice choice(Ingredient ingredient) {
    return new IngredientChoice(Arrays.stream(ingredient.getItems())
        .filter(stack -> !stack.isEmpty())
        .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
        .collect(Collectors.toUnmodifiableSet()));
  }

  private static Report analyze(List<Section> sections) {
    StringBuilder output = new StringBuilder();
    output.append("Polymorphic Delight - Recipe conflict report\n");
    output.append("Potential conflicts are pairs with overlapping item and tool identities.\n");
    output.append("Custom ingredient predicates, components/NBT and outputs may refine these results.\n");
    output.append("Recipes are compared only within the same cooking system.\n");
    output.append("============================================================\n\n");
    int total = 0;
    for (Section section : sections) {
      List<RecipeEntry> recipes = section.recipes();
      List<String> pairs = new ArrayList<>();
      for (int i = 0; i < recipes.size(); i++) {
        RecipeEntry first = recipes.get(i);
        for (int j = i + 1; j < recipes.size(); j++) {
          RecipeEntry second = recipes.get(j);
          if (conflicts(first, second)) {
            pairs.add(first.id() + " <-> " + second.id());
          }
        }
      }
      total += pairs.size();
      output.append(section.name()).append(": ").append(pairs.size())
          .append(" potential pairs\n");
      if (pairs.isEmpty()) output.append("(none)\n");
      else for (String pair : pairs) output.append("- ").append(pair).append('\n');
      output.append('\n');
    }
    output.append("Total: ").append(total).append(" potential pairs\n");
    return new Report(output.toString(), total);
  }

  private static boolean conflicts(RecipeEntry left, RecipeEntry right) {
    if (left.ingredients().isEmpty() || left.ingredients().size() != right.ingredients().size())
      return false;
    if ((left.tool() == null) != (right.tool() == null)) return false;
    if (left.tool() != null && !overlaps(left.tool(), right.tool())) return false;
    return matching(left.ingredients(), right.ingredients(), 0, new boolean[right.ingredients().size()]);
  }

  private static boolean matching(List<IngredientChoice> left, List<IngredientChoice> right,
      int current, boolean[] used) {
    if (current == left.size()) return true;
    for (int index = 0; index < right.size(); index++) {
      if (used[index] || !overlaps(left.get(current), right.get(index))) continue;
      used[index] = true;
      if (matching(left, right, current + 1, used)) return true;
      used[index] = false;
    }
    return false;
  }

  private static boolean overlaps(IngredientChoice first, IngredientChoice second) {
    return !Collections.disjoint(first.candidates(), second.candidates());
  }

  private record IngredientChoice(Set<String> candidates) {}
  private record RecipeEntry(String id, List<IngredientChoice> ingredients, IngredientChoice tool) {}
  private record Section(String name, List<RecipeEntry> recipes) {}
  private record Report(String text, int count) {}
}
