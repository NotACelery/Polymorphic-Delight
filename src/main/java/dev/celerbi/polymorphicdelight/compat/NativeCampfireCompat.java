package dev.celerbi.polymorphicdelight.compat;

import com.illusivesoulworks.polymorph.api.PolymorphApi;
import java.lang.reflect.Method;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.slf4j.LoggerFactory;

public final class NativeCampfireCompat {
    private static final Class<?> NATIVE = findNative();
    private static final Method GET = method("getSlotPick", int.class);
    private static final Method SET = method("setSlotPick", int.class, ResourceLocation.class);
    private static boolean disabled;

    private NativeCampfireCompat() {}

    private static Class<?> findNative() {
        try {
            return Class.forName("com.illusivesoulworks.polymorph.common.capability.CampfireRecipeData");
        } catch (ClassNotFoundException | LinkageError absent) {
            return null;
        }
    }

    private static Method method(String name, Class<?>... args) {
        if (NATIVE == null) return null;
        try { return NATIVE.getMethod(name, args); }
        catch (ReflectiveOperationException | LinkageError unavailable) { return null; }
    }

    public static Object data(CampfireBlockEntity fire) {
        if (disabled || NATIVE == null || GET == null || SET == null || fire.getLevel() == null
                || fire.getLevel().isClientSide()) return null;
        try {
            Object data = PolymorphApi.getInstance().getBlockEntityRecipeData(fire);
            return NATIVE.isInstance(data) ? data : null;
        } catch (RuntimeException | LinkageError incompatible) {
            failure(incompatible);
            return null;
        }
    }

    public static boolean enabled() { return !disabled; }

    public static ResourceLocation get(Object data, int slot) {
        try { return (ResourceLocation) GET.invoke(data, slot); }
        catch (ReflectiveOperationException | LinkageError ex) { failure(ex); return null; }
    }

    public static boolean set(Object data, int slot, ResourceLocation id) {
        try { SET.invoke(data, slot, id); return true; }
        catch (ReflectiveOperationException | LinkageError ex) { failure(ex); return false; }
    }

    private static void failure(Throwable error) {
        if (!disabled) {
            disabled = true;
            LoggerFactory.getLogger("polymorphic_delight").error("Native campfire selection bridge disabled; using legacy selection", error);
        }
    }

    public static void refresh(CampfireBlockEntity fire) {
        if (data(fire) == null) return;
        try {
            Class.forName("com.illusivesoulworks.polymorph.api.inworld.PolymorphInWorld")
                .getMethod("refresh", net.minecraft.world.level.Level.class, net.minecraft.core.BlockPos.class)
                .invoke(null, fire.getLevel(), fire.getBlockPos());
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            // Older released builds may have native recipe storage without an indicator API.
        }
    }
}
