# Schematic AutoBuilder (Fabric, Minecraft 26.2)

Client-side mod that builds a loaded schematic with ordinary block placement.

## Use
- **Key 9** opens the menu (vanilla hotbar slot 9 is unbound on first launch so the keys don't clash; re-bind it in Controls if you like).
- Put `.litematic` or `.schem` files in `.minecraft/schematics`, pick one in the menu.
- **Set origin to my position**: the schematic's minimum corner is placed at your block position.
- **Axe + right-click** a chest or barrel to select the supply chest.
- Start / Pause / Cancel, speed slider (1-20 blocks/s), progress bar, chat progress every 10%.
- Particle preview: spark outline = schematic bounds, white dots = next blocks, green sparkle = supply chest.
- Stay within 4.5 blocks of the area and the chest; the mod does not walk for you.
- Creative mode spawns blocks; survival restocks from the chest.
- Meant for singleplayer, creative worlds, your own server, or servers that allow automation.

## Build on GitHub
1. Create a repo and push this folder's contents to it (the `.github` folder must be at the repo root).
2. Open the **Actions** tab, run **build** (it also runs on every push).
3. Download the `schematic-autobuilder-jar` artifact, unzip, and drop the jar into `.minecraft/mods` with Fabric Loader and Fabric API for 26.2.
4. To publish a release jar: `git tag v1.0.0 && git push --tags`.

Needs Java 25 and Gradle 9.5.1 (the workflow installs both). Local build: `gradle build`.

## Known limits
- Directional blocks (stairs, doors, etc.) follow vanilla placement rules and may face the wrong way.
- Written against 26.2 sources/docs but never compiled by the author; if the build fails, the log shows which method needs renaming.
