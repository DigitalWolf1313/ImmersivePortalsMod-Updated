---
title: "Fork Changelog"
category: "Getting Started"
order: 2
description: "The latest updates of this fork."
updated: 2027-01-01
---

## 6.5.0

:::tip Highlights in this update:
Added NeoForge support, cross-portal mob AI, Portal Memory for servers without the mod, portal opacity, and many compatibility fixes.
:::

- **Added NeoForge support** for MC 1.21 and above.
- **Added cross-portal mob AI.** Mobs can see, chase and attack players or other entities through portals. (It's not perfect yet) See [Cross-Portal Mob AI](wiki:config-options#cross-portal-mob-ai).
- **Added Portal Memory.** Nether portals on servers without Immersive Portals show a remembered view from your last visit. See [Portal Memory](wiki:config-options#portal-memory).
- **Added portal view opacity and distance fading.** A portal's view can be partly see-through, and can fade out or appear as you get close. It is set with command sticks or `/portal` commands. See [Opacity and Distance Fading](wiki:portal-attributes#opacity-and-distance-fading).
- Added icons for some command sticks.
- Made a lot of the mod's internals much more mod friendly.
- Made Cross Portal Entity Rendering activate based on the entity's model.
- Fixed Temporal heavy shader packs flickering when teleporting.
- Fixed Photon, and possibly other deferred rendered shader packs, losing block clipping.
- Fixed Sodium's translucent sorting being wrong on the main view (26.x bug only)
- Fixed Sodium chunks that just loaded in a portal view disappearing after teleporting through a same-dimension portal.
- Fixed chunks at the edge of the render distance not generating.
- Fixed the simulation distance not applying in portals.
- Fixed rain splashes appearing inside the nether.
- Fixed some mobs despawning, or never spawning, in areas loaded through portals.
- Fixed Entity Culling hiding the wrong entities in portals.
- Added Vista 7.1.1 support (1.21.1 only).
- Fixed Tech Reborn crashing.
- Fixed VMP crashing.
- Made entities in a infinite falling setup look better.
- Fixed when a mod incompatibility had a link in it, mod incompatibility warnings would just not show up.
- Fixed some vanilla debug renderers not fully working with portals.
- Added Parkour Reborn compatibility (26.3 and 26.4 only).
- Fixed a possible crash with shader packs when a portal view was rendered first.
- Fixed fire on entities and nametags appearing wrong in portals.
- Made entities teleporting through portals slightly more smooth.
- Made mobs go around portals that they don't need to go through.
- Added SampPhysics compatibility.
- Fixed Create Fly rendering not being clipped by portals.
- Fixed slightly wrong lighting in the overworld when the camera is in the nether (26.x bug only).
- Fixed particles not rendering near the dest side of portals... again (1.21.1 only).
- Fixed entities dying in far away portals not having their death animation.
- Fixed some possible crashes.
- Updated the in-game wiki.

## 6.4.2 (26.4.1)

:::tip Highlights in this update:
Updated to 26.4.1 and some refactors to prepare for NeoForge support.
:::

- Updated to 26.4.1.
- Some refactors/code changes to prepare for NeoForge support (next update will have a NeoForge release).

## 6.4.1

:::tip Highlights in this update:
Fixed Voxy breaking the main view, made the create portal wand support portal recursions, fixed
capes glitching and body rotation changing when teleporting.
:::

- Fixed 26.x Voxy breaking the main view while rendering portals and standing still.
- Made the create portal wand able to create portals from within portals.
- Fixed capes glitching out when teleporting through a portal.
- Fixed the body rotation changing when teleporting through a portal.
- Made particles render until layer 4, instead of until 4 portals are rendered.
- Slightly changed wiki text

## 6.4.0

:::tip Highlights in this update:
Added a new Animation wand, Portals can emit light, an in-game wiki was added, and many rendering and compatibility improvements.
:::

- **Ported to 26.4.**
- **Ported to 26.3.**
- **Ported to 26.1.**
- **Added the Animation portal wand.** You can drag a portal, add keyframes, and it builds a portal animation. Portals can be linked so that they share one animation. See [Animate Portal Wand](wiki:animate-wand).
- **Portals can emit light.** A Portal can now emit light through invisible light blocks. The level is set with the command stick's "Portal Light Level" commands. See [Light Attributes](wiki:portal-attributes#light-attributes).
- **Added an in-game wiki.** You're reading it right now! Open it inside the config screen or the by default unbound key.
- Added the "Portal Wand Keeps Locks Per Portal" option. See [Portal Wand Keeps Locks Per Portal](wiki:config-options#portal-wand-keeps-locks-per-portal).
- Remade 1.20.1, it should now be much more consistent with the 1.21.1 and above versions.
- Enabled Sodium's cave culling for both the outer view and the portal views.
- Made particles render half way through portals.
- Made particles be swallowed by animated portals.
- Tried to squeeze out a bit more FPS.
- Made vanilla Voxy work with shader packs.
- Cross Portal Entity Rendering now casts shadows, including in shader packs.
- Improved Distant Horizons compatibility and fixed the latest version. (Its fade now stays inside the portal view)
- Fixed the newest Sodium.
- Fixed Voxy erroring when teleporting through cross-dimension portals.
- Fixed Xaero's World Map causing lag spikes when the dimension changes.
- Fixed losing pre-teleport collision when teleporting through a portal.
- Attempted to fix macOS crashing with shader packs.
- Fixed the portal's biome fog changing while the player moves.
- Fixed attack knockback not working when in a server.
- Fixed players in multiplayer glitching out slightly when teleporting through a portal.
- Fixed the third person camera not colliding with blocks when it is looking through a portal.
- Fixed the third person view inside a portal breaking some GUI elements.
- Fixed the Nether portal overlay so it is usable. See [Enable Nether Portal Overlay](wiki:config-options#enable-nether-portal-overlay).
- Fixed Nether portals having a slightly incorrect fog color.
- Fixed mirrors not having the correct shape.
- Fixed particles dropping down a little after teleporting.
- Fixed the create portal wand forgetting the portal being created after a conventional dimension travel.
- Changed a little about how the smooth entity teleportation works.

## 6.3.1

:::tip Highlights in this update:
Fixed VMP crashing, a more accurate Iris warning and reverted the query optimizations.
:::

- Fixed VMP crashing.
- Changed the Iris portal rendering warning. It now warns about seams along portal edges and about translucent things, such as stained glass and water, not rendering portals behind them. It no longer asks you to turn off TAA and motion blur.
- Reverted the query optimizations. They saved some FPS but made portals disappear when teleporting. The other optimizations are still in place.

## 6.3.0

:::tip Highlights in this update:
TAA and motion blur work with shaders, entity teleportation is much smoother, particles go through portals, and optimized portal rendering.
:::

- Fixed shader packs' TAA and motion blur breaking when a portal is in view.
- Portals now cast shadows with shader packs. It can be turned off with the "Include Portals in Iris Shadows" option, or for a single portal with the `renderIrisShadow` attribute. See [Whether to Render Iris Shadow](wiki:portal-attributes#whether-to-render-iris-shadow).
- Attempted to optimize portal rendering. You may not notice a difference.
- Added some rudimentary Distant Horizons compatibility.
- Fixed portals not being affected by the view's fog.
- Made entity teleportation much smoother.
- Particles now go through portals.
- Particles no longer face the wrong way inside portals.
- Sounds keep playing while you go through a portal.
- Fixed not being able to crouch or sneak on cross-portal collisions.
- Fixed Voxy not being compatible with the normal (non-compatibility) render mode.
- Fixed Vista's viewfinder not moving and not rendering portals.
- Fixed Veil breaking clipping and causing GL errors.
- Fixed EMF's Animation LOD Distance not accounting for portals.
- Fixed Punchy's moves and Sable's custom cameras breaking portal rendering.
- Fixed Punchy's physics not accounting for portals.
- Fixed Vanilla Backport's cold and warm mob variants not carrying over through cross-dimensional portals.
- Fixed some shader packs failing to load.
- Fixed Cross Portal Entity Rendering not triggering when it should have.

## 6.2.0

:::tip Highlights in this update:
Made Compatibility Render Mode support recursion, Made teleportation smoother, infinite falling and several rendering bugs are fixed.
:::

- Fixed entities not being able to be attacked or interacted with through a portal.
- Added support for portal recursion in Compatibility Render Mode. It is controlled by the "Portal Recursion Rendering in Compatibility Mode" option. See [Compatibility Render Mode](wiki:config-options#compatibility-render-mode).
- Made teleportation smoother and more correct for entities and players.
- Fixed Vanilla Backport's sulfur cubes not being able to be placed through portals.
- Fully fixed the hand not rendering between portals.
- Fixed Cross Portal Entity Rendering not working with shaders.
- Fixed underwater fog and effects not working with portals.
- Heavily fixed infinite falling for both entities and players.
- Fixed Axiom. Thanks to ro1net and Moulberry.
