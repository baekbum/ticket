#!/usr/bin/env bash
set -euo pipefail

worktree=${1:?Set the manifest worktree}
message=${2:?Set the commit message}
source=${3:-}

git -C "$worktree" add -- infra/image-manifests
if git -C "$worktree" diff --cached --quiet; then
    echo 'No image manifest changes to record.'
    exit 0
fi

commit_options=(-m "$message")
if [[ -n "$source" ]]; then
    commit_options+=(-m "Ticksy-Image-Source: $source")
fi
git -C "$worktree" -c user.name='github-actions[bot]' \
    -c user.email='41898282+github-actions[bot]@users.noreply.github.com' commit "${commit_options[@]}"

for attempt in 1 2 3; do
    commit=$(git -C "$worktree" rev-parse HEAD)
    if git push origin "$commit:refs/heads/main"; then
        exit 0
    fi
    parent=$(git -C "$worktree" rev-parse HEAD^)
    git fetch origin main
    if [[ $(git rev-parse origin/main) == "$parent" || "$attempt" == 3 ]]; then
        exit 1
    fi
    git -C "$worktree" -c user.name='github-actions[bot]' \
        -c user.email='41898282+github-actions[bot]@users.noreply.github.com' rebase origin/main
done
