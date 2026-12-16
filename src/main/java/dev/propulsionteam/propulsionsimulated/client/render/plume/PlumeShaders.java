package dev.propulsionteam.propulsionsimulated.client.render.plume;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.client.render.IrisRendering;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class PlumeShaders {
    private static ShaderInstance plume;
    private static ShaderInstance light;

    private PlumeShaders() {
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(
                new ShaderInstance(
                        event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "plume"),
                        DefaultVertexFormat.POSITION_TEX_COLOR
                ),
                shader -> plume = shader
        );
        if (IrisRendering.INSTALLED) {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "plume_light"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), shader -> light = shader);
        }
    }

    public static ShaderInstance plume() {
        return plume;
    }

    static ShaderInstance light() {
        return light;
    }
}
