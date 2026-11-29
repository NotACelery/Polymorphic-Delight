package dev.celerbi.polymorphicdelight.mixin;

import net.minecraft.resources.ResourceLocation;

import dev.celerbi.polymorphicdelight.compat.NativeCampfireCompat;

import dev.celerbi.polymorphicdelight.access.CampfireSelectionAccess;
import dev.celerbi.polymorphicdelight.selection.CampfireRecipeSelector;
import dev.celerbi.polymorphicdelight.selection.SlotRecipeSelections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.Optional;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin implements CampfireSelectionAccess {
    @Shadow
    @Final
    private NonNullList<ItemStack> items;

    @Shadow
    @Final
    private int[] cookingProgress;

    @Shadow
    @Final
    private int[] cookingTime;

    @Unique
    private final SlotRecipeSelections polymorphicDelight$selections = new SlotRecipeSelections();

    @Unique
    private int polymorphicDelight$lookupCursor;

    @Inject(method = "cookTick", at = @At("HEAD"))
    private static void polymorphicDelight$beginCookTick(
            Level level,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire,
            CallbackInfo ci
    ) {
        CampfireBlockEntityMixin mixin = (CampfireBlockEntityMixin) (Object) campfire;
        mixin.polymorphicDelight$lookupCursor = 0;
    }

    @Redirect(
            method = "cookTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/crafting/RecipeManager$CachedCheck;"
                            + "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeInput;"
                            + "Lnet/minecraft/world/level/Level;)Ljava/util/Optional;"
            )
    )
    private static Optional<RecipeHolder<CampfireCookingRecipe>>
            polymorphicDelight$resolveCookTickRecipe(
                    RecipeManager.CachedCheck<SingleRecipeInput, CampfireCookingRecipe> quickCheck,
                    RecipeInput rawInput,
                    Level lookupLevel,
                    Level level,
                    BlockPos pos,
                    BlockState state,
                    CampfireBlockEntity campfire
            ) {
        if (!(rawInput instanceof SingleRecipeInput input)) {
            return Optional.empty();
        }

        CampfireBlockEntityMixin mixin = (CampfireBlockEntityMixin) (Object) campfire;
        int slot = mixin.polymorphicDelight$findCurrentCookingSlot(input.item());
        if (slot < 0 || mixin.polymorphicDelight$getSelections().get(slot) == null) {
            return quickCheck.getRecipeFor(input, lookupLevel);
        }

        return CampfireRecipeSelector.resolve(lookupLevel, input.item(), slot, mixin);
    }

    @Inject(method = "cookTick", at = @At("RETURN"))
    private static void polymorphicDelight$endCookTick(
            Level level,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire,
            CallbackInfo ci
    ) {
        CampfireBlockEntityMixin mixin = (CampfireBlockEntityMixin) (Object) campfire;
        for (int slot = 0; slot < mixin.items.size(); slot++) {
            if (mixin.items.get(slot).isEmpty()) {
                mixin.polymorphicDelight$selections.clear(slot);
            }
        }
    }

    @Inject(method = "placeFood", at = @At("HEAD"))
    private void polymorphicDelight$clearIncomingSlot(
            @Nullable LivingEntity entity,
            ItemStack stack,
            int cookingTime,
            CallbackInfoReturnable<Boolean> cir
    ) {
        for (int slot = 0; slot < items.size(); slot++) {
            if (items.get(slot).isEmpty()) {
                polymorphicDelight$selections.clear(slot);
                return;
            }
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void polymorphicDelight$loadSelections(
            CompoundTag tag,
            HolderLookup.Provider registries,
            CallbackInfo ci
    ) {
        polymorphicDelight$selections.load(tag, items.size());
        for (int slot = 0; slot < items.size(); slot++) {
            if (items.get(slot).isEmpty()) {
                polymorphicDelight$selections.clear(slot);
            }
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void polymorphicDelight$saveSelections(
            CompoundTag tag,
            HolderLookup.Provider registries,
            CallbackInfo ci
    ) {
        polymorphicDelight$selections.save(tag);
    }

    @Inject(method = "clearContent", at = @At("TAIL"))
    private void polymorphicDelight$clearSelections(CallbackInfo ci) {
        polymorphicDelight$selections.clearAll();
    }

    @Unique
    private int polymorphicDelight$findCurrentCookingSlot(ItemStack expected) {
        for (int slot = polymorphicDelight$lookupCursor; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, expected)) {
                continue;
            }
            if (cookingProgress[slot] < cookingTime[slot]) {
                continue;
            }

            polymorphicDelight$lookupCursor = slot + 1;
            return slot;
        }

        return -1;
    }

    @Override
    public SlotRecipeSelections polymorphicDelight$getSelections() {
        return polymorphicDelight$selections.bindCampfire((CampfireBlockEntity) (Object) this);
    }

    @Override
    public int polymorphicDelight$getCookingProgress(int slot) {
        return cookingProgress[slot];
    }

    @Override
    public int polymorphicDelight$getCookingTime(int slot) {
        return cookingTime[slot];
    }

    @Override
    public void polymorphicDelight$setCookingProgress(int slot, int value) {
        cookingProgress[slot] = value;
    }

    @Override
    public void polymorphicDelight$setCookingTime(int slot, int value) {
        cookingTime[slot] = value;
    }
    @Unique
    private final ResourceLocation[] polymorphicDelight$lastNativePick = new ResourceLocation[4];

    @Inject(method = "cookTick", at = @At("HEAD"))
    private static void polymorphicDelight$syncNativeTimer(Level level, BlockPos pos,
            BlockState state, CampfireBlockEntity fire, CallbackInfo ci) {
        if (NativeCampfireCompat.data(fire) == null) return;
        CampfireBlockEntityMixin mixin = (CampfireBlockEntityMixin) (Object) fire;
        SlotRecipeSelections choices = mixin.polymorphicDelight$getSelections();
        for (int slot = 0; slot < fire.getItems().size(); slot++) {
            ItemStack item = fire.getItems().get(slot);
            ResourceLocation id = item.isEmpty() ? null : choices.get(slot);
            if (java.util.Objects.equals(id, mixin.polymorphicDelight$lastNativePick[slot])) continue;
            mixin.polymorphicDelight$lastNativePick[slot] = id;
            if (id == null) continue;
            for (var recipe : CampfireRecipeSelector.getMatches(level, item)) {
                if (!recipe.id().equals(id)) continue;
                int duration = Math.max(1, recipe.value().getCookingTime());
                int previous = mixin.polymorphicDelight$getCookingTime(slot);
                if (duration != previous) {
                    mixin.polymorphicDelight$setCookingProgress(slot, CampfireRecipeSelector.rescaleProgress(
                        mixin.polymorphicDelight$getCookingProgress(slot), previous, duration));
                    mixin.polymorphicDelight$setCookingTime(slot, duration);
                    fire.setChanged();
                }
                break;
            }
        }
    }
}
