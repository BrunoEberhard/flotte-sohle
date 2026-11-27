#!/bin/sh
# Prüft die Versionsregeln aus CLAUDE.md (Abschnitt "Versionen") für pom.xml und ext/*/pom.xml:
#   - keine Version-Ranges ([...] oder (...)) bei Abhängigkeiten
#   - Abhängigkeiten auf Projekte des eigenen Repositories (ext/*) verwenden genau deren aktuelle Version
#   - optional: Warnung, wenn eine SNAPSHOT-Abhängigkeit auf ein Nachbar-Repository nicht zu dessen Version passt
#
# Verwendet von .githooks/pre-commit, .githooks/pre-push und der GitHub CI.
#
# Konfiguration über Umgebungsvariablen (Standard: keine Nachbar-Repositories):
#   CHECK_ROOT        geprüftes Repository                       (Standard: Verzeichnis dieses Skripts)
#   VERSION_SIBLINGS  Nachbar-Repositories für die Warnung oben  (Standard: leer)
#   PUSH_SIBLINGS     Nachbar-Repositories, die bei --pre-push gepusht sein müssen, falls eine SNAPSHOT
#                     davon verwendet wird, mit Standard-Branch, Format "name:branch"  (Standard: leer)
#
# usage: check-versions.sh                 Prüfungen oben
#        check-versions.sh --pre-push      zusätzlich: die PUSH_SIBLINGS sind committet und gepusht
#        check-versions.sh --minimalj-snapshot
#                                          gibt "true" aus, falls eine SNAPSHOT von minimal-j verwendet wird

set -e

# Git setzt beim Aufruf von Hooks z.B. GIT_DIR. Damit würden alle "git -C ../<Nachbar>" das eigene
# Repository statt das Nachbar-Repository ansprechen.
unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE GIT_COMMON_DIR GIT_PREFIX GIT_OBJECT_DIRECTORY GIT_ALTERNATE_OBJECT_DIRECTORIES

root="${CHECK_ROOT:-$(cd "$(dirname "$0")" && pwd)}"
version_siblings="${VERSION_SIBLINGS-}"
push_siblings="${PUSH_SIBLINGS-}"
mode="$1"

# Gibt pro pom Zeilen "P|groupId|artifactId|version" (das Projekt selbst) und
# "D|groupId|artifactId|version" (Abhängigkeiten, Properties aufgelöst) aus. Kommentare werden ignoriert.
pom_info() {
	awk '
	{ s = s $0 "\n" }
	END {
		while ((i = index(s, "<!--")) > 0) {
			j = index(substr(s, i), "-->")
			if (j == 0) { s = substr(s, 1, i - 1); break }
			s = substr(s, 1, i - 1) substr(s, i + j + 2)
		}
		path = ""; n = 0
		while (match(s, /<[^>]+>/)) {
			text = substr(s, 1, RSTART - 1)
			tag = substr(s, RSTART + 1, RLENGTH - 2)
			s = substr(s, RSTART + RLENGTH)
			if (tag ~ /^[?!]/ || tag ~ /\/$/) continue
			if (tag ~ /^\//) {
				name = substr(tag, 2)
				gsub(/^[ \t\r\n]+|[ \t\r\n]+$/, "", text)
				if (path == "/project/groupId") pg = text
				else if (path == "/project/artifactId") pa = text
				else if (path == "/project/version") pv = text
				else if (path ~ /^\/project\/properties\/[^\/]+$/) prop[name] = text
				else if (path ~ /\/dependencies\/dependency\/(groupId|artifactId|version)$/ && path !~ /\/plugin\//) dep[name] = text
				if (path ~ /\/dependencies\/dependency$/ && path !~ /\/plugin\//) {
					n++; dg[n] = dep["groupId"]; da[n] = dep["artifactId"]; dv[n] = dep["version"]
					delete dep
				}
				sub(/\/[^\/]+$/, "", path)
			} else {
				split(tag, parts, /[ \t\r\n]/)
				path = path "/" parts[1]
			}
		}
		print "P|" pg "|" pa "|" pv
		for (k = 1; k <= n; k++) {
			v = dv[k]
			while (match(v, /\$\{[^}]+\}/)) {
				p = substr(v, RSTART + 2, RLENGTH - 3)
				v = substr(v, 1, RSTART - 1) prop[p] substr(v, RSTART + RLENGTH)
			}
			print "D|" dg[k] "|" da[k] "|" v
		}
	}' "$1"
}

tmp=$(mktemp)
trap 'rm -f "$tmp"' EXIT

# Format jeder Zeile: Quelle|Datei|Art|groupId|artifactId|version
#   Quelle "." = dieses Repository, sonst Name des Nachbar-Repositories (nur Projekt-Zeilen P)
for pom in "$root/pom.xml" "$root"/ext/*/pom.xml; do
	if [ -f "$pom" ]; then
		pom_info "$pom" | awk -v p=".|${pom#$root/}|" '{ print p $0 }'
	fi
done > "$tmp"
for sibling in $version_siblings $(echo "$push_siblings" | sed 's/:[^ ]*//g'); do
	for pom in "$root/../$sibling/pom.xml" "$root/../$sibling"/ext/*/pom.xml; do
		if [ -f "$pom" ]; then
			pom_info "$pom" | awk -v p="$sibling|${pom#$root/../}|" '/^P\|/ { print p $0 }'
		fi
	done
done >> "$tmp"

if [ "$mode" = "--minimalj-snapshot" ]; then
	if awk -F'|' '$1 == "." && $3 == "D" && $4 == "org.minimalj" && ($5 == "minimalj" || $5 == "uitest") && $6 ~ /-SNAPSHOT$/ { found = 1 } END { exit !found }' "$tmp"; then
		echo true
	else
		echo false
	fi
	exit 0
fi

awk -F'|' -v siblings=" $version_siblings " '
	$1 == "." && $3 == "P" { local[$4 ":" $5] = $6 }
	$1 != "." && $3 == "P" && index(siblings, " " $1 " ") { sib[$4 ":" $5] = $6; sibname[$4 ":" $5] = $1 }
	$1 == "." && $3 == "D" { n++; file[n] = $2; ga[n] = $4 ":" $5; v[n] = $6 }
	END {
		for (i = 1; i <= n; i++) {
			if (v[i] ~ /^[\[(]/) {
				print "FEHLER: " file[i] ": Version-Range bei " ga[i] " (" v[i] "), exakte Version verwenden" > "/dev/stderr"
				error = 1
			} else if ((ga[i] in local) && v[i] != local[ga[i]]) {
				print "FEHLER: " file[i] ": " ga[i] " " v[i] " passt nicht zur aktuellen Version " local[ga[i]] > "/dev/stderr"
				error = 1
			} else if ((ga[i] in sib) && v[i] ~ /-SNAPSHOT$/ && v[i] != sib[ga[i]]) {
				print "WARNUNG: " file[i] ": " ga[i] " " v[i] " passt nicht zu ../" sibname[ga[i]] " (" sib[ga[i]] "), Projekte werden nicht verknüpft" > "/dev/stderr"
			}
		}
		exit error
	}' "$tmp"

[ "$mode" = "--pre-push" ] || exit 0

# Wird eine SNAPSHOT aus einem Nachbar-Repository verwendet, muss dort alles gepusht sein. Sonst findet,
# wer diesen Stand auscheckt (GitHub CI, anderer Rechner), die verwendete SNAPSHOT nicht.
branch=$(git -C "$root" rev-parse --abbrev-ref HEAD)
error=0
for entry in $push_siblings; do
	sibling="${entry%%:*}"
	default="${entry#*:}"
	dir="$root/../$sibling"

	used=$(awk -F'|' -v s="$sibling" '
		$1 == s && $3 == "P" { p[$4 ":" $5] = 1 }
		$1 == "." && $3 == "D" && $6 ~ /-SNAPSHOT$/ { snap[$4 ":" $5] = 1 }
		END { for (ga in snap) if (ga in p) { print "ja"; exit } }' "$tmp")
	[ -n "$used" ] || continue

	if [ ! -d "$dir/.git" ]; then
		echo "WARNUNG: SNAPSHOT von $sibling verwendet, aber ../$sibling fehlt. Nicht geprüft." >&2
		continue
	fi

	if git -C "$dir" rev-parse --verify -q "refs/remotes/origin/$branch" > /dev/null; then
		target="$branch"
	else
		target="$default"
	fi

	if [ -n "$(git -C "$dir" status --porcelain -- pom.xml src ext)" ]; then
		echo "FEHLER: ../$sibling hat uncommittete Änderungen, verwendet wird eine SNAPSHOT davon." >&2
		echo "        Zuerst $sibling committen und auf origin/$target pushen" >&2
		echo "        (oder bewusst übergehen: git push --no-verify)." >&2
		git -C "$dir" status --short -- pom.xml src ext | head -10 >&2
		error=1
	elif ! git -C "$dir" merge-base --is-ancestor HEAD "origin/$target"; then
		echo "FEHLER: ../$sibling HEAD ist nicht in origin/$target enthalten, verwendet wird eine SNAPSHOT" >&2
		echo "        davon. Zuerst $sibling pushen (oder bewusst übergehen: git push --no-verify)." >&2
		error=1
	fi
done
exit $error
