#!/usr/bin/env python3
"""What the game's own classes are called where it runs.

The screens in `ui/src/<version>` are written with the names Mojang gives. Fabric runs the game under others, and so
did Forge until 1.20.4. `GameSide` puts those in as it loads a screen, by a table that this writes.

    ./gradlew :ui:classes
    python3 ui/names.py 1.20.1 1.21.1    writes the table of each version, and says what the screens call that isn't there
    python3 ui/names.py 1.20.1 Screen    shows a class with everything in it: Mojang's name, Forge's, Fabric's

The game and Mojang's list of names are fetched for checking only, and so are the lists of Forge and Fabric. They stay in
`ui/build/names`, are not ours to hand on, and never go into the repository.
"""

import csv
import glob
import json
import os
import re
import shutil
import struct
import sys
import urllib.request
import zipfile
from functools import cache

HERE = os.path.dirname(os.path.abspath(__file__))
KEPT = os.path.join(HERE, "build/names")
OURS = "gg/moru/mangchi/ui/game"
MOJANG = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
FORGE = "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/{0}/mcp_config-{0}.zip"
# Before Mojang said what it calls them people gave them names, and Forge numbers. These are the last names for each.
MCP = "https://maven.minecraftforge.net/de/oceanlabs/mcp/{0}/{1}/{0}-{1}{2}.zip"
MCP_NAMES = {"1.12.2": ("mcp_stable", "39-1.12")}
FABRIC = "https://maven.fabricmc.net/net/fabricmc/intermediary/{0}/intermediary-{0}-v2.jar"
LETTERS = dict(void="V", int="I", long="J", float="F", double="D", boolean="Z", byte="B", short="S", char="C")
STATIC, PRIVATE, SYNTHETIC = 0x8, 0x2, 0x1000
# What the screens name besides. All of it has the same name everywhere.
NOT_THE_GAME = ("java/", "javax/", "sun/", "gg/moru/", "org/joml/", "org/lwjgl/", "net/minecraftforge/", "[")


def ask(address):
    # Forge's server turns Python away unless it says who asks.
    return urllib.request.urlopen(urllib.request.Request(address, headers={"User-Agent": "moru-gg/mangchi"}))


def fetched(name, address):
    """The path of a file that is fetched the first time."""
    path = os.path.join(KEPT, name)
    if not os.path.exists(path):
        print(f"fetching {name}", file=sys.stderr)
        os.makedirs(KEPT, exist_ok=True)
        with ask(address()) as answer, open(path + ".part", "wb") as file:
            shutil.copyfileobj(answer, file)
        os.replace(path + ".part", path)
    return path


def read(data):
    """A class file: its name, the classes above it, what it calls, all classes it names, its methods and fields."""
    count, = struct.unpack_from(">H", data, 8)
    pool, at, index = [None] * count, 10, 1
    while index < count:
        tag = data[at]
        if tag == 1:
            size, = struct.unpack_from(">H", data, at + 1)
            pool[index] = data[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        elif tag in (7, 8, 16, 19, 20):
            pool[index] = (tag, *struct.unpack_from(">H", data, at + 1))
            at += 3
        elif tag in (3, 4, 15):
            at += 4 if tag == 15 else 5
        elif tag in (5, 6):
            # A long and a double take two places.
            at, index = at + 9, index + 1
        else:
            pool[index] = (tag, *struct.unpack_from(">HH", data, at + 1))
            at += 5
        index += 1
    name = lambda place: pool[pool[place][1]] if place else None
    entries = [entry for entry in pool if isinstance(entry, tuple)]
    calls = {(name(one[1]), pool[pool[one[2]][1]], pool[pool[one[2]][2]]) for one in entries if one[0] in (9, 10, 11)}
    classes = {pool[one[1]] for one in entries if one[0] == 7}
    _, own, above, count = struct.unpack_from(">HHHH", data, at)
    faces = struct.unpack_from(f">{count}H", data, at + 8)
    at += 8 + 2 * count
    members = []
    for _ in ("fields", "methods"):
        count, = struct.unpack_from(">H", data, at)
        at += 2
        for _ in range(count):
            flags, called, kind, extras = struct.unpack_from(">HHHH", data, at)
            members.append((flags, pool[called], pool[kind]))
            at += 8
            for _ in range(extras):
                at += 6 + struct.unpack_from(">I", data, at + 2)[0]
    return name(own), [name(place) for place in (above, *faces) if place], calls, classes, members


def types(kind):
    return re.findall(r"L([^;]+);", kind)


class Game:
    """One version. Everything in it goes by Mojang's names; `hidden` is what its jar has instead."""

    def __init__(self, version):
        self.number = tuple(int(part) for part in version.split("."))
        about = json.load(open(fetched(version + ".json", lambda: address_of(version)), encoding="utf-8"))["downloads"]
        self.jar = zipfile.ZipFile(fetched(version + ".jar", lambda: about["client"]["url"]))
        self.classes, self.forge, self.fabric, self.people = {}, {}, {}, None
        if "client_mappings" in about:
            self.read_mojang(fetched(version + ".txt", lambda: about["client_mappings"]["url"]))
            if self.number < (1, 20, 5):
                self.read_forge(fetched(f"forge-{version}.zip", lambda: FORGE.format(version)))
            self.read_fabric(fetched(f"fabric-{version}.jar", lambda: FABRIC.format(version)))
        elif version in MCP_NAMES:
            self.read_people(fetched(f"mcp-{version}.zip", lambda: MCP.format("mcp", version, "-srg")),
                             fetched(f"mcp-names-{version}.zip", lambda: MCP.format(*MCP_NAMES[version], "")))
        elif "net/minecraft/client/Minecraft.class" in self.jar.namelist():
            # From 26.1 on nothing is hidden, and every loader runs it as it is.
            names = [name.removesuffix(".class") for name in self.jar.namelist() if name.endswith(".class")]
            self.classes = {name: (name, None) for name in names}
        else:
            sys.exit(f"Mojang never said what the classes of {version} are called")
        self.shown = {hidden: name for name, (hidden, _) in self.classes.items()}

    def read_mojang(self, path):
        def kind(java):
            depth = java.count("[]")
            java = java.replace("[]", "")
            return "[" * depth + (LETTERS.get(java) or f"L{java.replace('.', '/')};")

        for line in open(path, encoding="utf-8"):
            left, _, hidden = line.strip().partition(" -> ")
            if line.startswith("#"):
                continue
            if not line.startswith(" "):
                members = {}
                self.classes[left.replace(".", "/")] = (hidden.rstrip(":").replace(".", "/"), members)
                continue
            gives, name = re.sub(r"^\d+:\d+:|:\d+:\d+$", "", left).split(" ", 1)
            if "(" in name:
                name, takes = name[:-1].split("(")
                members[name, f"({''.join(kind(one) for one in takes.split(',') if one)}){kind(gives)}"] = hidden
            else:
                members[name, kind(gives)] = hidden

    def read_forge(self, path):
        lines = zipfile.ZipFile(path).read("config/joined.tsrg").decode().splitlines()
        for line in lines:
            words = line.split()
            if not line.startswith("\t"):
                members = {}
                self.forge[words[0]] = (words[1], members)
            elif not line.startswith("\t\t"):
                is_method = words[1].startswith("(")
                members[words[0], words[1] if is_method else None] = words[2] if is_method else words[1]

    def read_people(self, numbers, names):
        for line in zipfile.ZipFile(numbers).read("joined.srg").decode().splitlines():
            what, hidden, *words = line.split()
            if what == "CL:":
                self.classes[words[0]] = (hidden, None)
                self.forge[hidden] = (words[0], {})
            elif what in ("MD:", "FD:"):
                owner, _, member = hidden.rpartition("/")
                self.forge[owner][1][member, words[0] if what == "MD:" else None] = words[-2 if what == "MD:" else -1].rpartition("/")[2]
        with zipfile.ZipFile(names) as lists:
            self.people = {number: name for list in ("methods.csv", "fields.csv")
                           for number, name, *_ in csv.reader(lists.read(list).decode().splitlines())}

    def read_fabric(self, path):
        lines = zipfile.ZipFile(path).read("mappings/mappings.tiny").decode().splitlines()
        for line in lines:
            words = line.split("\t")
            if words[0] == "c":
                members = {}
                self.fabric[words[1]] = (words[2], members)
            elif words[0] == "" and words[1] in ("m", "f"):
                members[words[3], words[2] if words[1] == "m" else None] = words[4]

    @cache
    def about(self, name):
        """The classes above a class, and its members with what the jar calls them."""
        hidden, members = self.classes[name]
        _, above, _, _, own = read(self.jar.read(hidden + ".class"))
        if self.people is not None:
            numbers = self.forge[hidden][1]
            show = lambda found: f"L{self.shown.get(found[1], found[1])};"
            known = lambda called, kind: numbers.get((called, kind if kind.startswith("(") else None), called)
            members = {(self.people.get(known(called, kind), known(called, kind)), re.sub(r"L([^;]+);", show, kind)): called
                       for _, called, kind in own}
        elif members is None:
            members = {(called, kind): called for _, called, kind in own}
        return [self.shown.get(one, one) for one in above], members

    def names_of_class(self, name):
        hidden, _ = self.classes[name]
        # Later ones run with Mojang's names for classes.
        forge = self.forge.get(hidden, (name,))[0] if self.number < (1, 17) else name
        return forge, self.fabric.get(hidden, (name,))[0]

    def names_of(self, owner, name, kind):
        """Forge's and Fabric's name of a member. They know it in the class that had it first, which may be far above."""
        hide = lambda found: f"L{self.classes[found[1]][0] if found[1] in self.classes else found[1]};"
        hidden_kind = re.sub(r"L([^;]+);", hide, kind) if kind.startswith("(") else None
        forge = fabric = None
        seen, left, is_there = set(), [owner], False
        while left:
            one = left.pop(0)
            if one in seen or one not in self.classes:
                continue
            seen.add(one)
            above, members = self.about(one)
            left += above
            if (name, kind) not in members:
                continue
            is_there = True
            hidden, key = self.classes[one][0], (members[name, kind], hidden_kind)
            forge = forge or self.forge.get(hidden, (one, {}))[1].get(key)
            fabric = fabric or self.fabric.get(hidden, (one, {}))[1].get(key)
        return (forge or name, fabric or name) if is_there else None


def address_of(version):
    with ask(MOJANG) as answer:
        listed = json.load(answer)["versions"]
    return next((one["url"] for one in listed if one["id"] == version), None) or sys.exit(f"there is no {version}")


def write_table(version):
    """Whether all that the screens of `version` call is there."""
    built = sorted(glob.glob(f"{HERE}/build/classes/java/game{version}/{OURS}/*.class"))
    if not built:
        sys.exit(f"nothing is built for {version}: ./gradlew :ui:classes, with {version} in ui/build.gradle.kts")
    game, table, missing = Game(version), {}, set()
    all_of_ours = {one[0]: one for one in (read(open(path, "rb").read()) for path in built)}

    def beyond(ours):
        """What one of ours has by itself or from others of ours, and the classes above those."""
        _, above, _, _, members = all_of_ours[ours]
        own, others = {(name, kind) for _, name, kind in members}, []
        for one in above:
            more, higher = beyond(one) if one in all_of_ours else (set(), [one])
            own |= more
            others += higher
        return own, others

    for ours, _, calls, classes, members in all_of_ours.values():
        own, above = beyond(ours)
        named = {name for one in classes for name in types(one) or [one]}
        named.update(name for *_, kind in (*calls, *members) for name in types(kind))
        for name in named:
            if name.startswith(NOT_THE_GAME):
                continue
            if name in game.classes:
                table[name] = game.names_of_class(name)
            else:
                missing.add(name)
        # What ours calls of itself without having it comes from above.
        wanted = {(owner, *what): [owner] for owner, *what in calls if owner in game.classes}
        wanted.update({(ours, *what): above for owner, *what in calls if owner == ours and tuple(what) not in own})
        overrides = {(ours, name, kind) for flags, name, kind in members if not flags & (STATIC | PRIVATE | SYNTHETIC)}
        wanted.update({one: above for one in overrides})
        for (owner, name, kind), places in wanted.items():
            found = next(filter(None, (game.names_of(place, name, kind) for place in places)), None)
            key = f"{owner}.{name}{kind if kind.startswith('(') else ':' + kind}"
            if found and name != "<init>":
                table[key] = found
            elif not found and (owner, name, kind) not in overrides:
                missing.add(key)
    folder = f"{HERE}/src/main/resources/{OURS}/{version}"
    os.makedirs(folder, exist_ok=True)
    plain = lambda key: re.sub(r"[(:].*", "", key).rpartition(".")[2]
    lines = [f"{key} {forge} {fabric}\n" for key, (forge, fabric) in sorted(table.items()) if {forge, fabric} != {plain(key)}]
    with open(f"{folder}/names", "w", encoding="utf-8", newline="\n") as file:
        file.writelines(lines)
    print(f"{version}: {len(lines)} names")
    for one in sorted(missing):
        print(f"{version} has no {one}")
    return not missing


def show(version, wanted):
    game = Game(version)
    found = sorted(name for name in game.classes if f"/{name}".endswith("/" + wanted))
    for name in found or sys.exit(f"{version} has no class {wanted}"):
        print(name, *game.names_of_class(name))
        for member, kind in game.about(name)[1]:
            print(f"    {member} {kind}", *game.names_of(name, member, kind))


if __name__ == "__main__":
    version, *others = sys.argv[1:] or sys.exit(__doc__)
    if others and not others[0][0].isdigit():
        for one in others:
            show(version, one)
    else:
        sys.exit(not all([write_table(one) for one in (version, *others)]))
