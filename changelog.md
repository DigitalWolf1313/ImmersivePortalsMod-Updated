## 6.4.2
- Updated to 26.4.1
- Some refactors to prepare for NeoForge support (next update will have a NeoForge release)

## 6.4.1
- Fixed 26.x voxy breaking the main view while rendering portals and standing still
- Made the create portal wand able to create portals from within portals
- Fixed capes glitching out when teleporting through a portal
- Fixed the body rotation changing when teleporting through a portal
- Made particles render in all portals
- Slightly changed wiki text

## 6.4.0
- **Ported to 26.4 (Vulkan support)**
- **Ported to 26.3 (Vulkan support)**
- **Ported to 26.1**
- **Added the Animate Wand**
- **Added command sticks that can make portals emit light**
- **Added an in-game wiki (open it in the config menu)**
- Added the "Portal Wand Keeps Locks Per Portal" option
- Remade 1.20.1, it should now be much more consistent with the 1.21.1 and above versions
- Enabled Sodium's cave culling for both the outer view and the portal views
- Made particles render half way through portals
- Made particles be swallowed by animated portals
- Tried to squeeze out a bit more FPS
- Made vanilla Voxy work with shader packs
- Cross Portal Entity Rendering now casts shadows, including in shader packs
- Improved Distant Horizons compatibility and fixed the latest version
- Fixed the newest Sodium
- Fixed Voxy erroring when teleporting through cross-dimension portals
- Fixed Xaero's World Map causing lag spikes when the dimension changes
- Fixed losing pre-teleport collision when teleporting through a portal
- Attempted to fix macOS crashing with shader packs
- Fixed the portal's biome fog changing while the player moves
- Fixed attack knockback not working when in a server
- Fixed players in multiplayer glitching out slightly when teleporting through a portal
- Fixed the third person camera not colliding with blocks when it is looking through a portal
- Fixed the third person view inside a portal breaking some GUI
- Fixed the Nether portal overlay so its actually usable
- Fixed Nether portals having a slightly incorrect fog color
- Fixed mirrors not having the correct shape
- Fixed particles dropping down a little after teleporting
- Fixed the create portal wand forgetting the portal being created after a conventional dimension travel
- Changed a little about how the smooth entity teleportation works