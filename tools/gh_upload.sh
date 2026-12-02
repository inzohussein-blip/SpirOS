#!/bin/bash
# Uploads files to a GitHub release, retrying when GitHub answers with a transient
# error (HTTP 5xx, timeouts). A single 502 used to fail a whole image build.
# Usage: tools/gh_upload.sh <release-tag> <file>...   (env: GH_TOKEN, GITHUB_REPOSITORY)
set -uo pipefail
TAG="$1"; shift
for attempt in 1 2 3 4 5; do
    gh release upload "$TAG" --clobber "$@" -R "$GITHUB_REPOSITORY" && exit 0
    [ "$attempt" = 5 ] && break
    echo "Upload failed (attempt $attempt), retrying in $((attempt * 15))s..."
    sleep $((attempt * 15))
done
echo "::error::Could not upload to the $TAG release after 5 attempts"
exit 1
