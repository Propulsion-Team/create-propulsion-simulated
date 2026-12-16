package dev.propulsionteam.propulsionsimulated.client;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig.PlumeRenderMode;
import dev.propulsionteam.propulsionsimulated.network.LidarDebugViewPacket;
import dev.propulsionteam.propulsionsimulated.network.PlumeRenderModePacket;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tells the server this client's plume render mode and lidar debug setting on join and whenever the client config changes. */
@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class PlumeRenderModeSync {
    private PlumeRenderModeSync() {}

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        send();
    }

    @SubscribeEvent
    public static void onClientConfigLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == PropulsionConfig.CLIENT_SPEC) migrateMode(event);
    }

    @SubscribeEvent
    public static void onClientConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == PropulsionConfig.CLIENT_SPEC && !migrateMode(event)) {
            Minecraft.getInstance().execute(PlumeRenderModeSync::send);
        }
    }

    private static boolean migrateMode(ModConfigEvent event) {
        var loaded = event.getConfig().getLoadedConfig();
        var mode = PropulsionConfig.PLUME_RENDER_MODE;
        if (loaded == null || !PlumeRenderMode.isLegacyShader(loaded.config().get(mode.getPath()))) return false;
        mode.set(PlumeRenderMode.SHADER);
        mode.save();
        return true;
    }

    private static void send() {
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        PacketDistributor.sendToServer(new PlumeRenderModePacket(PropulsionConfig.useShaderPlumes()));
        PacketDistributor.sendToServer(new LidarDebugViewPacket(PropulsionConfig.DEBUG_LIDAR.get()));
    }
}
