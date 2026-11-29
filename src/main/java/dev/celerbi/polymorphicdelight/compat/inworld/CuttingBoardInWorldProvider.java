package dev.celerbi.polymorphicdelight.compat.inworld;

import com.illusivesoulworks.polymorph.api.PolymorphApi;
import com.illusivesoulworks.polymorph.api.inworld.Choices;
import com.illusivesoulworks.polymorph.api.inworld.IChoiceStore;
import com.illusivesoulworks.polymorph.api.inworld.IInWorldProvider;
import com.illusivesoulworks.polymorph.api.inworld.IndicatorSpot;
import com.illusivesoulworks.polymorph.api.inworld.Option;
import dev.celerbi.polymorphicdelight.selection.RecipeMatches;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipeInput;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;

public final class CuttingBoardInWorldProvider implements IInWorldProvider {

  private static final int CORNERS = 4;
  private static final Identifier[] KEYS = new Identifier[CORNERS];
  private static final IndicatorSpot[] SPOTS = new IndicatorSpot[CORNERS];

  static {
    IndicatorSpot corner = new IndicatorSpot(0.82f, 0.82f, 0.085f, 0.074f, true);
    for (int i = 0; i < CORNERS; i++) {
      KEYS[i] = Identifier.fromNamespaceAndPath("polymorphic_delight", "cutting_board_corner_" + i);
      SPOTS[i] = corner.turned(i);
    }
  }

  private final IChoiceStore store =
      new IChoiceStore() {
        @Override
        public Identifier get(Level level, BlockPos pos, Identifier key) {
          var data = recipeData(level, pos);
          return data == null ? null : data.getSelectedRecipeId();
        }

        @Override
        public void set(Level level, BlockPos pos, Identifier key, Identifier id) {
          var data = recipeData(level, pos);
          if (data == null) return;
          data.chooseRecipe(id);
          data.getOwner().setChanged();
        }
      };

  private static com.illusivesoulworks.polymorph.api.common.capability.IBlockEntityRecipeData
      recipeData(Level level, BlockPos pos) {
    if (!(level.getBlockEntity(pos) instanceof CuttingBoardBlockEntity board)) return null;
    return PolymorphApi.getInstance().getBlockEntityRecipeData(board);
  }

  private record Preview(int tick, long generation, ItemStack input, List<Option> options) {}
  private static final Map<CuttingBoardBlockEntity, Preview> PREVIEWS = new WeakHashMap<>();
  private static final Map<CuttingBoardBlockEntity, ItemStack> OBSERVED_TOOLS = new WeakHashMap<>();

  public static void rememberTool(CuttingBoardBlockEntity board, ItemStack tool) {
    OBSERVED_TOOLS.put(board, tool.copy());
    PREVIEWS.remove(board);
  }

  private static List<Option> options(ServerLevel level, CuttingBoardBlockEntity board) {
    if (board.isEmpty() || board.isItemCarvingBoard()) {
      PREVIEWS.remove(board);
      return List.of();
    }
    ItemStack stored = board.getStoredItem();
    int tick = level.getServer().getTickCount();
    long generation = RecipeMatches.generation();
    Preview cached = PREVIEWS.get(board);
    if (cached != null && cached.tick() == tick && cached.generation() == generation
        && ItemStack.matches(cached.input(), stored)) return cached.options();
    Map<Item, Map<Identifier, Option>> byTool = new LinkedHashMap<>();
    for (RecipeHolder<CuttingBoardRecipe> entry : RecipeMatches.candidates(level, ModRecipeTypes.CUTTING.get())) {
      CuttingBoardRecipe recipe = entry.value();
      if (!recipe.getInput().test(stored)) continue;
      for (Holder<Item> tool : recipe.getTool().items().toList()) {
        Item item = tool.value();
        var input = new CuttingBoardRecipeInput(stored, new ItemStack(item));
        if (!recipe.matches(input, level)) continue;
        ItemStack result = recipe.assemble(input);
        if (!result.isEmpty()) byTool.computeIfAbsent(item, ignored -> new LinkedHashMap<>())
            .putIfAbsent(entry.id().identifier(), new Option(entry.id().identifier(), result));
      }
    }
    Map<Identifier, Option> conflicting = new LinkedHashMap<>();
    for (var group : byTool.values()) if (group.size() > 1) group.forEach(conflicting::putIfAbsent);
    ItemStack observed = OBSERVED_TOOLS.get(board);
    if (observed != null && !observed.isEmpty()) {
      var input = new CuttingBoardRecipeInput(stored, observed);
      Map<Identifier, Option> actual = new LinkedHashMap<>();
      for (var entry : RecipeMatches.find(level, ModRecipeTypes.CUTTING.get(), input)) {
        ItemStack result = entry.value().assemble(input);
        if (!result.isEmpty()) actual.putIfAbsent(entry.id().identifier(), new Option(entry.id().identifier(), result));
      }
      if (actual.size() > 1) actual.forEach(conflicting::put);
    }
    List<Option> result = conflicting.values().stream()
        .sorted(java.util.Comparator.comparing(option -> option.id().toString())).toList();
    PREVIEWS.put(board, new Preview(tick, generation, stored.copy(), result));
    return result;
  }

  @Override
  public int count(BlockState state) {
    return CORNERS;
  }

  @Override
  public Choices choices(ServerLevel level, BlockPos pos, BlockState state) {
    return choices(level, pos, state, 0);
  }

  @Override
  public Choices choices(ServerLevel level, BlockPos pos, BlockState state, int index) {
    if (index < 0 || index >= CORNERS) return null;
    if (!(level.getBlockEntity(pos) instanceof CuttingBoardBlockEntity board)) return null;
    TrackedIndicators.track(board);
    List<Option> options = options(level, board);
    if (options.size() < 2) return null;
    var data = recipeData(level, pos);
    return new Choices(KEYS[index], options, data == null ? null : data.getSelectedRecipeId());
  }

  @Override
  public IndicatorSpot spot(BlockState state) {
    return SPOTS[0];
  }

  @Override
  public IndicatorSpot spot(BlockState state, int index) {
    return SPOTS[Math.max(0, Math.min(index, CORNERS - 1))];
  }

  @Override
  public IChoiceStore store() {
    return store;
  }
}
