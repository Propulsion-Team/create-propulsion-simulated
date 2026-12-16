package dev.propulsionteam.propulsionsimulated.client.render;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public final class IrisRendering {
    public static final boolean INSTALLED = ModList.get().isLoaded("iris");
    private static MethodHandle shadowPass = findShadowPass();

    private IrisRendering() {}

    private static MethodHandle findShadowPass() {
        if (!INSTALLED) return null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class))
                    .bindTo(instance);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Could not access the Iris shadow pass API", e);
            return null;
        }
    }

    public static boolean isShadowPass() {
        if (shadowPass == null) return false;
        try {
            return (boolean) shadowPass.invokeExact();
        } catch (Throwable t) {
            shadowPass = null;
            LogUtils.getLogger().warn("Could not query the Iris shadow pass", t);
            return false;
        }
    }
}
