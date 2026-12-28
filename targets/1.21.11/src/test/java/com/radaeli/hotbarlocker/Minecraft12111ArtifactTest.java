package com.radaeli.hotbarlocker;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

/** Checks the production JAR of whichever 1.21.11 loader runs this test. */
class Minecraft12111ArtifactTest {
    private static final String LOADER = System.getProperty("hotbarlocker.loader");
    private static final String ROOT = "com/radaeli/hotbarlocker/";

    private static JarFile artifact() throws Exception { return new JarFile(System.getProperty("hotbarlocker.jar")); }

    private static byte[] bytes(JarFile jar, String name) throws Exception {
        assertNotNull(jar.getJarEntry(name), "Missing artifact entry: " + name);
        return jar.getInputStream(jar.getJarEntry(name)).readAllBytes();
    }

    private static String text(JarFile jar, String name) throws Exception {
        return new String(bytes(jar, name), StandardCharsets.UTF_8);
    }

    private static String constants(JarFile jar, String className) throws Exception {
        return new String(bytes(jar, ROOT + className + ".class"), StandardCharsets.ISO_8859_1);
    }

    @Test void metadataPinsTheExactGameVersion() throws Exception {
        try (var jar = artifact()) {
            String metadata = text(jar, switch (LOADER) {
                case "fabric" -> "fabric.mod.json";
                case "forge" -> "META-INF/mods.toml";
                default -> "META-INF/neoforge.mods.toml";
            });
            assertFalse(metadata.contains("${"), "Unexpanded metadata");
            assertTrue(metadata.contains(System.getProperty("hotbarlocker.expectedVersion")));
            assertTrue(metadata.contains(LOADER.equals("fabric") ? "\"minecraft\": \"=1.21.11\"" : "versionRange=\"[1.21.11]\""));
            // The same file is also read as data pack metadata, which rejects the resource format (75).
            assertTrue(text(jar, "pack.mcmeta").contains("\"min_format\": [94, 1]"), "Wrong 1.21.11 pack format");
            if (LOADER.equals("forge")) {
                assertEquals("hotbarlocker.mixins.json,hotbarlocker.client.mixins.json",
                        jar.getManifest().getMainAttributes().getValue("MixinConfigs"));
            }
        }
    }

    @Test void mixinConfigsSplitClientHooksAndOmitUnavailableCreate() throws Exception {
        try (var jar = artifact()) {
            String common = text(jar, "hotbarlocker.mixins.json");
            assertTrue(common.contains("JAVA_21") && common.contains("InventoryMixin") && common.contains("PlayerPersistenceMixin"));
            assertFalse(common.contains("client.") || common.contains("compat."));
            String client = text(jar, "hotbarlocker.client.mixins.json");
            assertTrue(client.contains("JAVA_21") && client.contains("client.GuiMixin")
                    && client.contains("client.CreativeModeInventoryScreenMixin"));
        }
    }

    @Test void mixinsTargetTheNamesUsedAtRuntime() throws Exception {
        try (var jar = artifact()) {
            String inventory = constants(jar, "mixin/InventoryMixin");
            String gui = constants(jar, "mixin/client/GuiMixin");
            String creative = constants(jar, "mixin/client/CreativeModeInventoryScreenMixin");
            if (LOADER.equals("fabric")) {
                // Fabric runs on intermediary names, so every Mojang name must have been remapped.
                for (String name : new String[] {"addAndPickItem", "pickSlot", "getSuitableHotbarSlot"}) {
                    assertFalse(inventory.contains(name), "Unmapped target " + name);
                }
                assertFalse(gui.contains("renderItemHotbar") || gui.contains("net/minecraft/client/gui/GuiGraphics"));
                assertFalse(creative.contains("slotClicked") || creative.contains("destroyItemSlot"));
                assertTrue(inventory.contains("method_") && gui.contains("method_") && creative.contains("field_"));
            } else {
                for (String name : new String[] {"addAndPickItem", "pickSlot", "getSuitableHotbarSlot"}) {
                    assertTrue(inventory.contains(name), "Missing target " + name);
                }
                assertTrue(gui.contains("renderItemHotbar") && gui.contains("net/minecraft/client/gui/GuiGraphics;blitSprite"));
                assertTrue(creative.contains("slotClicked") && creative.contains("destroyItemSlot"));
            }
        }
    }

    @Test void translationsMatchAndEveryClassRunsOnJava21() throws Exception {
        try (var jar = artifact()) {
            for (String language : new String[] {"en_us", "pt_br"}) {
                String name = "assets/hotbarlocker/lang/" + language + ".json";
                assertArrayEquals(Files.readAllBytes(Path.of(System.getProperty("hotbarlocker.commonResources"), name)), bytes(jar, name));
                assertTrue(text(jar, name).contains("key.category.hotbarlocker.general"));
            }
            for (var entry : jar.stream().toList()) {
                assertFalse(entry.getName().contains("/tests/"), "Validation code leaked into shipped mod");
                if (!entry.getName().endsWith(".class")) continue;
                byte[] compiled = bytes(jar, entry.getName());
                assertEquals(65, ((compiled[6] & 255) << 8) | (compiled[7] & 255), entry.getName());
            }
        }
    }

    @Test void commonClassesNeverLinkMinecraftClientClasses() throws Exception {
        try (var jar = artifact()) {
            for (var entry : jar.stream().toList()) {
                String name = entry.getName();
                if (!name.endsWith(".class") || name.contains("/client/")) continue;
                String compiled = new String(bytes(jar, name), StandardCharsets.ISO_8859_1);
                assertFalse(compiled.contains("net/minecraft/client/") || compiled.contains("com/mojang/blaze3d/"), name);
            }
        }
    }
}
