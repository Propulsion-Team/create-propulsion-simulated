package dev.propulsionteam.propulsionsimulated.client.render.plume;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.propulsionteam.propulsionsimulated.client.render.WorldEffectPass;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Map;

final class PlumeLightPass {
    private record Light(Vec3 at, float radius, float power, float r, float g, float b) {}

    private static final Map<BlockPos, Light> LIGHTS = new HashMap<>();
    private static int colorFramebuffer;

    static void queue(BlockPos pos, Vec3 at, float radius, float power, float r, float g, float b) {
        LIGHTS.put(pos.immutable(), new Light(at, radius, power, r, g, b));
    }

    static void clear() {
        LIGHTS.clear();
    }

    static void release() {
        clear();
        if (colorFramebuffer != 0) {
            GlStateManager._glDeleteFramebuffers(colorFramebuffer);
            colorFramebuffer = 0;
        }
    }

    static void draw(WorldEffectPass pass, RenderTarget target, RenderLevelStageEvent event) {
        var shader = PlumeShaders.light();
        if (LIGHTS.isEmpty() || shader == null || target.getDepthTextureId() <= 0 || target.getColorTextureId() <= 0) return;

        Matrix4f viewProjection = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        Matrix4f inverse = viewProjection.invert(new Matrix4f());
        if (!inverse.isFinite()) return;
        shader.safeGetUniform("ViewProjection").set(viewProjection);
        shader.safeGetUniform("InverseViewProjection").set(inverse);
        shader.setSampler("SceneDepth", target.getDepthTextureId());

        if (colorFramebuffer == 0) colorFramebuffer = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, colorFramebuffer);
        GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, target.getColorTextureId(), 0);
        int active = GlStateManager._getActiveTexture();
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (GlStateManager.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) return;
            Vec3 camera = event.getCamera().getPosition();
            var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Light light : LIGHTS.values()) {
                Vec3 p = light.at.subtract(camera);
                for (int i = 0; i < 4; i++) {
                    float u = i == 0 || i == 3 ? -light.radius : light.radius;
                    float v = i < 2 ? -light.radius : light.radius;
                    vertices.addVertex((float) p.x, (float) p.y, (float) p.z).setUv(u, v)
                            .setColor(light.r, light.g, light.b, Math.clamp(light.power / 1.2f, 0, 1));
                }
            }
            pass.draw(shader, vertices.buildOrThrow());
        } finally {
            RenderSystem.bindTexture(texture);
            RenderSystem.activeTexture(active);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, colorFramebuffer);
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, 0, 0);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        }
    }
}
