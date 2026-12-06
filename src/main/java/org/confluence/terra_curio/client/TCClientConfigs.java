package org.confluence.terra_curio.client;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.confluence.lib.ConfluenceMagicLib;
import org.confluence.terra_curio.TerraCurio;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class TCClientConfigs {
    private static ModConfigSpec.BooleanValue PLAY_SHOES_SOUND;
    private static ModConfigSpec.DoubleValue SHOES_SOUND_VOLUME;
    private static ModConfigSpec.BooleanValue SHOW_SHOES_PARTICLE;
    private static ModConfigSpec.BooleanValue SPEED_UP;

    private static ModConfigSpec.BooleanValue AUTO_ATTACK;
    private static ModConfigSpec.BooleanValue RIGHT_CLICK_DELAY;

    private static ModConfigSpec.DoubleValue INFORMATION_HUD_TOP;
    private static ModConfigSpec.BooleanValue INFORMATION_HUD_LEFT;

    private static ModConfigSpec.BooleanValue DISPLAY_INFO_TOOLTIP;

    public static boolean playShoesSound = true;
    public static float shoesSoundVolume = 1.0F;
    public static boolean showShoesParticle = true;
    public static boolean speedUp = true;

    public static boolean autoAttack = true;
    public static boolean rightClickDelay = true;

    public static float informationHudTop = 0.5F;
    public static boolean informationIsLeft = false;

    public static boolean displayInfoTooltip = !ConfluenceMagicLib.CONFLUENCE_LOADED;

    public record CoordElement(double key, Pattern restriction, String value, double scaleX,
                               double scaleY, double scaleZ, double offsetX, double offsetY,
                               double offsetZ, int precisionX, int precisionY, int precisionZ) {}

    private static ModConfigSpec.ConfigValue<List<? extends String>> COORD_VALUES;
    public static CoordElement[] coordValues = {};

    public static ModConfigSpec.BooleanValue USE_12H_TIME;

    public static void onLoad() {
        playShoesSound = PLAY_SHOES_SOUND.get();
        shoesSoundVolume = SHOES_SOUND_VOLUME.get().floatValue();
        showShoesParticle = SHOW_SHOES_PARTICLE.get();
        speedUp = SPEED_UP.get();

        autoAttack = AUTO_ATTACK.get();
        rightClickDelay = RIGHT_CLICK_DELAY.get();

        informationHudTop = INFORMATION_HUD_TOP.get().floatValue();
        informationIsLeft = INFORMATION_HUD_LEFT.get();
        displayInfoTooltip = !ConfluenceMagicLib.CONFLUENCE_LOADED && DISPLAY_INFO_TOOLTIP.get();

        ArrayList<CoordElement> enumeratedCoords = new ArrayList<>();
        COORD_VALUES.get().forEach(s -> {
            try {
                String[] fields = s.split(";");
                if (fields.length != 12) {
                    TerraCurio.LOGGER.warn("Coord value '{}' is not in the correct format (use '<max_height=-64>;<dimension_restriction=.*>;<translation_key>;<x_scale=1>;<y_scale=1>;<z_scale=1>;<x_offset=0>;<y_offset=0>;<z_offset=0>;<x_precision=2>;<y_precision=2>;<z_precision=2>')", s);
                } else {
                    enumeratedCoords.add(new CoordElement(
                            Double.parseDouble(fields[0]),
                            Pattern.compile(fields[1]),
                            fields[2],
                            Double.parseDouble(fields[3]),
                            Double.parseDouble(fields[4]),
                            Double.parseDouble(fields[5]),
                            Double.parseDouble(fields[6]),
                            Double.parseDouble(fields[7]),
                            Double.parseDouble(fields[8]),
                            Integer.parseInt(fields[9]),
                            Integer.parseInt(fields[10]),
                            Integer.parseInt(fields[11])
                    ));
                }
            } catch (NumberFormatException e) {
                TerraCurio.LOGGER.warn("Could not parse value as a number {}", e.getMessage());
            } catch (PatternSyntaxException e) {
                TerraCurio.LOGGER.warn("Invalid syntax ({}) for regex '{}' at index {}", e.getDescription(), e.getPattern(), e.getIndex());
            }
        });
        coordValues = enumeratedCoords.toArray(coordValues);
    }

    public static void register(ModContainer container) {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        PLAY_SHOES_SOUND = builder.push("Speed Shoes").define("playSound", true);
        SHOES_SOUND_VOLUME = builder.defineInRange("shoesSoundVolume", 1.0, 0.0, 1.0);
        SHOW_SHOES_PARTICLE = builder.define("showParticle", true);
        SPEED_UP = builder.define("speedUp", true);

        AUTO_ATTACK = builder.pop().push("Functional").define("autoAttack", true);
        RIGHT_CLICK_DELAY = builder.define("rightClickDelay", true);

        INFORMATION_HUD_TOP = builder.pop().push("Information HUD").comment("finalTop = screenHeight * top").defineInRange("top", 0.5, 0.0, 1.0);
        INFORMATION_HUD_LEFT = builder.comment("left or right").define("isLeft", false);

        if (!ConfluenceMagicLib.CONFLUENCE_LOADED) {
            DISPLAY_INFO_TOOLTIP = builder.comment("display the green tooltip").define("displayInfoTooltip", true);
        }

        COORD_VALUES = builder.defineList("coordValues", List.of(
                "63;minecraft:overworld;info.terra_curio.depth_meter.underground;1;1;1;0;0;0;2;2;2",
                "9999;minecraft:overworld;info.terra_curio.depth_meter.surface;1;1;1;0;0;0;2;2;2"
        ), () -> "-64;.*;info.terra_curio.depth_meter.unknown;1;1;1;0;0;0;2;2;2", o -> true);
        USE_12H_TIME = builder.define("use12htime", false);

        container.registerConfig(ModConfig.Type.CLIENT, builder.build());
    }
}
