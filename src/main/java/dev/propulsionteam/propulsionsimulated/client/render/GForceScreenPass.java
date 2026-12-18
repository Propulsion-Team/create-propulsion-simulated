package dev.propulsionteam.propulsionsimulated.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class GForceScreenPass {
    private static ShaderInstance shader;
    private static int scene, width, height;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "g_force"),
                DefaultVertexFormat.POSITION), instance -> shader = instance);
    }

    static void release() {
        if (scene != 0) TextureUtil.releaseTextureId(scene);
        scene = 0;
    }

    static void draw(float positive, float negative, float blackout, float pulse, float intensity, boolean blur) {
        var target = Minecraft.getInstance().getMainRenderTarget();
        if (shader == null || target.viewWidth <= 0 || target.viewHeight <= 0) return;
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int active = GlStateManager._getActiveTexture();
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try (var pass = new WorldEffectPass(target)) {
            if (scene == 0 || width != target.viewWidth || height != target.viewHeight) {
                if (scene == 0) scene = TextureUtil.generateTextureId();
                width = target.viewWidth;
                height = target.viewHeight;
                TextureUtil.prepareImage(scene, width, height);
                RenderSystem.bindTexture(scene);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
            }
            RenderSystem.bindTexture(scene);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            shader.setSampler("SceneColor", scene);
            shader.safeGetUniform("Resolution").set((float) width, (float) height);
            shader.safeGetUniform("Strain").set(positive, negative, blackout, pulse);
            shader.safeGetUniform("Intensity").set(intensity);
            shader.safeGetUniform("BlurStrength").set(blur ? 1f : 0f);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
            vertices.addVertex(-1, -1, 0);
            vertices.addVertex(3, -1, 0);
            vertices.addVertex(-1, 3, 0);
            pass.draw(shader, vertices.buildOrThrow());
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            RenderSystem.bindTexture(texture);
            RenderSystem.activeTexture(active);
        }
    }
}
