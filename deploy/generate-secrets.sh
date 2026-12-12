#!/bin/sh
set -eu
umask 077
directory=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
secrets_file="$directory/secrets.env"
token_file="$directory/internal_token"
if [ ! -f "$secrets_file" ]; then
    subject=${RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS:-}
    if [ -z "$subject" ]; then
        printf 'BrainID subject of the first administrator: '
        read -r subject
    fi
    if [ -z "$subject" ]; then
        printf '%s\n' 'RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS is required' >&2
        exit 1
    fi
    {
        printf 'RIGHT_HAND_DATABASE_PASSWORD=%s\n' "$(openssl rand -hex 16)"
        printf 'RIGHT_HAND_INTERNAL_TOKEN=%s\n' "$(openssl rand -hex 32)"
        printf 'RIGHT_HAND_CHANNEL_SECRET_KEY=%s\n' "$(openssl rand -base64 32 | tr -d '\n')"
        printf 'RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS=%s\n' "$subject"
    } >"$secrets_file"
fi
internal_token=$(awk -F= '$1 == "RIGHT_HAND_INTERNAL_TOKEN" { sub(/^[^=]*=/, ""); print }' "$secrets_file")
if [ -z "$internal_token" ]; then
    printf '%s\n' 'RIGHT_HAND_INTERNAL_TOKEN is missing from deploy/secrets.env' >&2
    exit 1
fi
printf '%s\n' "$internal_token" >"$token_file"
printf 'wrote %s and %s\n' "$secrets_file" "$token_file"
printf 'start: docker compose --env-file deploy/secrets.env up -d --build\n'
