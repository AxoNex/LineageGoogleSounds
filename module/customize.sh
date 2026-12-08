#!/system/bin/sh

SKIPUNZIP=1

if [ "$BOOTMODE" != "true" ]; then
  abort "! Install this module from KernelSU, Magisk or APatch"
fi

rm -rf "$MODPATH/system"

# KernelSU/Magisk extracts only module.prop and customize.sh before running us
# when SKIPUNZIP=1, so we must unpack the whole module ourselves.
unzip -o "$ZIPFILE" -d "$MODPATH" >&2

set_perm_recursive "$MODPATH/system" 0 0 0755 0644
set_perm_recursive "$MODPATH/system/media" 0 0 0755 0644
