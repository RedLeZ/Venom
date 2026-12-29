#!/bin/sh
# Waits for Venom to close, swaps in the new app and starts it. Arguments: pid, installed app, new app.
exec >"${TMPDIR:-/tmp}/venom-update.log" 2>&1
pid=$1; app=$2; new=$3; old="$(dirname "$new")/old.app"
i=0
while kill -0 "$pid" 2>/dev/null; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "Venom did not close"; exit 1; }
  sleep 1
done
mv "$app" "$old" || { echo "Could not move the old app"; open "$app"; exit 1; }
if mv "$new" "$app"; then rm -rf "$old"; else echo "Update failed, restoring"; mv "$old" "$app"; fi
open "$app"
