package dev.celerbi.polymorphicdelight.selection;

import net.minecraft.world.level.block.entity.CampfireBlockEntity;

import dev.celerbi.polymorphicdelight.compat.NativeCampfireCompat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public final class SlotRecipeSelections {
    private static final String NBT_KEY = "PolymorphicDelightSelections";

    private final Map<Integer, ResourceLocation> selections = new HashMap<>();
    private CampfireBlockEntity nativeOwner;

    public SlotRecipeSelections bindCampfire(CampfireBlockEntity fire) {
        nativeOwner = fire;
        return this;
    }

    private Object nativeData() {
        return nativeOwner == null ? null : NativeCampfireCompat.data(nativeOwner);
    }

    public ResourceLocation get(int slot) {
        Object data = nativeData();
        if (data == null) return selections.get(slot);
        ResourceLocation id = NativeCampfireCompat.get(data, slot);
        if (!NativeCampfireCompat.enabled()) return selections.get(slot);
        ResourceLocation previous = selections.get(slot);
        if (id == null && previous != null && !nativeOwner.getItems().get(slot).isEmpty()) {
            if (NativeCampfireCompat.set(data, slot, previous)) {
                selections.remove(slot);
                nativeOwner.setChanged();
                return previous;
            }
            return previous;
        }
        selections.remove(slot);
        return id;
    }

    public void set(int slot, ResourceLocation recipeId) {
        Object data = nativeData();
        if (data != null && NativeCampfireCompat.set(data, slot, recipeId)) {
            selections.remove(slot);
        } else if (recipeId != null) selections.put(slot, recipeId);
        else selections.remove(slot);
    }

    public void clear(int slot) {
        Object data = nativeData();
        if (data != null && NativeCampfireCompat.get(data, slot) != null)
            NativeCampfireCompat.set(data, slot, null);
        selections.remove(slot);
    }

    public void clearAll() {
        Object data = nativeData();
        if (data != null) for (int slot = 0; slot < nativeOwner.getItems().size(); slot++)
            NativeCampfireCompat.set(data, slot, null);
        selections.clear();
    }

    public void load(CompoundTag parent, int slotCount) {
        nativeOwner = null;
        selections.clear();
        if (!parent.contains(NBT_KEY, Tag.TAG_COMPOUND)) {
            return;
        }

        CompoundTag stored = parent.getCompound(NBT_KEY);
        for (int slot = 0; slot < slotCount; slot++) {
            String key = Integer.toString(slot);
            if (!stored.contains(key, Tag.TAG_STRING)) {
                continue;
            }

            ResourceLocation recipeId = ResourceLocation.tryParse(stored.getString(key));
            if (recipeId != null) {
                selections.put(slot, recipeId);
            }
        }
    }

    public void save(CompoundTag parent) {
        if (selections.isEmpty()) {
            parent.remove(NBT_KEY);
            return;
        }

        CompoundTag stored = new CompoundTag();
        selections.forEach((slot, recipeId) ->
                stored.putString(Integer.toString(slot), recipeId.toString())
        );
        parent.put(NBT_KEY, stored);
    }
}
