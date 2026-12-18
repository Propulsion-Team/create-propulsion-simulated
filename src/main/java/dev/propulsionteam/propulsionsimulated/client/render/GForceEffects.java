package dev.propulsionteam.propulsionsimulated.client.render;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.network.GForceStatePacket;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionSoundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Locale;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class GForceEffects {
    private static GForceStatePacket latest = GForceStatePacket.CLEAR;
    private static GForceStatePacket previous = latest;
    private static GForceStatePacket current = latest;
    private static int age;
    private static float phase, beatStep;
    private static Ringing ringing;

    public static void receive(GForceStatePacket packet) {
        if (!packet.active()) {
            clear();
            return;
        }
        latest = packet;
        age = 0;
    }

    private static void clear() {
        latest = previous = current = GForceStatePacket.CLEAR;
        phase = beatStep = 0;
        if (ringing != null) {
            Minecraft.getInstance().getSoundManager().stop(ringing);
            ringing = null;
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        clear();
        GForceScreenPass.release();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!latest.active() || mc.isPaused()) return;
        if (++age > 20 || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            clear();
            return;
        }
        previous = current;
        current = latest;
        float stress = Math.max(current.blackout(), Math.max(current.positive(), current.negative()));
        beatStep = (70 + 100 * stress) / 1200;
        phase += beatStep;
        var sounds = mc.getSoundManager();
        if (phase >= 1) {
            phase -= 1;
            if (stress > 0.08f && PropulsionConfig.G_HEARTBEAT.get()) {
                sounds.play(new SimpleSoundInstance(PropulsionSoundEvents.HEARTBEAT.get().getLocation(),
                        SoundSource.PLAYERS, 0.65f * stress, 0.95f + 0.53f * stress, SoundInstance.createUnseededRandom(),
                        false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            }
        }
        float volume = PropulsionConfig.G_EAR_RINGING.get() ? Math.max(0, stress - 0.5f) * 0.34f : 0;
        if (volume > 0 && (ringing == null || ringing.isStopped() || !sounds.isActive(ringing))) {
            ringing = new Ringing(volume);
            sounds.play(ringing);
        } else if (ringing != null) {
            ringing.target = volume;
            if (volume == 0 && ringing.isStopped()) ringing = null;
        }
    }

    @SubscribeEvent
    public static void screen(RenderGuiEvent.Pre event) {
        if (!current.active() || IrisRendering.isShadowPass()) return;
        float intensity = PropulsionConfig.G_VISUAL_INTENSITY.get().floatValue();
        if (intensity == 0) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float positive = Mth.lerp(partial, previous.positive(), current.positive());
        float negative = Mth.lerp(partial, previous.negative(), current.negative());
        float blackout = Mth.lerp(partial, previous.blackout(), current.blackout());
        if (positive + negative + blackout <= 0) return;
        float pulse = Math.max(0, 1 - (phase + beatStep * partial) * 4);
        GForceScreenPass.draw(positive, negative, blackout, pulse * pulse, intensity, PropulsionConfig.G_BLUR.get());
    }

    @SubscribeEvent
    public static void debug(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!current.active() || mc.options.hideGui || !PropulsionConfig.DEBUG_G_FORCES.get()) return;
        var label = Component.translatable("createpropulsion.debug.g_forces",
                String.format(Locale.ROOT, "%+.2f", current.load()), Math.round(100 * current.strain()));
        event.getGuiGraphics().drawString(mc.font, label, 8, event.getGuiGraphics().guiHeight() - 18, 0xffffffff, true);
    }

    public static boolean controlsBlocked() {
        return current.resistance() >= 1;
    }

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (current.resistance() <= 0) return;
        var input = event.getInput();
        float scale = 1 - current.resistance();
        input.forwardImpulse *= scale;
        input.leftImpulse *= scale;
        if (controlsBlocked()) {
            input.up = input.down = input.left = input.right = input.jumping = false;
        }
    }

    @SubscribeEvent
    public static void turn(CalculatePlayerTurnEvent event) {
        if (current.resistance() <= 0) return;
        if (controlsBlocked()) event.setCinematicCameraEnabled(false);
        double sensitivity = event.getMouseSensitivity() * 0.6F + 0.2F;
        event.setMouseSensitivity((sensitivity * Math.cbrt(1 - current.resistance()) - 0.2F) / 0.6F);
    }

    private static final class Ringing extends AbstractTickableSoundInstance {
        float target;

        Ringing(float volume) {
            super(PropulsionSoundEvents.EAR_RINGING.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            attenuation = Attenuation.NONE;
            relative = looping = true;
            this.volume = target = volume;
        }

        @Override
        public void tick() {
            volume = Mth.approach(volume, target, 0.012f);
            if (volume <= 0) stop();
        }
    }
}
