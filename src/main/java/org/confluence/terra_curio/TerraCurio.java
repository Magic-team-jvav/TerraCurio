package org.confluence.terra_curio;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.confluence.lib.util.LibUtils;
import org.confluence.terra_curio.client.TCClientConfigs;
import org.confluence.terra_curio.common.TCCommonConfigs;
import org.confluence.terra_curio.common.advancement.CuriosEquippedTrigger;
import org.confluence.terra_curio.common.attachment.AccessoriesValueCommand;
import org.confluence.terra_curio.common.init.*;
import org.mesdag.portlib.client.gui.PortConfigurationScreen;
import org.mesdag.portlib.event.PortEventHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(TerraCurio.MODID)
public class TerraCurio {
    public static final String MODID = "terra_curio";
    public static final Logger LOGGER = LoggerFactory.getLogger("Terra Curio");
    public static final String CURIO_SLOT = "accessory";

    public TerraCurio(FMLJavaModLoadingContext context) {
        PortEventHooks.autoSubscribe(this);
        IEventBus eventBus = context.getModEventBus();
        TCStartupConfigs.register();
        TCCommonConfigs.register(context);
        if (LibUtils.isPhysicalClient()) {
            TCClientConfigs.register(context);
            PortConfigurationScreen.registerExtensionPoint(context);
        }
        TCAttachments.TYPES.register();
        TCDataComponentTypes.TYPES.register();
        TCArmorMaterials.MATERIALS.register();
        TCSoundEvents.SOUNDS.register(eventBus);
        TCEntities.ENTITIES.register(eventBus);
        TCItems.init();
        TCTabs.TABS.register(eventBus);
        TCRecipes.register(eventBus);
        TCBlocks.BLOCKS.register(eventBus);
        TCMenus.TYPES.register(eventBus);
        AccessoriesValueCommand.INFOS.register(eventBus);
        eventBus.addListener(TCDataMaps::registerDataMapTypes);
        CriteriaTriggers.register(CuriosEquippedTrigger.INSTANCE);
    }

    public static ResourceLocation asResource(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
