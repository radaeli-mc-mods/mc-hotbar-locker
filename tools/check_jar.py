#!/usr/bin/env python3
"""Validate the production Hotbar Locker JAR against one target-matrix entry."""

from __future__ import annotations

import argparse
import json
import re
import zipfile
from pathlib import Path


def fail(message: str) -> None:
    raise SystemExit(f"JAR check failed: {message}")


def read_text(jar: zipfile.ZipFile, path: str) -> str:
    try:
        return jar.read(path).decode("utf-8")
    except KeyError:
        fail(f"missing {path}")


def is_client_class(name: str) -> bool:
    return "/client/" in name or name.startswith("client/")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar", required=True, type=Path)
    parser.add_argument("--minecraft-version", required=True)
    parser.add_argument("--loader", required=True)
    parser.add_argument("--java", required=True, type=int)
    parser.add_argument("--mod-id", required=True)
    parser.add_argument("--mod-version", required=True)
    args = parser.parse_args()

    if not args.jar.is_file():
        fail(f"JAR does not exist: {args.jar}")
    expected_name = (
        f"{args.mod_id}-{args.mod_version}+{args.minecraft_version}-"
        f"{args.loader}.jar"
    )
    if args.jar.name != expected_name:
        fail(f"expected artifact name {expected_name}, found {args.jar.name}")

    expected_version = f"{args.mod_version}+{args.minecraft_version}"

    with zipfile.ZipFile(args.jar) as jar:
        names = set(jar.namelist())
        if args.loader == "neoforge":
            toml = read_text(jar, "META-INF/neoforge.mods.toml")
            expected_mod_metadata = {
                "mod id": (r'modId="([^"]+)"', args.mod_id),
                "mod version": (r'version="([^"]+)"', expected_version),
                "Minecraft dependency": (
                    r'modId="minecraft"\s*\ntype="required"\s*\nversionRange="\[([^\]]+)\]"',
                    args.minecraft_version,
                ),
            }
            for label, (pattern, expected) in expected_mod_metadata.items():
                match = re.search(pattern, toml)
                if not match or match.group(1) != expected:
                    fail(f"{label} metadata should be {expected!r}")
            if re.search(r"\$\{[^}]+}", toml):
                fail("NeoForge metadata contains an unresolved template placeholder")
            if re.search(r"\$\{[^}]+}", read_text(jar, "pack.mcmeta")):
                fail("pack metadata contains an unresolved template placeholder")
            main_class = "com/radaeli/hotbarlocker/neoforge/HotbarLockerNeoForge.class"
            config_paths = re.findall(r'config="([^"]+\.mixins\.json)"', toml)
            forbidden_loader_paths = ("/fabric/", "/forge/")
        elif args.loader == "fabric":
            metadata_text = read_text(jar, "fabric.mod.json")
            metadata = json.loads(metadata_text)
            if metadata.get("id") != args.mod_id:
                fail(f"Fabric mod id should be {args.mod_id!r}")
            if metadata.get("version") != expected_version:
                fail(f"Fabric mod version should be {expected_version!r}")
            if metadata.get("depends", {}).get("minecraft") != f"={args.minecraft_version}":
                fail(f"Fabric Minecraft dependency should be ={args.minecraft_version!r}")
            if not metadata.get("depends", {}).get("fabricloader"):
                fail("Fabric metadata declares no Fabric Loader dependency")
            if not metadata.get("depends", {}).get("fabric-api"):
                fail("Fabric metadata declares no Fabric API dependency")
            if re.search(r"\$\{[^}]+}", metadata_text):
                fail("Fabric metadata contains an unresolved template placeholder")
            if "pack.mcmeta" in names and re.search(r"\$\{[^}]+}", read_text(jar, "pack.mcmeta")):
                fail("pack metadata contains an unresolved template placeholder")
            main_class = "com/radaeli/hotbarlocker/fabric/HotbarLockerFabric.class"
            client_class = "com/radaeli/hotbarlocker/fabric/client/HotbarLockerFabricClient.class"
            if client_class not in names:
                fail(f"missing Fabric client entrypoint class {client_class}")
            config_paths = []
            has_client_env = False
            for entry in metadata.get("mixins", []):
                if isinstance(entry, str):
                    config_paths.append(entry)
                else:
                    config_paths.append(entry.get("config"))
                    if entry.get("config") == f"{args.mod_id}.client.mixins.json" and entry.get("environment") == "client":
                        has_client_env = True
            if not has_client_env:
                fail("Fabric metadata must declare hotbarlocker.client.mixins.json with environment=client")
            forbidden_loader_paths = ("/neoforge/", "/forge/")
        elif args.loader == "forge":
            toml = read_text(jar, "META-INF/mods.toml")
            expected_mod_metadata = {
                "mod id": (r'modId="([^"]+)"', args.mod_id),
                "mod version": (r'version="([^"]+)"', expected_version),
                "Minecraft dependency": (
                    r'modId="minecraft"\s*\nmandatory=true\s*\nversionRange="\[([^\]]+)\]"',
                    args.minecraft_version,
                ),
            }
            for label, (pattern, expected) in expected_mod_metadata.items():
                match = re.search(pattern, toml)
                if not match or match.group(1) != expected:
                    fail(f"{label} metadata should be {expected!r}")
            if args.minecraft_version == "1.20.1":
                forge_dependency = re.search(
                    r'modId="forge"\s*\nmandatory=true\s*\nversionRange="\[([^,\]]+),48\)"', toml
                )
                if not forge_dependency or not forge_dependency.group(1).startswith("47."):
                    fail("Forge 1.20.1 dependency metadata should require Forge 47.x (<48)")
            else:
                forge_dependency = re.search(
                    r'modId="forge"\s*\nmandatory=true\s*\nversionRange="\[([^,\]]+),\)"', toml
                )
                forge_major = {"1.21.1": "52", "1.21.11": "61"}.get(args.minecraft_version)
                if forge_major is None:
                    fail(f"no expected Forge major for Minecraft {args.minecraft_version}")
                if not forge_dependency or not forge_dependency.group(1).startswith(f"{forge_major}."):
                    fail(f"Forge {args.minecraft_version} dependency metadata should require Forge {forge_major}.x or newer")
            if re.search(r"\$\{[^}]+}", toml):
                fail("Forge metadata contains an unresolved template placeholder")
            if re.search(r"\$\{[^}]+}", read_text(jar, "pack.mcmeta")):
                fail("pack metadata contains an unresolved template placeholder")
            main_class = "com/radaeli/hotbarlocker/forge/HotbarLockerForge.class"
            manifest_lines = re.sub(r"\r?\n ", "", read_text(jar, "META-INF/MANIFEST.MF"))
            manifest = dict(
                line.split(": ", 1)
                for line in manifest_lines.splitlines()
                if ": " in line
            )
            config_paths = [path.strip() for path in manifest.get("MixinConfigs", "").split(",") if path.strip()]
            forbidden_loader_paths = ("/neoforge/", "/fabric/")
        else:
            fail(f"unsupported loader: {args.loader}")

        if main_class not in names:
            fail(f"missing {args.loader} entrypoint class {main_class}")

        expected_configs = {f"{args.mod_id}.mixins.json", f"{args.mod_id}.client.mixins.json"}
        if len(config_paths) != len(expected_configs) or set(config_paths) != expected_configs:
            fail(f"{args.loader} metadata must list common and client Mixin configurations: {sorted(expected_configs)}, got {config_paths}")

        requires_forge_refmap = args.loader == "forge" and args.minecraft_version == "1.20.1"
        has_creative_clear_mixin = False
        has_gui_mixin = False

        for config_path in config_paths:
            config = json.loads(read_text(jar, config_path))
            refmap = config.get("refmap")
            if refmap and refmap not in names:
                fail(f"Mixin refmap declared by {config_path} is missing: {refmap}")
            mappings = {}
            if requires_forge_refmap and not refmap:
                fail(f"Forge 1.20.1 Mixin configuration declares no refmap: {config_path}")
            if refmap:
                mappings = json.loads(read_text(jar, refmap)).get("mappings", {})

            is_client_cfg = config_path == f"{args.mod_id}.client.mixins.json"
            if is_client_cfg:
                if config.get("mixins") or config.get("server"):
                    fail(f"{config_path} must declare only client mixins")
            else:
                if config.get("client"):
                    fail(f"{config_path} must not declare client mixins")

            package = config.get("package", "")
            for category in ("mixins", "client", "server"):
                for mixin in config.get(category, []):
                    if mixin == "client.CreativeModeInventoryScreenMixin":
                        has_creative_clear_mixin = True
                    if (mixin.startswith("client.Gui") or mixin.startswith("client.Hud")) and mixin.endswith("Mixin"):
                        has_gui_mixin = True
                    class_path = "/".join(filter(None, (package.replace(".", "/"), mixin.replace(".", "/")))) + ".class"
                    if class_path not in names:
                        fail(f"declared {category} Mixin class missing: {class_path}")
                    if (requires_forge_refmap or refmap) and not mixin.startswith("compat."):
                        if not mappings.get(class_path.removesuffix(".class")):
                            fail(f"Mixin has no refmap mappings in {refmap}: {class_path}")

        if not has_creative_clear_mixin:
            fail("client Mixin configuration missing CreativeModeInventoryScreenMixin")
        if not has_gui_mixin:
            fail("client Mixin configuration missing Gui HUD Mixin")

        creative_bytes = jar.read("com/radaeli/hotbarlocker/mixin/client/CreativeModeInventoryScreenMixin.class")
        if b"clearCreativeInventory" not in creative_bytes:
            fail("CreativeModeInventoryScreenMixin does not delegate to HotbarLockService.clearCreativeInventory")

        if requires_forge_refmap:
            if b"destroyItemSlot" in creative_bytes:
                fail("Forge 1.20.1 CreativeModeInventoryScreenMixin shadow field was not reobfuscated")

        if any(path in f"/{name.lower()}" for path in forbidden_loader_paths for name in names):
            fail("artifact contains classes or metadata for another loader")
        if any("hotbarlocker/tests/" in name for name in names):
            fail("artifact leaks validation test classes")

        forbidden_prefixes = (
            "net/minecraft/", "net/neoforged/", "net/fabricmc/", "net/minecraftforge/",
            "org/spongepowered/", "org/junit/", "org/gradle/",
        )
        bundled = [name for name in names if name.endswith(".class") and name.startswith(forbidden_prefixes)]
        if bundled:
            fail(f"artifact bundles a game, loader, test, or build dependency class: {bundled[0]}")
        if any(name.startswith("META-INF/jarjar/") for name in names):
            fail("artifact bundles nested dependency metadata")

        forbidden_client_refs = (
            b"net/minecraft/client/",
            b"com/mojang/blaze3d/",
            b"net/neoforged/neoforge/client/",
            b"net/minecraftforge/client/",
            b"net/fabricmc/fabric/api/client/",
        )
        class_entries = [name for name in names if name.endswith(".class")]
        for name in class_entries:
            if is_client_class(name):
                continue
            data = jar.read(name)
            for ref in forbidden_client_refs:
                if ref in data:
                    fail(f"common/server class {name} references client bytecode: {ref.decode('ascii')}")

        expected_lang_keys = (
            f"modmenu.nameTranslation.{args.mod_id}",
            f"key.categories.{args.mod_id}",
            f"key.category.{args.mod_id}.general",
            f"key.{args.mod_id}.toggle",
            f"message.{args.mod_id}.locked",
            f"message.{args.mod_id}.unlocked",
        )
        for locale in ("en_us", "pt_br"):
            lang_path = f"assets/{args.mod_id}/lang/{locale}.json"
            lang_data = json.loads(read_text(jar, lang_path))
            if not isinstance(lang_data, dict):
                fail(f"{lang_path} must be a JSON object")
            for key in expected_lang_keys:
                value = lang_data.get(key)
                if not isinstance(value, str) or not value.strip():
                    fail(f"{lang_path} missing non-empty translation for {key!r}")

        expected_major = args.java + 44
        for name in class_entries:
            data = jar.read(name)
            if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
                fail(f"invalid class file: {name}")
            major = int.from_bytes(data[6:8], "big")
            if major != expected_major:
                fail(f"{name} targets class-file major {major}; expected Java {args.java} ({expected_major})")

    print(
        f"Validated {args.jar}: {args.loader} {args.minecraft_version}, Java {args.java}, "
        f"mod {args.mod_version}, {len(class_entries)} classes (major {expected_major})."
    )


if __name__ == "__main__":
    main()
