#!/usr/bin/env python3
"""Generate the Gusher challenges library file for the BentoBox Challenges addon.

Output: challenges/gusher-challenges.json — a five-tier trajectory matching the
Gusher phases (Fumarole -> Hot Spring -> Geyser -> Caldera -> Supervolcano) and
the keystone path (feed obsidian for the Nether, purpur for the End). It uses
only requirement types the stock Challenges addon understands (INVENTORY submit,
ISLAND blocks, OTHER island level), so no Gusher-side code is required.

ItemStacks are serialized in the Paper 26.2 component format (matching the
full-island.blueprint the addon ships). To submit this to the weblink library,
copy the generated file to weblink/challenges/library/gusher-challenges.json.

Regenerate:  python3 scripts/gen_challenges.py
"""
import json
import os

DATA_VERSION = 4903  # Paper 26.2 — keep in step with the shipped blueprint


def item(mat_id, count=1):
    """Serialize one ItemStack the way Bukkit/Paper 26.2 writes them."""
    return ("is:\n"
            "  ==: org.bukkit.inventory.ItemStack\n"
            f"  DataVersion: {DATA_VERSION}\n"
            f"  id: minecraft:{mat_id}\n"
            f"  count: {count}\n"
            "  schema_version: 1\n")


def inv(required, take=True):
    return {"class": "InventoryRequirements",
            "parameters": {"requiredItems": required, "takeItems": take, "requiredPermissions": []}}


def island(blocks, radius=10):
    return {"class": "IslandRequirements",
            "parameters": {"requiredBlocks": blocks, "removeBlocks": False, "requiredEntities": {},
                           "removeEntities": False, "searchRadius": radius, "requiredPermissions": []}}


def other(level):
    return {"class": "OtherRequirements",
            "parameters": {"requiredExperience": 0, "takeExperience": False, "requiredMoney": 0.0,
                           "takeMoney": False, "requiredIslandLevel": level, "requiredPermissions": []}}


_ORDER = [0]


def ch(uid, name, level, ctype, desc, icon, req, reward_text, reward_items, xp, money,
        repeatable=False, max_times=0, repeat_text="", repeat_xp=0, repeat_items=None, repeat_money=0):
    _ORDER[0] += 1
    return {
        "uniqueId": uid,
        "friendlyName": name,
        "deployed": True,
        "description": desc,
        "icon": icon,
        "order": _ORDER[0],
        "challengeType": ctype,
        "environment": [],
        "removeWhenCompleted": False,
        "level": level,
        "requirements": req,
        "rewardText": reward_text,
        "rewardItems": reward_items,
        "rewardExperience": xp,
        "rewardMoney": money,
        "rewardCommands": [],
        "repeatable": repeatable,
        "repeatRewardText": repeat_text,
        "maxTimes": max_times,
        "repeatExperienceReward": repeat_xp,
        "repeatItemReward": repeat_items or [],
        "repeatMoneyReward": repeat_money,
        "repeatRewardCommands": [],
    }


def level(uid, name, order, waiver, icon, unlock=""):
    return {"uniqueId": uid, "friendlyName": name, "icon": icon, "lockedIcon": None, "world": "",
            "order": order, "waiverAmount": waiver, "unlockMessage": unlock, "rewardText": "",
            "rewardItems": [], "rewardExperience": 0, "rewardMoney": 0, "rewardCommands": [],
            "challenges": []}


challenges = []
levels = []


def add(level_obj, challenge_obj):
    challenges.append(challenge_obj)
    level_obj["challenges"].append(challenge_obj["uniqueId"])


# ---- Tier 1: Fumarole -------------------------------------------------------
fumarole = level("Fumarole", "Fumarole", 0, 2, item("sulfur"),
                 "The vent stirs. Learn its rhythm.")
add(fumarole, ch("gusher_first_catch", "First Catch", "Fumarole", "INVENTORY",
    ["Catch loot from your first eruption and bring 1 Sulfur here.",
     "Tip: stand near the vent and grab loot before it falls into the void."],
    item("sulfur"), inv([item("sulfur", 1)]),
    "8 Cobblestone", [item("cobblestone", 8)], 20, 10))
add(fumarole, ch("gusher_stockpile", "Stockpile", "Fumarole", "INVENTORY",
    ["Gather 16 Sulfur from the geyser."],
    item("potent_sulfur"), inv([item("sulfur", 16)]),
    "4 Cinnabar Bricks", [item("cinnabar_bricks", 4)], 40, 20))
add(fumarole, ch("gusher_catchers_rim", "Catcher's Rim", "Fumarole", "ISLAND",
    ["Build a rim of 16 Cinnabar Bricks so eruption loot can't roll into the void."],
    item("cinnabar_bricks"), island({"CINNABAR_BRICKS": 16}, 8),
    "8 Cinnabar Bricks", [item("cinnabar_bricks", 8)], 40, 0))
add(fumarole, ch("gusher_sulfur_trade", "Sulfur Trade", "Fumarole", "INVENTORY",
    ["Trade 32 Sulfur for coin. Repeatable — a steady income while you learn."],
    item("sulfur"), inv([item("sulfur", 32)]),
    "Coin", [], 15, 30, repeatable=True, max_times=100, repeat_text="Coin",
    repeat_xp=10, repeat_money=20))

# ---- Tier 2: Hot Spring ------------------------------------------------------
hotspring = level("HotSpring", "Hot Spring", 1, 2, item("magma_block"),
                  "The pool warms. Feed the cube and shape the loot.")
add(hotspring, ch("gusher_forester", "Forester", "HotSpring", "INVENTORY",
    ["Feed the cube a log to open the Forestry channel, then gather 16 Oak Logs."],
    item("oak_log"), inv([item("oak_log", 16)]),
    "4 Oak Saplings", [item("oak_sapling", 4)], 50, 30))
add(hotspring, ch("gusher_miners_return", "Miner's Return", "HotSpring", "INVENTORY",
    ["The Mineral channel runs deep. Gather 16 Iron Ore."],
    item("iron_ore"), inv([item("iron_ore", 16)]),
    "8 Iron Ingots", [item("iron_ingot", 8)], 50, 30))
add(hotspring, ch("gusher_homestead", "Homestead", "HotSpring", "ISLAND",
    ["Make the platform a home: place a Furnace, a Chest, a Crafting Table and a Bed."],
    item("white_bed"), island({"FURNACE": 1, "CHEST": 1, "CRAFTING_TABLE": 1, "WHITE_BED": 1}, 10),
    "16 Torches", [item("torch", 16)], 100, 100))
add(hotspring, ch("gusher_hot_spring_level", "Rising Steam", "HotSpring", "OTHER",
    ["Reach island level 50.", "(/[label] level)"],
    item("potent_sulfur"), other(50),
    "Coin & XP", [], 75, 75))

# ---- Tier 3: Geyser (the Nether keystone) -----------------------------------
geyser = level("Geyser", "Geyser", 2, 2, item("obsidian"),
               "The vent roars. Crack the crust and reach the Nether.")
add(geyser, ch("gusher_nether_key", "The Nether Key", "Geyser", "INVENTORY",
    ["Obtain 4 Obsidian. You KEEP them — now feed one to your cube to crack open the Nether!",
     "Once fed, the geyser starts spitting Nether loot."],
    item("obsidian"), inv([item("obsidian", 4)], take=False),
    "Flint & Steel", [item("flint_and_steel", 1)], 100, 50))
add(geyser, ch("gusher_deep_digger", "Deep Digger", "Geyser", "INVENTORY",
    ["With the Nether channel open, gather 16 Netherrack from the geyser."],
    item("netherrack"), inv([item("netherrack", 16)]),
    "8 Quartz", [item("quartz", 8)], 100, 60))
add(geyser, ch("gusher_geyser_level", "Full Plume", "Geyser", "OTHER",
    ["Reach island level 150.", "(/[label] level)"],
    item("cinnabar_bricks"), other(150),
    "Coin & XP", [], 150, 150))

# ---- Tier 4: Caldera (the End keystone) -------------------------------------
caldera = level("Caldera", "Caldera", 3, 2, item("purpur_block"),
                "The ground splits. Tear open the End.")
add(caldera, ch("gusher_nether_trove", "Nether Trove", "Caldera", "INVENTORY",
    ["Refine the Nether channel: gather 16 Quartz and 4 Blaze Powder."],
    item("quartz"), inv([item("quartz", 16), item("blaze_powder", 4)]),
    "8 Magma Blocks", [item("magma_block", 8)], 150, 100))
add(caldera, ch("gusher_end_key", "The End Key", "Caldera", "INVENTORY",
    ["Obtain 4 Purpur Blocks. You KEEP them — feed one to your cube to tear open the End!",
     "Once fed, the geyser starts spitting End loot."],
    item("purpur_block"), inv([item("purpur_block", 4)], take=False),
    "2 Ender Pearls", [item("ender_pearl", 2)], 200, 100))
add(caldera, ch("gusher_caldera_level", "Molten Heart", "Caldera", "OTHER",
    ["Reach island level 400.", "(/[label] level)"],
    item("magma_block"), other(400),
    "Coin & XP", [], 300, 300))

# ---- Tier 5: Supervolcano ---------------------------------------------------
super_ = level("Supervolcano", "Supervolcano", 4, 3, item("beacon"),
               "The apex. The vent gives everything.")
add(super_, ch("gusher_end_harvest", "End Harvest", "Supervolcano", "INVENTORY",
    ["Reap the End channel: gather 16 End Stone and 8 Chorus Fruit."],
    item("end_stone"), inv([item("end_stone", 16), item("chorus_fruit", 8)]),
    "8 Purpur Blocks", [item("purpur_block", 8)], 200, 150))
add(super_, ch("gusher_shulker_hunter", "Shulker Hunter", "Supervolcano", "INVENTORY",
    ["The rarest End loot: bring 2 Shulker Shells the geyser has thrown up."],
    item("shulker_shell"), inv([item("shulker_shell", 2)]),
    "Coin & XP", [], 250, 200))
add(super_, ch("gusher_supervolcano_level", "Apex Predator", "Supervolcano", "OTHER",
    ["Reach island level 1000.", "(/[label] level)"],
    item("beacon"), other(1000),
    "A Beacon", [item("beacon", 1)], 500, 1000))

levels = [fumarole, hotspring, geyser, caldera, super_]

out = {"challengeList": challenges, "challengeLevelList": levels, "version": "0.8.0"}

here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
dest_dir = os.path.join(here, "challenges")
os.makedirs(dest_dir, exist_ok=True)
dest = os.path.join(dest_dir, "gusher-challenges.json")
with open(dest, "w", encoding="utf-8") as f:
    json.dump(out, f, indent=2)
    f.write("\n")
print(f"Wrote {len(challenges)} challenges across {len(levels)} levels -> {dest}")
