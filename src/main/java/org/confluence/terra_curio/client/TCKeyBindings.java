package org.confluence.terra_curio.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.util.Lazy;
import org.lwjgl.glfw.GLFW;
import org.mesdag.portlib.event.PortEventBusSubscriber;
import org.mesdag.portlib.event.PortSubscribeEvent;
import org.mesdag.portlib.wrapper.PortEnvironment;

@PortEventBusSubscriber(value = PortEnvironment.CLIENT)
public final class TCKeyBindings {
    @PortSubscribeEvent
    public static void keyBinding(RegisterKeyMappingsEvent event) {
        event.register(METAL_DETECTOR.get());
        event.register(STEP_STOOL.get());
        event.register(CTHULHU_SPRINTING.get());
    }

    public static final Lazy<KeyMapping> METAL_DETECTOR = Lazy.of(() -> new KeyMapping(
            "key.terra_curio.metal_detector",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_CONTROL,
            category()
    ));

    public static final Lazy<KeyMapping> STEP_STOOL = Lazy.of(() -> new KeyMapping(
            "key.terra_curio.step_stool",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UP,
            category()
    ));

    public static final Lazy<KeyMapping> CTHULHU_SPRINTING = Lazy.of(() -> new KeyMapping(
            "key.terra_curio.cthulhu_sprinting",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_CONTROL,
            category()
    ));

    private static String category() {
        return "key.terra_curio.gameplay"; // confluence mixin here
    }
}
