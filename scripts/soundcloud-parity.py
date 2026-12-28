#!/usr/bin/env python3
"""Ce que l'app SoundCloud sait faire, et ce que KittyTune en a déjà.

    python3 scripts/soundcloud-parity.py               refait docs/SOUNDCLOUD_PARITY.md
    python3 scripts/soundcloud-parity.py --server      demande aussi à SoundCloud ce qu'il a activé

Pour voir ce qu'une nouvelle version de SoundCloud change : soundcloud-apk-diff.py.

La liste est dans soundcloud-parity.json. Une case est cochée quand sa marque ("dossier::regex")
est trouvée dans le code : cela dit que le code est là, pas qu'il marche.
--server utilise la session de KittyTune Desktop. Chaque question est refusée à la validation :
rien n'est exécuté, rien n'est modifié sur le compte.
"""
import argparse, json, os, re, sys, urllib.error, urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE / "soundcloud-parity.json"
PAGE = HERE.parent / "docs" / "SOUNDCLOUD_PARITY.md"
GRAPHQL = "https://graph.soundcloud.com/graphql"


def sources(root):
    return {p.as_posix(): p.read_text(errors="replace") for p in root.rglob("*") if p.suffix == ".kt" or p.name == "AndroidManifest.xml"}


def has(files, mark):
    """None quand la fonction n'a pas de sens sur cette app."""
    if mark is None:
        return None
    folder, _, regex = mark.rpartition("::")
    return any(folder in path and re.search(regex, text) for path, text in files.items())


def on_server(fields):
    """Pour chaque champ, True s'il existe, False sinon, None sans réponse claire."""
    base = Path(os.environ.get("APPDATA") or Path.home() / ".config")
    try:
        token = json.loads((base / "KittyTune" / "soundtune_auth.json").read_text())["access_token"]
    except (OSError, KeyError, ValueError):
        sys.exit("Pas de session trouvée : connectez-vous dans KittyTune Desktop d'abord.")
    answers = {}
    for kind, name in fields:
        body = json.dumps({"query": "%s Ask { %s(notAnArgument: 1) { notAField } }" % (kind, name)}).encode()
        request = urllib.request.Request(GRAPHQL, body, {"Content-Type": "application/json", "Authorization": "OAuth " + token, "User-Agent": "KittyTune"})
        try:
            with urllib.request.urlopen(request, timeout=15) as answer:
                text = answer.read().decode()
        except urllib.error.HTTPError as error:
            if error.code == 401:
                sys.exit("Session expirée : ouvrez KittyTune Desktop, puis relancez.")
            text = error.read().decode(errors="replace")
        except OSError:
            text = ""
        absent = re.search(r'Cannot query field \\"%s\\"' % name, text)
        answers[name] = False if absent else True if re.search(r"notAnArgument|notAField|field: %s but missing" % name, text) else None
    return answers


def write_data(data):
    DATA.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n")


def box(state):
    return "–" if state is None else "✅" if state else "⬜"


def page(data, desktop, android):
    counts = {"done": 0, "todo": 0, "wait": 0}
    todo, wait, done = [], [], []
    for f in data["features"]:
        d, a = has(desktop, f["desktop"]), has(android, f["android"])
        row = f"| **{f['name']}** | {box(d)} | {box(a)} | {f.get('note', '')} |"
        if False not in (d, a):
            # Codé, mais SoundCloud ne répond pas encore.
            waits = f.get("live") is False
            (wait if waits else done).append(row)
            counts["wait" if waits else "done"] += 1
        elif f.get("live") is False:
            wait.append(row)
            counts["wait"] += 1
        else:
            todo.append(row)
            counts["todo"] += 1
    head = "| Fonction | Desktop | Android | |\n|---|:-:|:-:|---|"
    parts = [
        "# KittyTune face à l'app SoundCloud",
        f"> Page écrite par `scripts/soundcloud-parity.py` : modifiez `scripts/soundcloud-parity.json`, pas ce fichier.\n"
        f"> Référence : SoundCloud Android {data['apk']}. Serveur interrogé le {data.get('asked', '?')}.\n>\n"
        "> ✅ le code est là · ⬜ à faire · – sans objet sur cette app",
        f"**{counts['done']} faites · {counts['todo']} à faire · {counts['wait']} en attente de SoundCloud**",
        "## À faire, dans l'ordre conseillé", "\n".join([head, *todo]),
        "## En attente de SoundCloud\n\nLeur app a le code, mais leur serveur ne connaît pas encore la requête.", "\n".join([head, *wait]),
        "## Fait", "\n".join([head, *done]),
        "## Écarté exprès", "\n".join(f"- **{s['name']}** : {s['why']}" for s in data["skipped"]),
    ]
    PAGE.write_text("\n\n".join(parts) + "\n")
    return counts


def main():
    args = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    args.add_argument("--android", type=Path, default=HERE.parent.parent / "kittytune", help="dossier du projet Android")
    args.add_argument("--server", action="store_true", help="demander à SoundCloud ce qui est activé")
    args = args.parse_args()
    data = json.loads(DATA.read_text())
    if args.server:
        asked = [f for f in data["features"] if "field" in f]
        answers = on_server([f["field"].split() for f in asked])
        for f in asked:
            now = answers[f["field"].split()[1]]
            if now is None:
                print(f"Pas de réponse claire pour : {f['name']}")
            elif now != f.get("live"):
                print(f"{'Activé par SoundCloud' if now else 'Pas (ou plus) sur le serveur'} : {f['name']}")
                f["live"] = now
        if None not in answers.values():
            from datetime import date
            data["asked"] = date.today().isoformat()
        write_data(data)
    if not (args.android / "app/src/main").is_dir():
        sys.exit(f"Projet Android introuvable dans {args.android} : donnez son dossier avec --android.")
    counts = page(data, sources(HERE.parent / "src/main/kotlin"), sources(args.android / "app/src/main"))
    print(f"{counts['done']} faites, {counts['todo']} à faire, {counts['wait']} en attente de SoundCloud -> {PAGE.relative_to(HERE.parent)}")


if __name__ == "__main__":
    main()
