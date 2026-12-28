#!/usr/bin/env python3
"""Makes the tables of names that the mod reads out of the places in `hook/places`.

    python3 hook/places.py 1.20.1 1.21.1    writes the table of each version, and says what it doesn't have
    ./gradlew :hook:places                  the same for all of them, and tries the mod on the real classes of each

A line of a table is a place, and what it is called by Mojang, by Forge or NeoForge, and by Fabric. The game and the lists
of names are fetched by `ui/names.py` and stay in `ui/build/names`.
"""

import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "../ui"))
import names  # noqa: E402

TABLES = os.path.join(HERE, "src/main/resources/gg/moru/mangchi/names")
OF_GAME = ("net/minecraft/", "com/mojang/blaze3d/", "com/mojang/math/")


def places(version):
    """The lines for a version by place, with those of another it is like."""
    found = {}
    for line in open(f"{HERE}/places/{version}.txt", encoding="utf-8"):
        words = line.split()
        if not words or words[0].startswith("#"):
            continue
        if words[0] == "like":
            found |= places(words[1])
        elif len(words) != 2:
            sys.exit(f"{version}: {line.strip()} is no place and a name")
        else:
            found[words[0]] = words[1]
    return found


def member(written):
    """`load()V` is a method, `languageCode:Ljava/lang/String;` a field."""
    if "(" in written:
        name, _, kind = written.partition("(")
        return name, "(" + kind
    return written.split(":")


def write_table(version):
    game = names.Game(version)
    # Without names of Mojang's they are written as Forge runs them, with its numbers for members.
    numbers = {known for _, members in game.forge.values() for known in members.values()} if version in names.MCP_NAMES else None
    listed, lines, missing = places(version), [], []
    for place, written in listed.items():
        owner, _, is_member = place.partition(".")
        of = listed.get(owner, "-")
        if written == "-" or is_member and of == "-":
            found = ("-",) * 3
        elif not (of if is_member else written).startswith(OF_GAME):
            found = (written,) * 3
        elif numbers and is_member:
            name = member(written)[0]
            # What Forge has added itself is in no list.
            found = (name,) * 3 if name in numbers or not name.startswith(("func_", "field_")) else None
        elif is_member:
            name, kind = member(written)
            others = game.names_of(of, name, kind) if of in game.classes else None
            found = (name, *others) if others else None
        else:
            found = (written, *game.names_of_class(written)) if written in game.classes else None
        if found is None:
            missing.append(f"{version} has no {place}: {of + '.' if is_member else ''}{written}")
        lines.append(" ".join((place, *(found or ("-",) * 3))) + "\n")
    os.makedirs(TABLES, exist_ok=True)
    with open(f"{TABLES}/{version}", "w", encoding="utf-8", newline="\n") as file:
        file.writelines(sorted(lines))
    print(f"{version}: {len(lines)} places", *missing, sep="\n")
    return missing


def loaders(version):
    """Those with names of their own for the game. All others run it by the names of one of these."""
    number = names.Game(version).number
    return ["forge"] if number < (1, 14) else ["neoforge" if number >= (1, 20, 5) else "forge", "fabric"]


def write_names(version, loader, folder):
    """What each class and member of the game's jar is called with a loader: the way back from what `Names` asks for."""
    game = names.Game(version)
    shown = {hidden: name for name, (hidden, _) in game.classes.items()}
    of_loader = game.fabric if loader == "fabric" else game.forge
    lines = []
    if of_loader or loader == "neoforge" and game.number < (26,):
        for name, (hidden, members) in game.classes.items():
            forge, fabric = game.names_of_class(name)
            lines.append(f"c {hidden} {fabric if loader == 'fabric' else forge}\n")
            if of_loader:
                lines += [f"{'m' if kind else 'f'} {member}{kind or ''} {known}\n" for (member, kind), known in of_loader.get(hidden, (0, {}))[1].items()]
                continue
            hide = lambda found: f"L{game.classes[found[1]][0] if found[1] in game.classes else found[1]};"
            for (member, kind), known in members.items():
                is_method = kind.startswith("(")
                lines.append(f"{'m' if is_method else 'f'} {known}{re.sub(r'L([^;]+);', hide, kind) if is_method else ''} {member}\n")
    path = f"{folder}/{version}-{loader}"
    with open(path, "w", encoding="utf-8", newline="\n") as file:
        file.writelines(lines)
    return path


if __name__ == "__main__":
    # For Gradle: where the names go that a loader has for all of the game.
    folder = sys.argv.pop(2) if sys.argv[1:2] == ["--names"] else None
    versions = sys.argv[2 if folder else 1:] or sorted(re.sub(r"\.txt$", "", name) for name in os.listdir(f"{HERE}/places"))
    missing = [line for version in versions for line in write_table(version)]
    if folder:
        os.makedirs(folder, exist_ok=True)
        with open(f"{folder}/missing", "w", encoding="utf-8", newline="\n") as file:
            file.writelines(line + "\n" for line in missing)
        for version in versions:
            for loader in loaders(version):
                write_names(version, loader, folder)
    sys.exit(bool(missing))
