---
title: "Home"
category: "Getting Started"
order: 1
description: "See through portals and teleport seamlessly."
source: "https://qouteall.fun/immptl/wiki/index.html"
updated: 2026-12-29
---

This wiki describes the latest version of Immersive Portals: Updated (abbreviated iPortal+, iPortalU, ImmPtl-U or just IPU).

This build is a fork that adds more features and compatibility. [The changes of the latest updates are listed here.](wiki:fork-changelog)

The main additions of this fork are:

- 26.1, 26.3, and 26.4 support
- NeoForge support
- An [Animate Portal wand](wiki:animate-wand) for the portal wand that records keyframe animations.
- Portals that [emit light](wiki:portal-attributes#light-attributes).
- [Cross-portal mob AI](wiki:config-options#cross-portal-mob-ai), so mobs can react to things through portals.
- [Shader pack improvements](wiki:miscellaneous#iris-shader-compatibility): TAA and motion blur work with portals.
- [Portal Memory](wiki:config-options#portal-memory), which shows nether portal views on servers without this mod.
- [Opacity and distance fading](wiki:portal-attributes#opacity-and-distance-fading) for portal views.
- An in-game wiki that includes this fork's changes
- Optimization improvements
- [Support for more mods](#mods-this-fork-adds-support-for).

## Common Questions

### Can I use it in multiplayer?

Yes. To get all features, the server and the client must both install this mod. (This mod is not a plugin and cannot be used on Bukkit, Spigot or Paper.)

You can also join a server that does not have this mod. With **Portal Memory**, nether portals there show a remembered view of the other side. The view is only as new as your last visit, and crossing takes the usual nether portal delay. It can be turned off with the [Portal Memory](wiki:config-options#portal-memory) option.

### Sodium and Iris Compatibility?

This mod uses the internals of Sodium and Iris, so each Minecraft version works with only some of their versions.

| Minecraft | Loaders | Sodium | Iris |
| --- | --- | --- | --- |
| 1.20.1 | Fabric | 0.5.13 | 1.7.6 |
| 1.21 and 1.21.1 | Fabric, NeoForge | 0.8.12 to 0.8.15 | 1.8.14-beta.1 |
| 26.1.2 | Fabric, NeoForge | 0.9.1 to 0.9.4 | 1.11.4 |
| 26.3 | Fabric, NeoForge | 0.9.1 to 0.9.4 | 1.12.3 |
| 26.4 and 26.4.1 | Fabric, NeoForge | 0.9.1 to 0.9.4 | 1.12.4 to 1.12.5 |

- NeoForge refuses a Sodium version that is too old. On 1.21.1 it also refuses one that is too new. It does not check the Iris version.

> You can [use a dependency override](wiki:miscellaneous#remove-the-sodium-iris-version-lock) to make Fabric launch with other versions of Sodium or Iris. An override cannot make Sodium 0.6.13 or Iris 1.11.7 work (it will crash)

### Mod Compatibility?

**Immersive Portals mod is incompatible with some mods. It's recommended to check [Known compatibility issues](https://github.com/DigitalWolf1313/ImmersivePortalsMod-Updated/issues) before using this mod.** The mods that don't touch inner game mechanics are more likely to be compatible with iPortal+.

**This mod deeply changes the game engine and eliminted the game engine's limitation to achieve the result.** Vanilla Minecraft does not allow loading multiple dimensions on client at the same time. Vanilla's rendering engine also does not work with portal rendering. The see-through portal and seamless teleportation cannot be achieved without deeply changing the game engine.

**Any mod compatibility issue is NOT intentional.** Other mods use the game engine in some ways and this mod changes the game engine, so there may be incompatibility. Incompatibilities are not made intentionally. The compatibility issues come from how computer programs work.

**Fixing compatibility issues requires a lot of efforts.** Compatibility issues can be fixed by ad-hoc hacking which is both hard and fragile. This mod is compatible with Sodium and Iris via ad-hoc hacking which is fragile (It's possible that next version of Sodium/Iris will not be compatible with iPortal+). The close-sourced mods such as OptiFine are much harder to do ad-hoc hacking with so I marked OptiFine as incompatible.

#### Mods this fork adds support for

This fork adds or improves compatibility with these mods:

Sodium, Iris, Voxy, Distant Horizons, Veil, Vista, EMF, Punchy, Pehkui, C2ME
Xaero's World Map, Gravity changer, Vanilla Backport, Axiom, Very Many Players,
Entity Culling, Flywheel and Tech Reborn.

Compatibility efforts made to make these mods compatible may make other mods compatible too.

See the [fork changelog](wiki:fork-changelog) for what was fixed for each mod.

If you encounter compatibility issue in a large modpack, [binary search is a way of finding the incompatibe mod](#how-to-find-the-possible-incompatibe-mod).

If you are a mod developer, [the possible cases of incompatibility may come from these ways](wiki:api-for-other-mods#possible-sources-of-mod-incompatibility-with-immersive-portals).

### Will the portal impact performance?

Loading more chunks and rendering more things will affects performance. I already put a lot of efforts into optimizing this mod's performance and make portal rendering compatible with [Sodium](https://modrinth.com/mod/sodium) (see [the compatible versions](#sodium-and-iris-compatibility)).

It's recommended to allocate more memory to Minecraft. Not having enough memory will make the game laggy. Sometimes the official launcher will by default only allocate 2GB to Minecraft even if the computer have many memory. [How to allocate more RAM to Minecraft](https://filmora.wondershare.com/game-recording/how-to-allocate-more-ram-to-minecraft.html)

Also, [ImmediatelyFast](https://modrinth.com/mod/immediatelyfast) is an optimization mod that works with this mod.

### Where to report bugs or compatibility issues?

[Report Issues](https://github.com/DigitalWolf1313/ImmersivePortalsMod-Updated/issues)

This fork supports Fabric and NeoForge. It has no Forge version.

**This mod is very complex and the core part of the mod is only mainly developed by only one person at spare time for free. Expect it to be imperfect.**

### How to integrate with other mod's portals?

You can use [datapack](wiki:datapack-based-custom-portal-generation) to make it convert other mod's portals into see-through portals.

### How to make portal helper craft-able in survival?

You can make other blocks to behave like portal helper. [Check this](wiki:portal-customization#how-to-use-similar-functionality-in-survival-mode)

### The nether portal is not see-through.

This mod does not change existing vanilla portals. You need to light new portals.

### The nether portal does not link.

It can only link to an empty obsidian frame with the same shape and orientation (unless you change the nether portal mode to `adaptive`). It will not link to a vanilla nether portal.

### How to find the possible incompatibe mod?

If you encounter compatibility issue (an issue that does not arise with only Immersive Portals mod), you can firstly check [Known compatibility issues](https://github.com/DigitalWolf1313/ImmersivePortalsMod-Updated/issues).

If the compatibility issue is not yet known, **binary search** is a way of finding the incompatible mod without removing the mods one-by-one. The procedure is simple:

1. Backup the world (because loading the world without the mod cause its content to be removed).
2. Remove half of the existing mods, and put them aside.
3. Run the game.
4. Does the issue still exist? If YES: Repeat from step 2 with the current mods. If NO: Swap out the current mods with the ones set aside, and repeat from step 1.
5. Repeat this process until the problematic mod(s) have been found.

If you find a new compatibility issue, please report it on GitHub.

### It does not render far content in portal.

This mod will automatically reduce cross-portal chunk loading range and rendering range when the FPS is low or when the free memory amount is low, to reduce lagging.

If you don't want that, open the config via mod menu, then disable "Enable Server Performance Adjustment" and "Enable Client Performance Adjustment" and "Lag Attack Proof".

If it's in a server, change `enableServerPerformanceAdjustment` to `false` in the server's mod config file and restart the server.

By default, the chunk loading radius on the other side follows the server's chunk loading distance. To use a fixed cap, set "Indirect Chunk Loading Radius Cap Mode" (`indirectLoadingRadiusCapMode`) to `Manual` on the server, then change "Indirect Chunk Loading Radius Cap" (`indirectLoadingRadiusCap`, 8 by default) to the value you want. [See also](wiki:config-options#indirect-loading-radius-cap-mode)
