#!/usr/bin/env bash
# (2.95.3) Applies the patches you've downloaded, in order, on a try branch, so CI checks them
# before sloth-terminal moves. Run it from the repo in Termux:
#
#   scripts/apply-patches.sh            # new patches from ~/storage/downloads, onto try/NNNN-MMMM
#   scripts/apply-patches.sh DIR        # ...from another folder
#   scripts/apply-patches.sh --land     # CI was green: move sloth-terminal to the try branch
#
# What it does:
# - takes the NNNN-SlothLlama-*.patch files there, in number order, one per number (a copy
#   downloaded twice, "… (1).patch", counts once: the newest is used);
# - skips the ones already in sloth-terminal, matched by the commit's title as git reads it
#   (2.95.5: a long title is wrapped onto a second line in the file, and was missed), and
#   older ones that aren't there (from before, made again or left out);
# - stops first if a number is missing between them (download it, then run this again);
# - starts try/<first>-<last> from origin/sloth-terminal and applies the rest with `git am`;
# - pushes the try branch (CI builds and tests it; only sloth-terminal is ever signed);
# - if one doesn't apply, stops, puts everything back as it was, and says which and why.
#
# --land moves sloth-terminal forward to the try branch (never anything else: fast-forward only,
# nothing is overwritten), pushes it, and deletes the try branch. Nothing is ever force-pushed.
set -euo pipefail

MAIN=sloth-terminal
REMOTE=origin

say() { printf '%s\n' "$*"; }
fail() { printf 'Stopped: %s\n' "$*" >&2; exit 1; }

cd "$(git rev-parse --show-toplevel 2>/dev/null)" || fail "this isn't inside the repo."

if [ -d "$(git rev-parse --git-path rebase-apply)" ]; then
    fail "a git am is still half done. Run: git am --abort   then try again."
fi
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
    fail "there are changes not committed here. Commit or put them aside (git stash) first."
fi

if [ "${1:-}" = "--land" ]; then
    branch=$(git rev-parse --abbrev-ref HEAD)
    case "$branch" in try/*) ;; *) fail "--land is run on the try branch (you're on $branch)." ;; esac
    git fetch -q "$REMOTE" "$MAIN"
    if ! git merge-base --is-ancestor "$REMOTE/$MAIN" "$branch"; then
        fail "$MAIN has moved since $branch was made. Make the try branch again: git checkout $MAIN && scripts/apply-patches.sh"
    fi
    # (2.95.5) Your own $MAIN may hold some of the same patches, applied by hand and not pushed:
    # fine when the try branch has every one of them; anything else of its own stops this.
    tried=$(git log --format=%s "$REMOTE/$MAIN..$branch")
    while IFS= read -r t; do
        [ -n "$t" ] || continue
        grep -qxF -- "$t" <<<"$tried" || fail "$MAIN has a commit of its own that $branch doesn't: \"$t\". Push or drop it first."
    done < <(git log --format=%s "$REMOTE/$MAIN..$MAIN" 2>/dev/null)
    git checkout -q -B "$MAIN" "$branch"
    git push -q "$REMOTE" "$MAIN"
    git push -q "$REMOTE" --delete "$branch" 2>/dev/null || true
    git branch -q -D "$branch"
    say "Landed: $MAIN is now at $(git log -1 --format='%h %s')."
    say "CI builds it again there and, when everything passes, signs and releases it."
    exit 0
fi

dir=${1:-"$HOME/storage/downloads"}
[ -d "$dir" ] || fail "no folder $dir."

git fetch -q "$REMOTE" "$MAIN"
base="$REMOTE/$MAIN"
# The titles already in sloth-terminal (the last 400 are plenty).
done_titles=$(git log -400 --format='%s' "$base")

# One file per number: for "0231-….patch" and "0231-… (1).patch", the newest.
declare -A pick=()
declare -A when=()
shopt -s nullglob
for f in "$dir"/[0-9][0-9][0-9][0-9]-SlothLlama-*.patch; do
    name=$(basename "$f")
    num=${name:0:4}
    t=$(stat -c %Y "$f")
    if [ -z "${pick[$num]:-}" ] || [ "$t" -gt "${when[$num]}" ]; then
        pick[$num]=$f
        when[$num]=$t
    fi
done
shopt -u nullglob
[ ${#pick[@]} -gt 0 ] || fail "no NNNN-SlothLlama-*.patch files in $dir."

# Each patch's commit title as git reads it (unwrapped, decoded, without "[PATCH]"), and the
# newest patch already in.
declare -A title_of=()
applied_top=""
for num in $(printf '%s\n' "${!pick[@]}" | sort); do
    f=${pick[$num]}
    title=$(git mailinfo /dev/null /dev/null <"$f" 2>/dev/null | sed -n 's/^Subject: //p')
    [ -n "$title" ] || fail "$(basename "$f") doesn't look like a patch (no Subject line)."
    title_of[$num]=$title
    if grep -qxF -- "$title" <<<"$done_titles"; then applied_top=$num; fi
done

todo=()
todo_nums=()
older=()
for num in $(printf '%s\n' "${!pick[@]}" | sort); do
    grep -qxF -- "${title_of[$num]}" <<<"$done_titles" && continue
    # Older than the newest one in: made again since, or left out. Not new.
    if [ -n "$applied_top" ] && [ "$((10#$num))" -lt "$((10#$applied_top))" ]; then older+=("$num"); continue; fi
    todo+=("${pick[$num]}")
    todo_nums+=("$num")
done
[ ${#older[@]} -eq 0 ] || say "Skipped as older than $applied_top (already in $MAIN): ${older[*]}"
[ ${#todo[@]} -gt 0 ] || { say "Nothing new: every patch there is already in $MAIN."; exit 0; }

# Each one is built on the one before: a gap means one wasn't downloaded.
expect=""
[ -n "$applied_top" ] && expect=$(printf '%04d' $((10#$applied_top + 1)))
for num in "${todo_nums[@]}"; do
    if [ -n "$expect" ] && [ "$num" != "$expect" ]; then
        fail "patch $expect isn't in $dir, and $num is built on it. Download $expect, then run this again."
    fi
    expect=$(printf '%04d' $((10#$num + 1)))
done

first=$(basename "${todo[0]}"); last=$(basename "${todo[-1]}")
branch="try/${first:0:4}-${last:0:4}"
# On an earlier try branch (left there after it failed): start from $MAIN, which it will replace.
case "$(git rev-parse --abbrev-ref HEAD)" in try/*) git checkout -q "$MAIN" ;; esac
was=$(git rev-parse --abbrev-ref HEAD)
if git show-ref -q --verify "refs/heads/$branch"; then
    # The same patches tried again (sent again with a fix): the old try goes first.
    say "Replacing the earlier $branch."
    git branch -q -D "$branch"
    git push -q "$REMOTE" --delete "$branch" 2>/dev/null || true
fi

# Termux has no /tmp of its own.
err="${TMPDIR:-/tmp}/apply-patches.$$.err"
trap 'rm -f "$err"' EXIT
say "Applying ${#todo[@]} patch(es) onto $branch, from $MAIN:"
# (1.46.7) An earlier try that wasn't landed (it failed, or a patch was sent again) is replaced:
# every try starts from $MAIN with all the patches not yet in it, so the old one is out of date.
for old in $(git for-each-ref --format='%(refname:short)' 'refs/heads/try/*'); do
    [ "$old" = "$branch" ] && continue
    say "  (replacing the earlier $old)"
    git branch -q -D "$old"
    git push -q "$REMOTE" --delete "$old" 2>/dev/null || true
done
git checkout -q -b "$branch" "$base"
for f in "${todo[@]}"; do
    say "  $(basename "$f")"
    if ! git am -q --3way "$f" >"$err" 2>&1; then
        git am --abort 2>/dev/null || true
        git checkout -q "$was"
        git branch -q -D "$branch"
        say ""
        say "$(basename "$f") didn't apply. Nothing was changed (you're back on $was)."
        say "What git said:"
        grep -v '^hint:\|^When you have resolved\|^If you prefer to skip\|^To restore the original' "$err" | sed -n '1,12p'
        say ""
        say "Send this to Claude: it usually means a patch before it is missing, or the file changed since."
        exit 1
    fi
done

git push -q -u "$REMOTE" "$branch"
say ""
say "Pushed $branch: CI is building and testing it (it isn't signed or released)."
say "GitHub's \"Create a pull request\" link above isn't needed: watch the run in Actions instead."
say "When its checks are green:   scripts/apply-patches.sh --land"
say "If something fails, send Claude the log; $MAIN hasn't moved."
