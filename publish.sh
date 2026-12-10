#!/usr/bin/env bash
set -euo pipefail
main=$(gh api "repos/$GITHUB_REPOSITORY/branches/main" --jq .commit.sha)
latest=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .tag_name)
[[ "$main" == "$MAIN_BASE" || "$main" == "$MAIN_NEXT" ]]
[[ "$latest" == v0.1.84 || "$latest" == v0.1.78 ]]
for v in 77 78; do
  version="0.1.$v"
  name="EdgeSwitch-$version"
  src=SOURCE$v; tree=TREE$v; hash=SHA$v
  test "$(git -C "app$v" rev-parse HEAD)" = "${!src}"
  test "$(git -C "app$v" rev-parse HEAD^{tree})" = "${!tree}"
  mkdir -p "dist/$v"
  cat payload/apk/"$v"-* > "dist/$v/$name.apk"
  printf '%s  %s\n' "${!hash}" "dist/$v/$name.apk" | sha256sum -c
  git -C "app$v" archive --format=zip --prefix="$name/" -o "../dist/$v/$name-source.zip" HEAD
  (cd "dist/$v"; sha256sum "$name.apk" "$name-source.zip" > SHA256SUMS.txt)
done
for v in 77 78; do
  tag=v0.1.$v
  src=SOURCE$v
  if ! gh release view "$tag" --repo "$GITHUB_REPOSITORY" >/dev/null 2>&1; then
    if [[ "$v" == 78 ]]; then flag=true; else flag=false; fi
    gh release create "$tag" "dist/$v/"* --repo "$GITHUB_REPOSITORY" \
      --target "${!src}" --latest="$flag" --title "EdgeSwitch 0.1.$v" --notes-file "payload/notes-$v.md"
  fi
  test "$(gh api "repos/$GITHUB_REPOSITORY/git/ref/tags/$tag" --jq .object.sha)" = "${!src}"
  mkdir -p "downloaded/$v"
  gh release download "$tag" --repo "$GITHUB_REPOSITORY" --dir "downloaded/$v"
  (cd "downloaded/$v"; sha256sum -c "../../dist/$v/SHA256SUMS.txt")
done
test "$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .tag_name)" = v0.1.78
if [[ "$main" != "$MAIN_NEXT" ]]; then
  gh api --method PATCH "repos/$GITHUB_REPOSITORY/git/refs/heads/main" -f sha="$MAIN_NEXT" -F force=false --jq .object.sha | grep -Fx "$MAIN_NEXT"
fi
